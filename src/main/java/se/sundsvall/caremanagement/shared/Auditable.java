package se.sundsvall.caremanagement.shared;

import java.time.OffsetDateTime;

public interface Auditable {

	void setCreated(OffsetDateTime created);

	void setModified(OffsetDateTime modified);
}
