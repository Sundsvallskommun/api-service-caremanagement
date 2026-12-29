package se.sundsvall.caremanagement.core.service.event;

import java.time.OffsetDateTime;

public sealed interface ErrandEvent permits ErrandCreated, ErrandStatusChanged, ErrandAssigned, ErrandDeleted {

	String errandId();

	String typeSlug();

	String municipalityId();

	String namespace();

	OffsetDateTime timestamp();
}
