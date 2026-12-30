# Decisions needed

## Circuit breaker settings for the Lifecare clients

`application.yml` configures the `lifecare-integrator` breaker only with which failures count, on
`base-config: default`, and the `operaton` breaker with `base-config: default` and client problems ignored. Their
thresholds are whatever dept44 gives them by default. Not checked what that is.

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

## Which FamilyCare statuses mean an open case

`lifecare.case.open-actualisation-statuses` holds `Aktuell`, a guess not checked against production
Lifecare. `financial-assistance.eligibility.require-open-case` stays off until it is, so the eligibility check counts
any Lifecare footprint as an existing case.

Done when the status values are confirmed against production and `require-open-case` is switched on, or it is
decided that a footprint is enough.

## Reading one user's actions in the event log

`GET /{municipalityId}/{namespace}/events` (`src/main/java/se/sundsvall/caremanagement/eventlog/api/ActorEventResource.java`)
returns everything one user has done across errands. The read is not itself recorded in the event log, because
`eventlog/web/ErrandEventWebConfiguration.java` logs only paths under `/errands/**`, and anyone with a valid
`X-Sent-By` may call it.

Done when the business has decided who may follow up a user this way and whether the follow-up is logged, and the
code enforces that.

## Avvisning and delvis bifall are finalized as bifall

`LifecareDecisionMapper` reads a decision type's outcome from Lifecare's category: 0 is `BIFALL`, 10 is `AVSLAG`. On
Lifecare test, "Ek Ansökan avvisas" (439) and "delvis bifall" (438) are both category 0, so careM offers them as bifall,
saves them and finalizes the errand as `BIFALL` with an amount, in its own decision and in the event log. No Lifecare
field marks either of them; only the code or the name does, and both are set per installation.

Done when the business decides whether avvisning is hidden from drakel, finalized as avslag, or gets an outcome of its
own, and whether delvis bifall is finalized as `DELAVSLAG`.
