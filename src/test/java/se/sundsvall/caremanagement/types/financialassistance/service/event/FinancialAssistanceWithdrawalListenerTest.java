package se.sundsvall.caremanagement.types.financialassistance.service.event;

import java.time.OffsetDateTime;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import se.sundsvall.caremanagement.core.service.event.ErrandStatusChanged;
import se.sundsvall.caremanagement.process.service.ProcessEventPublisher;

import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static se.sundsvall.caremanagement.types.financialassistance.configuration.FinancialAssistanceModuleConfig.SLUG_NEW;
import static se.sundsvall.caremanagement.types.financialassistance.configuration.FinancialAssistanceModuleConfig.SLUG_RENEWAL;
import static se.sundsvall.caremanagement.types.financialassistance.configuration.FinancialAssistanceModuleConfig.SLUG_SUPPLEMENTARY;
import static se.sundsvall.caremanagement.types.financialassistance.configuration.FinancialAssistanceModuleConfig.STATUS_AWAITING_DECISION;
import static se.sundsvall.caremanagement.types.financialassistance.configuration.FinancialAssistanceModuleConfig.STATUS_CLOSED;
import static se.sundsvall.caremanagement.types.financialassistance.configuration.FinancialAssistanceModuleConfig.STATUS_RECEIVED;
import static se.sundsvall.caremanagement.types.financialassistance.configuration.FinancialAssistanceModuleConfig.STATUS_SUPPLEMENT_REQUESTED;
import static se.sundsvall.caremanagement.types.financialassistance.configuration.FinancialAssistanceModuleConfig.STATUS_UNDER_REVIEW;
import static se.sundsvall.caremanagement.types.financialassistance.configuration.FinancialAssistanceModuleConfig.STATUS_WITHDRAWN;

@ExtendWith(MockitoExtension.class)
class FinancialAssistanceWithdrawalListenerTest {

	private static final String MUNICIPALITY_ID = "2281";
	private static final String NAMESPACE = "FINANCIAL_ASSISTANCE";
	private static final String ERRAND_ID = "errand-1";

	@Mock
	private ProcessEventPublisher processEventPublisherMock;

	@InjectMocks
	private FinancialAssistanceWithdrawalListener listener;

	private static ErrandStatusChanged event(final String typeSlug, final String fromStatus, final String toStatus) {
		return new ErrandStatusChanged(ERRAND_ID, typeSlug, MUNICIPALITY_ID, NAMESPACE, fromStatus, toStatus, "joa01doe",
			OffsetDateTime.parse("2026-09-30T09:00:00Z"));
	}

	@ParameterizedTest
	@ValueSource(strings = {
		SLUG_RENEWAL, SLUG_NEW, SLUG_SUPPLEMENTARY
	})
	void aWithdrawalEndsTheProcessOfEveryFinancialAssistanceType(final String typeSlug) {
		listener.endProcessOnWithdrawal(event(typeSlug, STATUS_AWAITING_DECISION, STATUS_WITHDRAWN));

		verify(processEventPublisherMock).publishWithdrawal(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID);
		verifyNoMoreInteractions(processEventPublisherMock);
	}

	@ParameterizedTest
	@ValueSource(strings = {
		STATUS_UNDER_REVIEW, STATUS_AWAITING_DECISION, STATUS_SUPPLEMENT_REQUESTED, STATUS_CLOSED
	})
	void anyOtherTransitionLeavesTheProcessAlone(final String toStatus) {
		listener.endProcessOnWithdrawal(event(SLUG_RENEWAL, STATUS_RECEIVED, toStatus));

		verifyNoInteractions(processEventPublisherMock);
	}

	@ParameterizedTest
	@ValueSource(strings = {
		"support-errand", "financial-assistance"
	})
	void anErrandOfAnotherTypeHasNoProcessToEnd(final String typeSlug) {
		listener.endProcessOnWithdrawal(event(typeSlug, STATUS_RECEIVED, STATUS_WITHDRAWN));

		verifyNoInteractions(processEventPublisherMock);
	}
}
