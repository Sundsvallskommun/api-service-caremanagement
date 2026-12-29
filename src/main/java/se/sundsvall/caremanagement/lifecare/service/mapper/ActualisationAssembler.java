package se.sundsvall.caremanagement.lifecare.service.mapper;

import generated.se.sundsvall.lifecareintegrator.ActualisationProposal;
import generated.se.sundsvall.lifecareintegrator.ActualisationType;
import generated.se.sundsvall.lifecareintegrator.Lookup;
import generated.se.sundsvall.lifecareintegrator.ProposalCase;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Function;
import se.sundsvall.caremanagement.lifecare.service.ActualisationProperties;

import static java.util.Optional.ofNullable;
import static java.util.stream.Collectors.toSet;
import static se.sundsvall.caremanagement.lifecare.service.mapper.MapperUtil.normalize;

public final class ActualisationAssembler {

	private ActualisationAssembler() {}

	// The proposal's services are everything the person has open across social services; only the actualisation type's
	// accepted service types single out the financial assistance one.
	public static Optional<Integer> linkedServiceId(final ActualisationProposal proposalDTO, final ActualisationProperties names) {
		return ofNullable(proposalDTO).flatMap(proposal -> actualisationType(proposal, names)
			.flatMap(type -> linkedId(proposal.getServices(), ProposalCase::getType, ProposalCase::getId,
				type.getServiceTypes(), Lookup::getId)));
	}

	private static Optional<ActualisationType> actualisationType(final ActualisationProposal proposal, final ActualisationProperties names) {
		final var candidates = ofNullable(proposal.getActualisationTypes()).orElseGet(List::of).stream()
			.filter(Objects::nonNull)
			.filter(type -> type.getId() != null)
			.toList();
		return candidates.stream()
			.filter(type -> normalize(type.getName()).equals(normalize(names.type())))
			.findFirst()
			.or(() -> candidates.stream().findFirst());
	}

	// A candidate's type id can be null, which a ToIntFunction would NPE on when unboxing.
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
