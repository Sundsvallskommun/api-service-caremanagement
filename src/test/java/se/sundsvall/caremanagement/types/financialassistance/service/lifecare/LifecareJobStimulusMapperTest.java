package se.sundsvall.caremanagement.types.financialassistance.service.lifecare;

import generated.se.sundsvall.lifecareintegrator.JobStimulusPeriod;
import java.time.LocalDate;
import java.util.Arrays;
import org.junit.jupiter.api.Test;
import se.sundsvall.caremanagement.types.financialassistance.api.model.lifecare.LifecareJobStimulusPeriod;
import se.sundsvall.caremanagement.types.financialassistance.api.model.lifecare.LifecareJobStimulusPeriodRequest;
import se.sundsvall.dept44.problem.Problem;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.http.HttpStatus.BAD_REQUEST;
import static se.sundsvall.caremanagement.types.financialassistance.service.lifecare.LifecareJobStimulusMapper.toAddRequest;
import static se.sundsvall.caremanagement.types.financialassistance.service.lifecare.LifecareJobStimulusMapper.toJobStimulusPeriods;

class LifecareJobStimulusMapperTest {

	@Test
	void toJobStimulusPeriodsKeepsTheOrderAndSkipsNulls() {
		final var periods = Arrays.asList(
			new JobStimulusPeriod().id(101).role(JobStimulusPeriod.RoleEnum.APPLICANT).fromDate(LocalDate.of(2026, 1, 1)).toDate(LocalDate.of(2027, 12, 31)),
			null,
			new JobStimulusPeriod().id(201).role(JobStimulusPeriod.RoleEnum.CO_APPLICANT).fromDate(LocalDate.of(2026, 3, 1)),
			new JobStimulusPeriod().id(301));

		assertThat(toJobStimulusPeriods(periods)).containsExactly(
			new LifecareJobStimulusPeriod(101, "APPLICANT", "2026-01-01", "2027-12-31"),
			new LifecareJobStimulusPeriod(201, "CO_APPLICANT", "2026-03-01", null),
			new LifecareJobStimulusPeriod(301, null, null, null));
	}

	@Test
	void toAddRequestParsesTheDates() {
		final var request = toAddRequest(new LifecareJobStimulusPeriodRequest("2028-01-15", "2030-01-14"));

		assertThat(request.getFromDate()).isEqualTo(LocalDate.of(2028, 1, 15));
		assertThat(request.getToDate()).isEqualTo(LocalDate.of(2030, 1, 14));
	}

	@Test
	void toAddRequestLeavesTheEndToLifecare() {
		assertThat(toAddRequest(new LifecareJobStimulusPeriodRequest("2028-01-15", null)).getToDate()).isNull();
	}

	@Test
	void toAddRequestRefusesAnImpossibleDate() {
		assertThatThrownBy(() -> toAddRequest(new LifecareJobStimulusPeriodRequest("2028-02-30", null)))
			.isInstanceOf(Problem.class)
			.hasFieldOrPropertyWithValue("status", BAD_REQUEST)
			.hasFieldOrPropertyWithValue("detail", "Not a date: 2028-02-30");
	}
}
