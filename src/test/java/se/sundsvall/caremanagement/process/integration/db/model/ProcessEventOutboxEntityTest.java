package se.sundsvall.caremanagement.process.integration.db.model;

import com.google.code.beanmatchers.BeanMatchers;
import java.time.OffsetDateTime;
import java.util.Random;
import org.hamcrest.MatcherAssert;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static com.google.code.beanmatchers.BeanMatchers.hasValidBeanConstructor;
import static com.google.code.beanmatchers.BeanMatchers.hasValidBeanEquals;
import static com.google.code.beanmatchers.BeanMatchers.hasValidBeanHashCode;
import static com.google.code.beanmatchers.BeanMatchers.hasValidBeanToString;
import static com.google.code.beanmatchers.BeanMatchers.hasValidGettersAndSetters;
import static java.time.OffsetDateTime.now;
import static java.time.temporal.ChronoUnit.SECONDS;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;
import static org.hamcrest.CoreMatchers.allOf;

class ProcessEventOutboxEntityTest {

	private static final OffsetDateTime TIMESTAMP = OffsetDateTime.parse("2026-12-01T10:00:00Z");

	@BeforeAll
	static void setup() {
		BeanMatchers.registerValueGenerator(() -> now().plusDays(new Random().nextInt()), OffsetDateTime.class);
	}

	@Test
	void testBean() {
		MatcherAssert.assertThat(ProcessEventOutboxEntity.class, allOf(
			hasValidBeanConstructor(),
			hasValidGettersAndSetters(),
			hasValidBeanHashCode(),
			hasValidBeanEquals(),
			hasValidBeanToString()));
	}

	@Test
	void testBuilderMethods() {
		final var entity = ProcessEventOutboxEntity.create()
			.withId("id")
			.withMunicipalityId("2281")
			.withNamespace("FINANCIAL_ASSISTANCE")
			.withErrandId("errand")
			.withEventType("CREATE")
			.withEventSubType("ERRAND")
			.withProcessKey("rakel-ekonomiskt-bistand")
			.withStartAllowed(true)
			.withStartVariables("{}")
			.withDecision("APPROVED")
			.withSignalName("signal")
			.withCreated(TIMESTAMP)
			.withDeliveredAt(TIMESTAMP);

		assertThat(entity).hasNoNullFieldsOrProperties();
		assertThat(entity.getId()).isEqualTo("id");
		assertThat(entity.getMunicipalityId()).isEqualTo("2281");
		assertThat(entity.getNamespace()).isEqualTo("FINANCIAL_ASSISTANCE");
		assertThat(entity.getErrandId()).isEqualTo("errand");
		assertThat(entity.getEventType()).isEqualTo("CREATE");
		assertThat(entity.getEventSubType()).isEqualTo("ERRAND");
		assertThat(entity.getProcessKey()).isEqualTo("rakel-ekonomiskt-bistand");
		assertThat(entity.getStartAllowed()).isTrue();
		assertThat(entity.getStartVariables()).isEqualTo("{}");
		assertThat(entity.getDecision()).isEqualTo("APPROVED");
		assertThat(entity.getSignalName()).isEqualTo("signal");
		assertThat(entity.getCreated()).isEqualTo(TIMESTAMP);
		assertThat(entity.getDeliveredAt()).isEqualTo(TIMESTAMP);
	}

	@Test
	void testNoDirtOnCreatedBean() {
		assertThat(ProcessEventOutboxEntity.create()).hasAllNullFieldsOrProperties();
		assertThat(new ProcessEventOutboxEntity()).hasAllNullFieldsOrProperties();
	}

	@Test
	void prePersistSetsCreatedAndDefaultsStartAllowed() {
		final var entity = ProcessEventOutboxEntity.create();

		entity.prePersist();

		assertThat(entity.getCreated()).isCloseTo(now(), within(2, SECONDS));
		assertThat(entity.getStartAllowed()).isFalse();
	}

	@Test
	void prePersistKeepsStartAllowed() {
		final var entity = ProcessEventOutboxEntity.create().withStartAllowed(true);

		entity.prePersist();

		assertThat(entity.getStartAllowed()).isTrue();
	}
}
