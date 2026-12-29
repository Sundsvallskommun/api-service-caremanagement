package se.sundsvall.caremanagement.types.financialassistance.service.lifecare.mapper;

import generated.se.sundsvall.lifecareintegrator.CreateDocumentRequest;
import generated.se.sundsvall.lifecareintegrator.RecordContent;
import generated.se.sundsvall.lifecareintegrator.RecordSummary;
import generated.se.sundsvall.lifecareintegrator.RecordsResponse;
import java.time.LocalDate;
import java.util.Arrays;
import org.junit.jupiter.api.Test;
import se.sundsvall.caremanagement.types.financialassistance.api.model.lifecare.CreateLifecareDocumentRequest;
import se.sundsvall.caremanagement.types.financialassistance.api.model.lifecare.UpdateLifecareRecordRequest;
import se.sundsvall.dept44.problem.ThrowableProblem;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.http.HttpStatus.BAD_REQUEST;
import static se.sundsvall.caremanagement.types.financialassistance.service.lifecare.mapper.LifecareRecordMapper.toChangeRequest;
import static se.sundsvall.caremanagement.types.financialassistance.service.lifecare.mapper.LifecareRecordMapper.toCreateDocumentRequest;
import static se.sundsvall.caremanagement.types.financialassistance.service.lifecare.mapper.LifecareRecordMapper.toCreatedRecord;
import static se.sundsvall.caremanagement.types.financialassistance.service.lifecare.mapper.LifecareRecordMapper.toRecordContent;
import static se.sundsvall.caremanagement.types.financialassistance.service.lifecare.mapper.LifecareRecordMapper.toRecords;

class LifecareRecordMapperTest {

	@Test
	void toRecordsSkipsEmptyRowsAndReadsMissingFlagsAsFalse() {
		final var records = toRecords(new RecordsResponse().documents(Arrays.asList(null, new RecordSummary().title("Brev"))));

		assertThat(records.getJournalNotes()).isEmpty();
		assertThat(records.getDocuments()).singleElement().satisfies(document -> {
			assertThat(document.getId()).isNull();
			assertThat(document.getLocked()).isFalse();
			assertThat(document.getWriteProtected()).isFalse();
		});
	}

	@Test
	void toRecordContentReadsAMissingEditableAsFalse() {
		assertThat(toRecordContent(new RecordContent().id(1), "DOCUMENT").getEditable()).isFalse();
	}

	@Test
	void toCreatedRecordCarriesOnlyTheIdAndCategory() {
		assertThat(toCreatedRecord(138, "JOURNAL_NOTE")).satisfies(created -> {
			assertThat(created.getId()).isEqualTo("138");
			assertThat(created.getCategory()).isEqualTo("JOURNAL_NOTE");
			assertThat(created.getTitle()).isNull();
		});
	}

	@Test
	void toCreateDocumentRequestLeavesABlankDateOut() {
		assertThat(toCreateDocumentRequest(CreateLifecareDocumentRequest.create().withDocumentTypeCode(13).withContent("x").withOccurenceDate(" ")))
			.isEqualTo(new CreateDocumentRequest().documentTypeCode(13).content("x"));
	}

	@Test
	void toChangeRequestReadsTheDate() {
		assertThat(toChangeRequest(UpdateLifecareRecordRequest.create().withContent("x").withOccurenceDate("2026-09-24")).getOccurenceDate())
			.isEqualTo(LocalDate.of(2026, 9, 24));
	}

	@Test
	void toChangeRequestRefusesWhatIsNotADate() {
		assertThatThrownBy(() -> toChangeRequest(UpdateLifecareRecordRequest.create().withContent("x").withOccurenceDate("24/9")))
			.isInstanceOfSatisfying(ThrowableProblem.class, problem -> {
				assertThat(problem.getStatus()).isEqualTo(BAD_REQUEST);
				assertThat(problem.getDetail()).isEqualTo("Not a date: 24/9");
			});
	}
}
