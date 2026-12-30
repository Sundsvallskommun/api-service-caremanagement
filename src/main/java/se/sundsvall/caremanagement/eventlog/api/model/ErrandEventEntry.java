package se.sundsvall.caremanagement.eventlog.api.model;

import java.time.OffsetDateTime;
import org.springframework.format.annotation.DateTimeFormat;

import static org.springframework.format.annotation.DateTimeFormat.ISO.DATE_TIME;

public record ErrandEventEntry(
	String id,
	String errandId,
	String municipalityId,
	String namespace,
	String source,
	String action,
	String target,
	String description,
	String httpMethod,
	String requestPath,
	String lifecareId,
	String actor,
	String actorType,
	String requestId,
	Integer statusCode,
	@DateTimeFormat(iso = DATE_TIME) OffsetDateTime created) {}
