package se.sundsvall.caremanagement.lifecare.service;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import se.sundsvall.caremanagement.Application;

import static org.assertj.core.api.AssertionsForClassTypes.assertThat;

@SpringBootTest(classes = Application.class)
@ActiveProfiles("junit")
class ActualisationPropertiesTest {

	@Autowired
	private ActualisationProperties properties;

	@Test
	void testProperties() {
		assertThat(properties.type()).isEqualTo("Ek Återansökan Digital Ekonomiskt bistånd");
	}
}
