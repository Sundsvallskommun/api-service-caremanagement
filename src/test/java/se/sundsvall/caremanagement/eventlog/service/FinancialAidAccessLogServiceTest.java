package se.sundsvall.caremanagement.eventlog.service;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import se.sundsvall.dept44.support.Identifier;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

@ExtendWith(MockitoExtension.class)
class FinancialAidAccessLogServiceTest {

	@Mock
	private ErrandEventService errandEventServiceMock;

	@InjectMocks
	private FinancialAidAccessLogService service;

	@AfterEach
	void tearDown() {
		Identifier.remove();
	}

	@Test
	void recordsTheReadWithTheCaller() {
		final var identifier = Identifier.parse("joe01doe; type=adAccount");
		Identifier.set(identifier);

		service.recordRead("2281", "NS", "errand", "ssbtek", "Läste SSBTEK");

		verify(errandEventServiceMock).recordFinancialAidRead("2281", "NS", "errand", identifier, "ssbtek", "Läste SSBTEK");
	}

	@Test
	void passesOnAFailedWrite() {
		final var identifier = Identifier.parse("joe01doe; type=adAccount");
		Identifier.set(identifier);
		doThrow(new IllegalStateException("db down")).when(errandEventServiceMock).recordFinancialAidRead("2281", "NS", "errand", identifier, "ssbtek", "Läste SSBTEK");

		assertThatThrownBy(() -> service.recordRead("2281", "NS", "errand", "ssbtek", "Läste SSBTEK"))
			.hasMessage("db down");
	}

	@Test
	void missingCaller() {
		assertThatThrownBy(() -> service.recordRead("2281", "NS", "errand", "ssbtek", "Läste SSBTEK"))
			.hasMessageContaining("X-Sent-By");
		verifyNoInteractions(errandEventServiceMock);
	}
}
