package se.sundsvall.caremanagement.types.financialassistance.service;

import java.time.Clock;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import se.sundsvall.caremanagement.core.service.ErrandService;
import se.sundsvall.caremanagement.decisions.api.model.Decision;
import se.sundsvall.caremanagement.decisions.service.DecisionService;
import se.sundsvall.caremanagement.lifecare.service.LifecarePayment;
import se.sundsvall.caremanagement.lifecare.service.PaymentStatus;
import se.sundsvall.caremanagement.lifecare.service.PaymentStatusService;
import se.sundsvall.caremanagement.types.financialassistance.api.model.PaymentStatusRequest;
import se.sundsvall.caremanagement.types.financialassistance.api.model.PaymentStatusResponse;
import se.sundsvall.caremanagement.types.financialassistance.integration.db.FinancialAssistanceRepository;
import se.sundsvall.caremanagement.types.financialassistance.integration.db.model.FinancialAssistanceEntity;

import static java.util.Comparator.naturalOrder;
import static java.util.Optional.ofNullable;
import static java.util.stream.Collectors.toCollection;
import static org.springframework.util.StringUtils.hasText;
import static se.sundsvall.caremanagement.types.financialassistance.service.NonRedDayCalendar.plusWorkingDays;
import static se.sundsvall.caremanagement.types.financialassistance.service.mapper.FinalizeMapper.DECISION_TYPE_PAYMENT;

@Service
@Transactional
public class FinancialAssistancePaymentService {

	static final String DETAIL_NO_INSATS = "Ärendets insats i Lifecare är okänd – utbetalningen kan inte kontrolleras";
	static final String DETAIL_NONE_ON_INSATS = "Ingen utbetalning för %s hittas på ärendets insats i Lifecare ännu";
	static final String DETAIL_ON_INSATS_NOT_PAID = "%d av %d utbetalningar på ärendets insats är inte utbetalda i Lifecare ännu";
	static final String DETAIL_LINKED_NOT_PAID = "%d av %d kopplade utbetalningar är inte utbetalda i Lifecare ännu";

	static final int DEADLINE_WORKING_DAYS = 3;

	// A payment registered for a coming pay day is dated after the day the process asks.
	static final int WINDOW_MONTHS_AHEAD = 1;

	// Working days are Swedish ones; the containers run on UTC.
	private static final ZoneId SWEDISH_TIME = ZoneId.of("Europe/Stockholm");

	private final PaymentStatusService paymentStatusService;
	private final ErrandService errandService;
	private final FinancialAssistanceRepository financialAssistanceRepository;
	private final DecisionService decisionService;
	private final LifecareServiceIdService lifecareServiceIdService;
	private final Clock clock;

	FinancialAssistancePaymentService(final PaymentStatusService paymentStatusService, final ErrandService errandService, final FinancialAssistanceRepository financialAssistanceRepository, final DecisionService decisionService,
		final LifecareServiceIdService lifecareServiceIdService, final Clock clock) {
		this.paymentStatusService = paymentStatusService;
		this.errandService = errandService;
		this.financialAssistanceRepository = financialAssistanceRepository;
		this.decisionService = decisionService;
		this.lifecareServiceIdService = lifecareServiceIdService;
		this.clock = clock;
	}

	public PaymentStatusResponse checkPaymentStatus(final String municipalityId, final String namespace, final PaymentStatusRequest request) {
		final var applicationMonth = YearMonth.parse(request.getApplicationMonth());
		if (!hasText(request.getErrandId())) {
			final var applicant = request.getApplicant();
			final PaymentStatus status = paymentStatusService.read(municipalityId, null, applicant, applicationMonth);
			return PaymentStatusResponse.create()
				.withEffectuated(status.effectuated())
				.withPaymentDate(status.paymentDate());
		}

		final var errandId = request.getErrandId();
		errandService.readErrand(municipalityId, namespace, errandId);
		final var entity = financialAssistanceRepository.findByErrandId(errandId).orElse(null);
		final var linked = ofNullable(entity).map(FinancialAssistanceEntity::getLifecarePaymentIds).orElseGet(List::of);
		if (!linked.isEmpty()) {
			return checkLinkedPayments(municipalityId, namespace, request, applicationMonth, List.copyOf(linked));
		}
		return checkPaymentsOnTheInsats(municipalityId, namespace, request, applicationMonth, entity);
	}

	private PaymentStatusResponse checkPaymentsOnTheInsats(final String municipalityId, final String namespace, final PaymentStatusRequest request,
		final YearMonth applicationMonth, final FinancialAssistanceEntity entity) {

		final var errandId = request.getErrandId();
		final var deadline = plusWorkingDays(decisionDay(municipalityId, namespace, errandId), DEADLINE_WORKING_DAYS);
		final var today = LocalDate.now(clock);
		final var overdue = today.isAfter(deadline);

		final var serviceId = lifecareServiceIdService.currentOrResolve(municipalityId, namespace, errandId);
		if (entity == null || serviceId == null) {
			return notEffectuated(DETAIL_NO_INSATS).withDeadline(deadline.toString()).withOverdue(overdue);
		}

		final var monthKey = applicationMonth.toString();
		final var applicant = request.getApplicant();
		final var onTheInsats = paymentStatusService.registeredPayments(municipalityId, errandId, applicant, applicationMonth.minusMonths(1).atDay(1),
			latest(applicationMonth.atEndOfMonth(), today.plusMonths(WINDOW_MONTHS_AHEAD))).stream()
			.filter(payment -> serviceId.equals(payment.serviceId()))
			.filter(payment -> hasText(payment.concernedMonth()) && payment.concernedMonth().contains(monthKey))
			.toList();
		if (onTheInsats.isEmpty()) {
			return notEffectuated(DETAIL_NONE_ON_INSATS.formatted(monthKey)).withDeadline(deadline.toString()).withOverdue(overdue);
		}
		final var ids = onTheInsats.stream().map(LifecarePayment::id).collect(toCollection(LinkedHashSet::new));
		final var taken = new HashSet<>(financialAssistanceRepository.findLifecarePaymentIdsLinkedElsewhere(ids, errandId));
		final var own = onTheInsats.stream()
			.filter(payment -> !taken.contains(payment.id()))
			.toList();

		if (own.isEmpty()) {
			return notEffectuated(DETAIL_NONE_ON_INSATS.formatted(monthKey)).withDeadline(deadline.toString()).withOverdue(overdue);
		}
		final var unpaid = own.stream()
			.filter(payment -> !hasText(payment.payDate()))
			.count();
		if (unpaid > 0) {
			return notEffectuated(DETAIL_ON_INSATS_NOT_PAID.formatted(unpaid, own.size())).withDeadline(deadline.toString()).withOverdue(overdue);
		}

		final var ownIds = own.stream().map(LifecarePayment::id).distinct().toList();
		// One id at a time, atomically: replacing the list would drop a payment the caseworker linked while this ran.
		ownIds.forEach(id -> financialAssistanceRepository.linkPaymentIfAbsent(errandId, id));
		final var linked = financialAssistanceRepository.findLinkedPaymentIdsForUpdate(errandId);
		// A payment was linked meanwhile: the errand is paid only when that one is too.
		if (!ownIds.containsAll(linked)) {
			return checkLinkedPayments(municipalityId, namespace, request, applicationMonth, linked);
		}

		return PaymentStatusResponse.create()
			.withEffectuated(true)
			.withDeadline(deadline.toString())
			.withOverdue(false)
			.withPaymentDate(own.stream()
				.map(LifecarePayment::payDate)
				.max(naturalOrder())
				.orElse(null));
	}

	private PaymentStatusResponse checkLinkedPayments(final String municipalityId, final String namespace, final PaymentStatusRequest request,
		final YearMonth applicationMonth, final List<String> linked) {

		final var deadline = plusWorkingDays(decisionDay(municipalityId, namespace, request.getErrandId()), DEADLINE_WORKING_DAYS);
		final var today = LocalDate.now(clock);
		final var overdue = today.isAfter(deadline);

		final var applicant = request.getApplicant();
		final var paid = paymentStatusService.paidPaymentDates(municipalityId, request.getErrandId(), applicant, applicationMonth.minusMonths(1).atDay(1),
			latest(applicationMonth.atEndOfMonth(), today.plusMonths(WINDOW_MONTHS_AHEAD)));
		final var unpaid = linked.stream()
			.filter(lifecarePaymentId -> !paid.containsKey(lifecarePaymentId))
			.count();
		if (unpaid > 0) {
			return notEffectuated(DETAIL_LINKED_NOT_PAID.formatted(unpaid, linked.size())).withDeadline(deadline.toString()).withOverdue(overdue);
		}

		return PaymentStatusResponse.create()
			.withEffectuated(true)
			.withDeadline(deadline.toString())
			.withOverdue(false)
			.withPaymentDate(linked.stream()
				.map(paid::get)
				.max(naturalOrder())
				.orElse(null));
	}

	private LocalDate decisionDay(final String municipalityId, final String namespace, final String errandId) {
		return decisionService.readAll(municipalityId, namespace, errandId).stream()
			.filter(decision -> DECISION_TYPE_PAYMENT.equals(decision.getDecisionType()))
			.map(FinancialAssistancePaymentService::dayOf)
			.filter(Objects::nonNull)
			.min(naturalOrder())
			// Today when undated, so a missing date can only postpone an escalation, never trigger one.
			.orElseGet(() -> LocalDate.now(clock));
	}

	private static LocalDate dayOf(final Decision decision) {
		return ofNullable(decision.getDecisionDate())
			.orElseGet(() -> ofNullable(decision.getCreated())
				.map(created -> created.atZoneSameInstant(SWEDISH_TIME).toLocalDate())
				.orElse(null));
	}

	private static LocalDate latest(final LocalDate first, final LocalDate second) {
		if (second.isAfter(first)) {
			return second;
		}
		return first;
	}

	private static PaymentStatusResponse notEffectuated(final String detail) {
		return PaymentStatusResponse.create()
			.withEffectuated(false)
			.withDetail(detail);
	}
}
