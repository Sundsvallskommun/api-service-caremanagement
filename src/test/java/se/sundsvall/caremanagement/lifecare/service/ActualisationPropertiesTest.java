package se.sundsvall.caremanagement.lifecare.service;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import se.sundsvall.caremanagement.Application;

import static org.assertj.core.api.AssertionsForClassTypes.assertThat;

/**
 * Pins the actualisation type verksamheten named for an EB återansökan (Regelverk Drakel, 2026-09-21). Its accepted
 * service types are what identify the person's EB insats, so a typo here finds no insats.
 */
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
