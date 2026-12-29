package se.sundsvall.caremanagement.formsnapshot.service;

import java.time.OffsetDateTime;
import java.time.ZoneId;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import se.sundsvall.caremanagement.formsnapshot.api.model.FormSnapshot;
import se.sundsvall.caremanagement.formsnapshot.integration.db.FormSnapshotRepository;
import se.sundsvall.caremanagement.formsnapshot.service.mapper.FormSnapshotMapper;
import se.sundsvall.dept44.problem.Problem;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;

import static org.springframework.http.HttpStatus.BAD_REQUEST;
import static org.springframework.http.HttpStatus.NOT_FOUND;
import static se.sundsvall.dept44.util.LogUtils.sanitizeForLogging;

/** Logs never carry the payload or its field values: they are personal data. */
@Service
@Transactional
public class FormSnapshotService {

	private static final Logger LOG = LoggerFactory.getLogger(FormSnapshotService.class);

	private final FormSnapshotRepository formSnapshotRepository;
	private final ObjectMapper objectMapper;

	FormSnapshotService(final FormSnapshotRepository formSnapshotRepository, final ObjectMapper objectMapper) {
		this.formSnapshotRepository = formSnapshotRepository;
		this.objectMapper = objectMapper;
	}

	public void saveErrandFormSnapshot(final String municipalityId, final String namespace, final String errandId, final String typeSlug, final String payload) {
		if (!StringUtils.hasText(payload)) {
			throw Problem.valueOf(BAD_REQUEST, "formSnapshot is blank");
		}

		final var snapshot = toFormSnapshot(payload);
		validateFormSnapshot(snapshot);

		if (formSnapshotRepository.existsByErrandId(errandId)) {
			throw Problem.valueOf(BAD_REQUEST, "A form snapshot already exists on errand '%s'".formatted(errandId));
		}

		final var entity = FormSnapshotMapper.toEntity(municipalityId, namespace, errandId, typeSlug, payload, snapshot, OffsetDateTime.now(ZoneId.systemDefault()));
		final var saved = formSnapshotRepository.save(entity);
		LOG.info("Captured form snapshot for errand {} (typeSlug={}, sections={}, hash={})",
			sanitizeForLogging(errandId), sanitizeForLogging(typeSlug), snapshot.getSections().size(), abbreviate(saved.getContentHash()));
	}

	/** Not tenant-scoped: the caller checks municipality and namespace first. */
	@Transactional(readOnly = true)
	public FormSnapshot readErrandFormSnapshot(final String errandId) {
		return formSnapshotRepository.findByErrandId(errandId)
			.map(entity -> toFormSnapshot(entity.getPayload()))
			.orElseThrow(() -> Problem.valueOf(NOT_FOUND, "No form snapshot for errand '%s'".formatted(errandId)));
	}

	private FormSnapshot toFormSnapshot(final String payload) {
		try {
			return objectMapper.readValue(payload, FormSnapshot.class);
		} catch (final JacksonException e) {
			// The payload is personal data, so it stays out of the message.
			throw Problem.valueOf(BAD_REQUEST, "formSnapshot is not valid JSON");
		}
	}

	private static void validateFormSnapshot(final FormSnapshot snapshot) {
		if (!StringUtils.hasText(snapshot.getSchemaVersion())) {
			throw Problem.valueOf(BAD_REQUEST, "formSnapshot.schemaVersion is required");
		}
		if (snapshot.getSections() == null || snapshot.getSections().isEmpty()) {
			throw Problem.valueOf(BAD_REQUEST, "formSnapshot.sections must not be empty");
		}
	}

	private static String abbreviate(final String hash) {
		if (hash.length() <= 12) {
			return hash;
		}
		return hash.substring(0, 12);
	}
}
