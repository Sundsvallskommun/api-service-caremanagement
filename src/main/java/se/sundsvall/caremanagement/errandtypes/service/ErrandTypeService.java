package se.sundsvall.caremanagement.errandtypes.service;

import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import se.sundsvall.caremanagement.core.service.registry.ErrandTypeContribution;
import se.sundsvall.caremanagement.core.service.registry.ErrandTypeRegistry;
import se.sundsvall.caremanagement.errandtypes.api.model.ErrandTypeSchema;
import se.sundsvall.caremanagement.errandtypes.api.model.StatusDefinition;
import se.sundsvall.caremanagement.stakeholders.api.model.RoleDefinition;
import se.sundsvall.caremanagement.stakeholders.service.StakeholderRoleRegistry;
import se.sundsvall.dept44.problem.Problem;

import static org.springframework.http.HttpStatus.NOT_FOUND;

@Service
public class ErrandTypeService {

	private final ErrandTypeRegistry typeRegistry;
	private final StakeholderRoleRegistry roleRegistry;
	private final Map<String, ErrandTypeSchemaContribution> schemaBySlug;

	ErrandTypeService(final ErrandTypeRegistry typeRegistry, final StakeholderRoleRegistry roleRegistry,
		final List<ErrandTypeSchemaContribution> schemaContributions) {
		this.typeRegistry = typeRegistry;
		this.roleRegistry = roleRegistry;
		this.schemaBySlug = schemaContributions.stream()
			.collect(Collectors.toUnmodifiableMap(ErrandTypeSchemaContribution::typeSlug, Function.identity()));
	}

	public List<ErrandTypeSchema> findAll() {
		return typeRegistry.knownSlugs().stream()
			.sorted()
			.map(this::toSchema)
			.toList();
	}

	public ErrandTypeSchema findBySlug(final String typeSlug) {
		if (!typeRegistry.exists(typeSlug)) {
			throw Problem.valueOf(NOT_FOUND, "No errand type with slug '" + typeSlug + "'");
		}
		return toSchema(typeSlug);
	}

	private ErrandTypeSchema toSchema(final String typeSlug) {
		final ErrandTypeContribution type = typeRegistry.get(typeSlug);
		final Optional<ErrandTypeSchemaContribution> schema = Optional.ofNullable(schemaBySlug.get(typeSlug));

		return ErrandTypeSchema.create()
			.withTypeSlug(typeSlug)
			.withDisplayName(type.displayName())
			.withApplicationType(schema.map(ErrandTypeSchemaContribution::applicationType).orElse(null))
			.withStatuses(type.statusDisplayNames().entrySet().stream()
				.map(e -> new StatusDefinition(e.getKey(), e.getValue()))
				.toList())
			.withRoles(roleRegistry.rolesFor(typeSlug).stream()
				.sorted(Comparator.comparing(RoleDefinition::code))
				.toList())
			.withFields(schema.map(ErrandTypeSchemaContribution::fields).orElseGet(List::of))
			.withDecisionOptions(schema.map(ErrandTypeSchemaContribution::decisionOptions).orElseGet(List::of));
	}
}
