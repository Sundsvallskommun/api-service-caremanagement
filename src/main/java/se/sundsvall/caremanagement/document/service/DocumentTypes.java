package se.sundsvall.caremanagement.document.service;

import java.util.List;
import se.sundsvall.caremanagement.document.api.model.DocumentMetadata;
import se.sundsvall.caremanagement.document.api.model.DocumentType;

/** Fallback only: Lifecare document types are configured per municipality, so this set is provisional. */
public final class DocumentTypes {

	private DocumentTypes() {}

	public static final List<DocumentType> TYPES = List.of(
		type("LETTER", "Brev"),
		type("DOCUMENT", "Dokument"),
		type("INVESTIGATION", "Utredning"),
		type("SERVICE_STATEMENT", "Tjänsteutlåtande"),
		type("DECISION_NOTIFICATION", "Beslutsmeddelande"),
		type("COMMUNICATION", "Kommunicering"),
		type("FORM", "Blankett"));

	public static DocumentMetadata metadata() {
		return DocumentMetadata.create().withTypes(TYPES);
	}

	private static DocumentType type(final String code, final String displayName) {
		return DocumentType.create().withCode(code).withDisplayName(displayName);
	}
}
