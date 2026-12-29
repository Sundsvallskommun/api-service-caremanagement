package se.sundsvall.caremanagement.core.service;

import java.util.Optional;

public interface ErrandNumberPrefixResolver {

	Optional<String> resolvePrefix(String municipalityId, String namespace);
}
