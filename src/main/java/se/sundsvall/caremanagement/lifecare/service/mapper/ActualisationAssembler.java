package se.sundsvall.caremanagement.lifecare.service.mapper;

import generated.se.sundsvall.lifecarefamilycare.PersonBasedAktualiseringProposalDTO;
import generated.se.sundsvall.lifecarefamilycare.PersonBasedAktualiseringsInfoDTO;
import generated.se.sundsvall.lifecarefamilycare.PersonBasedAktualiseringsServiceDTO;
import generated.se.sundsvall.lifecarefamilycare.PersonBasedAktualiseringsServiceTypeDTO;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Function;
import se.sundsvall.caremanagement.lifecare.service.ActualisationProperties;

import static java.util.Optional.ofNullable;
import static java.util.stream.Collectors.toSet;
import static se.sundsvall.caremanagement.lifecare.service.mapper.MapperUtil.normalize;

/**
 * Finds the person's EB insats in the FamilyCare actualisation proposal. The proposal's top-level {@code Services} are
 * everything the person has open anywhere in socialtjänsten — a vuxenutredning, a BoU-avgift — and only the
 * configured actualisation type's accepted service types tell the EB one apart.
 */
public final class ActualisationAssembler {

	private ActualisationAssembler() {}

	/**
	 * The person's open service (insats) that belongs to the configured actualisation type — for financial assistance,
	 * the EB insats rather than, say, a vuxenutredning the person also has open.
	 *
	 * @param  proposalDTO the FamilyCare actualisation proposal for the person; may be {@code null}
	 * @param  names       the configured catalogue names, of which only the actualisation type is used
	 * @return             the service id, or empty when the person has no open service of an accepted type
	 */
	public static Optional<Integer> linkedServiceId(final PersonBasedAktualiseringProposalDTO proposalDTO, final ActualisationProperties names) {
		return ofNullable(proposalDTO).flatMap(proposal -> actualisationType(proposal, names)
			.flatMap(type -> linkedId(proposal.getServices(), PersonBasedAktualiseringsServiceDTO::getType, PersonBasedAktualiseringsServiceDTO::getId,
				type.getServiceTypes(), PersonBasedAktualiseringsServiceTypeDTO::getId)));
	}

	/** The configured actualisation type, or the first offered one. */
	private static Optional<PersonBasedAktualiseringsInfoDTO> actualisationType(final PersonBasedAktualiseringProposalDTO proposal, final ActualisationProperties names) {
		final var candidates = ofNullable(proposal.getActualisationTypes()).orElseGet(List::of).stream()
			.filter(Objects::nonNull)
			.filter(type -> type.getId() != null)
			.toList();
		return candidates.stream()
			.filter(type -> normalize(type.getName()).equals(normalize(names.type())))
			.findFirst()
			.or(() -> candidates.stream().findFirst());
	}

	/**
	 * The first of the person's items whose type the chosen actualisation type accepts, or empty when the type accepts
	 * none.
	 */
	// typeOf is typed as a general Function returning a nullable Integer rather than a primitive ToIntFunction on
	// purpose: a candidate's type id can legitimately be absent, and accepted.contains(null) is a valid "not accepted"
	// answer here — a primitive int cannot carry that null, and ToIntFunction would NPE on unboxing it. That nullable
	// return is what trips java:S4276, hence the suppression.
	@SuppressWarnings("java:S4276")
	private static <T, U> Optional<Integer> linkedId(final List<T> candidates, final Function<T, Integer> typeOf, final Function<T, Integer> idOf,
		final List<U> acceptedTypes, final Function<U, Integer> acceptedTypeId) {

		final var accepted = ofNullable(acceptedTypes).orElseGet(List::<U>of).stream()
			.filter(Objects::nonNull)
			.map(acceptedTypeId)
			.filter(Objects::nonNull)
			.collect(toSet());

		return ofNullable(candidates).orElseGet(List::<T>of).stream()
			.filter(Objects::nonNull)
			.filter(candidate -> idOf.apply(candidate) != null)
			.filter(candidate -> accepted.contains(typeOf.apply(candidate)))
			.findFirst()
			.map(idOf);
	}
}
