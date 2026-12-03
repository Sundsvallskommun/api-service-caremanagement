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

## Where the process's Lifecare steps belong

pw-drakel's financial assistance process reaches Lifecare through careM: `…/fa/actualisation` creates the
actualisation, `…/fa/calculation/prepare` creates the normberäkning proposal, and `…/fa/payment-status` reads the
payments. Whether these steps should stay in careM or move into pw-drakel is not decided. What a move has to account
for:

- careM stores what the steps create on the errand: the insats (`lifecareServiceId`), the normberäkning
  (`lifecareCalculationId`), the payments (`lifecarePaymentIds`), the actualisation as a `Decision(ACTUALISATION)` and
  the marker that keeps a retry from creating a second actualisation.
- careM takes the Lifecare keys from the errand, never from the caller, through
  `types/financialassistance/service/lifecare/LifecareErrandService.java`. A caller that could name an insats or a
  person could reach any client in Lifecare.
- Every call uses careM's account at the integrator, see [lifecare-familycare.md](../integrations/lifecare-familycare.md).
- careM logs each Lifecare access on the errand through `LifecareAccessRecorder`, and the steps above do so too.
- The income threshold comparison in `types/financialassistance/service/IncomeChangeFeeder.java` waits on this
  decision, since it compares with the previous normberäkning that the prepare step reads.

Done when the decision is recorded as an ADR.
