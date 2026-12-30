package se.sundsvall.caremanagement.journal.service;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import se.sundsvall.caremanagement.journal.api.model.JournalEntryMetadata;
import se.sundsvall.caremanagement.journal.api.model.JournalEntryType;
import se.sundsvall.caremanagement.metadata.api.model.Lookup;
import se.sundsvall.caremanagement.metadata.service.MetadataService;

@Service
public class JournalMetadataService {

	/** Must match a LookupKind name. */
	static final String JOURNAL_ENTRY_TYPE_KIND = "JOURNAL_ENTRY_TYPE";

	private final MetadataService metadataService;

	JournalMetadataService(final MetadataService metadataService) {
		this.metadataService = metadataService;
	}

	@Transactional(readOnly = true)
	public JournalEntryMetadata metadata(final String municipalityId, final String namespace) {
		final var seeded = metadataService.readAll(municipalityId, namespace, JOURNAL_ENTRY_TYPE_KIND);
		if (seeded.isEmpty()) {
			return JournalEntryTypes.metadata();
		}
		return JournalEntryMetadata.create().withTypes(seeded.stream().map(JournalMetadataService::toType).toList());
	}

	private static JournalEntryType toType(final Lookup lookup) {
		return JournalEntryType.create().withCode(lookup.getName()).withDisplayName(lookup.getDisplayName());
	}
}
