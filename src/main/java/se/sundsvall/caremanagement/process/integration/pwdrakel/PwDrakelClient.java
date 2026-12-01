package se.sundsvall.caremanagement.process.integration.pwdrakel;

import generated.se.sundsvall.pwdrakel.ErrandEvent;
import io.github.resilience4j.circuitbreaker.annotation.CircuitBreaker;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import se.sundsvall.caremanagement.process.integration.pwdrakel.configuration.PwDrakelConfiguration;

import static org.springframework.http.MediaType.ALL_VALUE;
import static org.springframework.http.MediaType.APPLICATION_JSON_VALUE;
import static se.sundsvall.caremanagement.process.integration.pwdrakel.configuration.PwDrakelConfiguration.CLIENT_ID;

@FeignClient(name = CLIENT_ID, url = "${integration.pw-drakel.url}", configuration = PwDrakelConfiguration.class)
@CircuitBreaker(name = CLIENT_ID)
public interface PwDrakelClient {

	@PostMapping(path = "/{municipalityId}/{namespace}/process/errand-events", consumes = APPLICATION_JSON_VALUE, produces = ALL_VALUE)
	ResponseEntity<Void> handleErrandEvent(
		@PathVariable final String municipalityId,
		@PathVariable final String namespace,
		@RequestBody final ErrandEvent errandEvent);
}
