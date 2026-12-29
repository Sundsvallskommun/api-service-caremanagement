package se.sundsvall.caremanagement.journal.service;

import java.util.List;
import se.sundsvall.caremanagement.journal.api.model.JournalEntryMetadata;
import se.sundsvall.caremanagement.journal.api.model.JournalEntryType;

/** Fallback only: Lifecare journal types are configured per municipality, so this set is provisional. */
public final class JournalEntryTypes {

	private JournalEntryTypes() {}

	public static final List<JournalEntryType> TYPES = List.of(
		type("JOURNALED_MESSAGE", "Journalfört meddelande"),
		type("SERVICE_NOTE", "Tjänsteanteckning"),
		type("PHONE_CONTACT", "Telefonkontakt"),
		type("VISIT", "Besök"),
		type("HOME_VISIT", "Hembesök"),
		type("INCOMING_DOCUMENT", "Inkommen handling"),
		type("OTHER", "Övrigt"));

	public static JournalEntryMetadata metadata() {
		return JournalEntryMetadata.create().withTypes(TYPES);
	}

	private static JournalEntryType type(final String code, final String displayName) {
		return JournalEntryType.create().withCode(code).withDisplayName(displayName);
	}
}
