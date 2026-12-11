# Decisions needed

## Keep or remove the messaging and templating clients

`messaging/integration/MessagingClient.java` and `templating/integration/TemplatingIntegration.java` have no callers in
`src/main`. The application still needs their `INTEGRATION_MESSAGING_*` and `INTEGRATION_TEMPLATING_*` environment
variables to start. See [messaging](../integrations/messaging.md) and [templating](../integrations/templating.md).

Done when they are either used by a flow or removed together with their configuration.

## Municipality id fixed in code for the integrator's ProfessionalWeb route

`lifecare/professionalweb/ProfessionalWebClient.java` always calls the integrator with
municipality `2281`. That holds while there is one Lifecare, but it is the only municipality id in the integration
code that is not configuration.

Done when it is configuration, or an ADR records why it stays in code.

## Circuit breaker settings for the Lifecare clients

`application.yml` configures the `lifecare-integrator-professionalweb` breaker only with which failures count, on
`base-config: default`, and the `operaton` breaker with `base-config: default` and client problems ignored. Their
thresholds, and all of the `lifecare-integrator` breaker, are whatever dept44 gives them by default. Not checked what that is.

Done when the defaults are known and either accepted in [the integration files](../integrations/) or overridden in
`application.yml`.

## The BFF looks up the SSBTEK personnummer a second time

For the SSBTEK view, careM resolves each person's personnummer through Citizen and then drops it from the answer.
The drakel BFF (`web-app-drakel/backend/src/services/errand-ssbtek.service.ts`) asks Citizen again for the same
people to fill its Personnummer column. Each page view makes two Citizen lookups per person.

Done when careM returns the personnummer it already resolved and the BFF stops its own lookup, or when the team
decides that the answer keeps leaving it out.

## Unit tests build the schema with Hibernate, not Flyway

The `junit` profile sets Hibernate's schema action to `update` with Flyway off, so a migration missing for an entity
change is caught only by the integration tests (`it` validates against Flyway). See [data-model.md](../data-model.md).

Done when the unit tests run the migrations, or the team accepts that only the integration tests check them.

## The errand version in process reports is not checked

`process/service/ErrandProcessService.java` accepts `errandVersion` in a process report but never compares it,
because `ErrandEntity` has no `@Version`. A report from a work step that read a stale errand is taken as current.

Done when errands get optimistic locking and a report with a stale version is answered `412`, or when it is decided
never to check it.

## The recently-closed guard counts the wrong errands

`financial-assistance.eligibility.recently-closed-enabled` is off. The guard counts careM errands in status `CLOSED`,
but a careM errand is one month's application and ends `PAID` → `CLOSED`, so next month's ordinary renewal would be
frozen as `NEEDS_MANUAL_REVIEW` and routed as recently closed. It is meant for an EB insats that ended in Lifecare
(kvarlistan v07). The window, `recently-closed-window-days` (30), is a policy value not yet confirmed with a jurist.
See `types/financialassistance/service/RecentlyClosedErrandService.java`.

Done when the guard reads an ended Lifecare insats and its window is confirmed, or the guard is removed.

## Which FamilyCare statuses mean an open case

`integration.lifecare-familycare.open-actualisation-statuses` holds `Aktuell`, a guess not checked against production
Lifecare. `financial-assistance.eligibility.require-open-case` stays off until it is, so the eligibility check counts
any Lifecare footprint as an existing case.

Done when the status values are confirmed against production and `require-open-case` is switched on, or it is
decided that a footprint is enough.

## Actualisation values verksamheten has not named

`lifecare.actualisation` holds the catalogue entries named in Regelverk Drakel (2026-09-21). Specify type, working
status, service and investigation still take Lifecare's first offered value, and so does a configured name Lifecare
no longer offers. The regelverk's "Handläggare = Rakel" conflicts with `CaseworkerResolver`, which sets the
applicant's previous caseworker. See `lifecare/service/ActualisationProperties.java`.

Done when verksamheten has named the remaining values, decided whether a missing name should refuse the
actualisation, and settled the caseworker.
