package se.sundsvall.caremanagement.shared;

import java.util.Arrays;
import java.util.Objects;

import static java.util.Optional.ofNullable;

public record SourceFile(String fileName, String contentType, byte[] content) {

	@Override
	public boolean equals(final Object o) {
		return (this == o) || (o instanceof final SourceFile other
			&& Objects.equals(fileName, other.fileName)
			&& Objects.equals(contentType, other.contentType)
			&& Arrays.equals(content, other.content));
	}

	@Override
	public int hashCode() {
		return Objects.hash(fileName, contentType, Arrays.hashCode(content));
	}

	@Override
	public String toString() {
		return "SourceFile[fileName=%s, contentType=%s, content=%d bytes]".formatted(fileName, contentType, ofNullable(content).map(c -> c.length).orElse(0));
	}
}
