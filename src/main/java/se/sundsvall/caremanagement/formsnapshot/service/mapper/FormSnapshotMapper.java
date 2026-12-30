package se.sundsvall.caremanagement.formsnapshot.service.mapper;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.OffsetDateTime;
import java.util.HexFormat;
import se.sundsvall.caremanagement.formsnapshot.api.model.FormSnapshot;
import se.sundsvall.caremanagement.formsnapshot.integration.db.model.FormSnapshotEntity;

public final class FormSnapshotMapper {

	private FormSnapshotMapper() {}

	/** Taken over the exact received bytes: re-serializing would reorder keys and change the hash. */
	public static String sha256Hex(final String payload) {
		try {
			final var digest = MessageDigest.getInstance("SHA-256").digest(payload.getBytes(StandardCharsets.UTF_8));
			return HexFormat.of().formatHex(digest);
		} catch (final NoSuchAlgorithmException e) {
			throw new IllegalStateException("SHA-256 not available", e);
		}
	}

	public static FormSnapshotEntity toEntity(final String municipalityId, final String namespace, final String errandId,
		final String typeSlug, final String payload, final FormSnapshot snapshot, final OffsetDateTime created) {
		return FormSnapshotEntity.create()
			.withErrandId(errandId)
			.withMunicipalityId(municipalityId)
			.withNamespace(namespace)
			.withTypeSlug(typeSlug)
			.withSchemaVersion(snapshot.getSchemaVersion())
			.withFormDefinitionVersion(snapshot.getFormDefinitionVersion())
			.withLocale(snapshot.getLocale())
			.withContentHash(sha256Hex(payload))
			.withPayload(payload)
			.withCapturedAt(snapshot.getCapturedAt())
			.withCreated(created);
	}
}
