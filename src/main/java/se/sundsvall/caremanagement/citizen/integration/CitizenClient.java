package se.sundsvall.caremanagement.citizen.integration;

import generated.se.sundsvall.citizen.CitizenExtended;
import io.github.resilience4j.circuitbreaker.annotation.CircuitBreaker;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import se.sundsvall.caremanagement.citizen.integration.configuration.CitizenConfiguration;

import static org.springframework.http.MediaType.APPLICATION_JSON_VALUE;
import static se.sundsvall.caremanagement.citizen.integration.configuration.CitizenConfiguration.CLIENT_ID;

@FeignClient(name = CLIENT_ID, url = "${integration.citizen.url}", configuration = CitizenConfiguration.class)
@CircuitBreaker(name = CLIENT_ID)
public interface CitizenClient {

	@GetMapping(path = "/{municipalityId}/{personId}/personnumber", produces = APPLICATION_JSON_VALUE)
	String getPersonNumber(
		@PathVariable final String municipalityId,
		@PathVariable final String personId);

	@GetMapping(path = "/{municipalityId}/{personId}", produces = APPLICATION_JSON_VALUE)
	CitizenExtended getCitizen(
		@PathVariable final String municipalityId,
		@PathVariable final String personId,
		@RequestParam("ShowClassified") final boolean showClassified);
}
