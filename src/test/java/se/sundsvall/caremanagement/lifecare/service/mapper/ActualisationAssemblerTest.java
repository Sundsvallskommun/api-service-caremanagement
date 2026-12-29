package se.sundsvall.caremanagement.lifecare.service.mapper;

import generated.se.sundsvall.lifecareintegrator.ActualisationProposal;
import generated.se.sundsvall.lifecareintegrator.ActualisationType;
import generated.se.sundsvall.lifecareintegrator.Lookup;
import generated.se.sundsvall.lifecareintegrator.ProposalCase;
import org.junit.jupiter.api.Test;
import se.sundsvall.caremanagement.lifecare.service.ActualisationProperties;

import static org.assertj.core.api.Assertions.assertThat;

class ActualisationAssemblerTest {

	/** The actualisation type verksamheten named for an EB återansökan. */
	private static final ActualisationProperties NAMES = new ActualisationProperties("Ek Återansökan Digital Ekonomiskt bistånd");

	@Test
	void linkedServiceIdIsTheServiceTheConfiguredTypeAccepts() {
		final var proposal = new ActualisationProposal()
			.addActualisationTypesItem(new ActualisationType()
				.id(1)
				.name("Ek Återansökan Digital Ekonomiskt bistånd")
				.addServiceTypesItem(new Lookup().id(27)))
			.addServicesItem(new ProposalCase().id(5).type(3))
			.addServicesItem(new ProposalCase().id(2).type(27));

		assertThat(ActualisationAssembler.linkedServiceId(proposal, NAMES)).contains(2);
	}

	@Test
	void linkedServiceIdIsEmptyWhenNoOpenServiceHasAnAcceptedType() {
		final var proposal = new ActualisationProposal()
			.addActualisationTypesItem(new ActualisationType()
				.id(1)
				.addServiceTypesItem(new Lookup().id(27)))
			.addServicesItem(new ProposalCase().id(5).type(3));

		assertThat(ActualisationAssembler.linkedServiceId(proposal, NAMES)).isEmpty();
	}

	@Test
	void linkedServiceIdIsEmptyWithoutProposal() {
		assertThat(ActualisationAssembler.linkedServiceId(null, NAMES)).isEmpty();
	}
}
