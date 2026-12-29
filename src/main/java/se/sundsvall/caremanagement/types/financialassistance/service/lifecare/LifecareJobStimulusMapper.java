package se.sundsvall.caremanagement.types.financialassistance.service.lifecare;

import generated.se.sundsvall.lifecareintegrator.AddJobStimulusPeriodRequest;
import generated.se.sundsvall.lifecareintegrator.JobStimulusPeriod;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import se.sundsvall.caremanagement.types.financialassistance.api.model.lifecare.LifecareJobStimulusPeriod;
import se.sundsvall.caremanagement.types.financialassistance.api.model.lifecare.LifecareJobStimulusPeriodRequest;
import se.sundsvall.dept44.problem.Problem;

import static org.springframework.http.HttpStatus.BAD_REQUEST;

/**
 * Maps lifecare-integrator's jobbstimulans periods onto careM's, and careM's new period onto the integrator's request.
 */
final class LifecareJobStimulusMapper {

	private LifecareJobStimulusMapper() {}

	static List<LifecareJobStimulusPeriod> toJobStimulusPeriods(final List<JobStimulusPeriod> periods) {
		return periods.stream()
			.filter(Objects::nonNull)
			.map(LifecareJobStimulusMapper::toJobStimulusPeriod)
			.toList();
	}

	static AddJobStimulusPeriodRequest toAddRequest(final LifecareJobStimulusPeriodRequest request) {
		return new AddJobStimulusPeriodRequest()
			.fromDate(toDate(request.fromDate()))
			.toDate(Optional.ofNullable(request.toDate()).map(LifecareJobStimulusMapper::toDate).orElse(null));
	}

	private static LocalDate toDate(final String date) {
		try {
			return LocalDate.parse(date);
		} catch (final DateTimeParseException _) {
			throw Problem.valueOf(BAD_REQUEST, "Not a date: " + date);
		}
	}

	private static LifecareJobStimulusPeriod toJobStimulusPeriod(final JobStimulusPeriod period) {
		return new LifecareJobStimulusPeriod(
			period.getId(),
			Optional.ofNullable(period.getRole()).map(JobStimulusPeriod.RoleEnum::getValue).orElse(null),
			Optional.ofNullable(period.getFromDate()).map(LocalDate::toString).orElse(null),
			Optional.ofNullable(period.getToDate()).map(LocalDate::toString).orElse(null));
	}
}
