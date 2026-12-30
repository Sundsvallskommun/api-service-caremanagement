# Deployment

## Every environment needs the pw-drakel variables

The application does not start without `INTEGRATION_PW_DRAKEL_URL`, `INTEGRATION_PW_DRAKEL_CLIENT_ID`,
`INTEGRATION_PW_DRAKEL_CLIENT_SECRET` and `INTEGRATION_PW_DRAKEL_TOKEN_URI`.

Done when every environment sets the four variables before this version is deployed there.

## pw-drakel and the engine must be ready first

careM no longer starts or correlates processes in Operaton. Before this version reaches an environment, pw-drakel must
run there with its process reports to careM. The financial assistance process definitions deployed without a tenant
must also be removed from the engine, so a key exists only in tenant DRAKEL. Pending `PaymentDecisionReceived` and
`ErrandWithdrawn` messages in `process_message_retry` move to the outbox when V1_39 runs and go to pw-drakel from then
on. Pending messages with any other name are not moved.

Done when pw-drakel runs and the engine holds the three definitions only under DRAKEL in every environment this
version is deployed to.

## Every environment needs the lifecare-integrator variables

careM reaches Lifecare only through api-service-lifecare-integrator, and the application does not start without
`INTEGRATION_LIFECARE_INTEGRATOR_URL`, `INTEGRATION_LIFECARE_INTEGRATOR_CLIENT_ID`,
`INTEGRATION_LIFECARE_INTEGRATOR_CLIENT_SECRET` and `INTEGRATION_LIFECARE_INTEGRATOR_TOKEN_URI`. Environments that
used to call Lifecare directly set the direct route's variables instead, and the new code ignores them:

- `INTEGRATION_LIFECARE_FAMILYCARE_` followed by `URL`, `DOMAIN`, `KEY`, `USER_KEY`, `PROVIDER`, `CONNECT_TIMEOUT` or
  `READ_TIMEOUT`.
- `INTEGRATION_LIFECARE_PROFESSIONALWEB_` followed by `URL`, `DOMAIN`, `FEDERATION_PROFILE`, `USERNAME`, `PASSWORD`,
  `SESSION_TTL`, `PROVIDER`, `CONNECT_TIMEOUT` or `READ_TIMEOUT`.

The lookback months and the open actualisation statuses moved to `lifecare.case`, so an environment that overrides
`INTEGRATION_LIFECARE_FAMILYCARE_LOOKBACK_MONTHS` or `INTEGRATION_LIFECARE_FAMILYCARE_OPEN_ACTUALISATION_STATUSES`
sets `LIFECARE_CASE_LOOKBACK_MONTHS` or `LIFECARE_CASE_OPEN_ACTUALISATION_STATUSES` instead. Which environments are affected is not visible from this repo.

Done when every environment sets the four variables before this version is deployed there, and the unused ones are
removed from its configuration.

## The messaging and templating variables are no longer read

careM no longer has the messaging and templating clients. `INTEGRATION_MESSAGING_` and `INTEGRATION_TEMPLATING_`
followed by `URL`, `CLIENT_ID`, `CLIENT_SECRET` or `TOKEN_URI` are ignored and no longer needed to start.

Done when they are removed from every environment's configuration.

## The eligibility check no longer answers RECENTLY_CLOSED

The recently-closed guard is removed. The eligibility response no longer has the reason code `RECENTLY_CLOSED` or the
fields `reopenableErrandId` and `closedAt`, which were set only with it. The guard was off everywhere, so no response
carried them, but drakel must not depend on them. `FINANCIAL_ASSISTANCE_RECENTLY_CLOSED_ENABLED` is ignored.

Done when drakel is checked and the variable is removed from every environment's configuration.

## lifecare-integrator's family-care delete and prints must be deployed first

careM deletes a normberäkning and reads the decision, calculation and document PDFs through lifecare-integrator's
`/{municipalityId}/family-care/` operations, and calls none of its `/professional-web/` resources. An integrator
without those operations answers 404 on each of them. The print templates of the decision, calculation and document
PDFs are now set in the integrator: careM no longer reads `INTEGRATION_LIFECARE_PROFESSIONALWEB_DECISION_PRINT_TEMPLATE_ID`,
`_CALCULATION_PRINT_TEMPLATE_ID` or `_DOCUMENT_PRINT_TEMPLATE_ID`.

Done when every environment runs an integrator with the operations and its print templates before this version is
deployed there, and the three unused variables are removed from careM's configuration.

## lifecare-integrator's family-care payments and drakel's new payment form go out with this version

careM reads and registers payments through the integrator's `/{municipalityId}/family-care/services/{serviceId}/payments`
and `/payments/options`. An integrator without them answers 404, which careM passes on to the caseworker. The body of
`POST …/lifecare/payments` changed as well: betalsätt and payee are given by code and id, and the recipient as an
object, so drakel's payment form must change with it.

Done when every environment runs an integrator with the family-care payments before this version is deployed there,
and drakel's new payment form is deployed together with it.

## lifecare-integrator's family-care decisions and the test decision maker

careM reads, registers and changes beslut through the integrator's `/{municipalityId}/family-care/` decision resources,
and an integrator without them answers 404. careM no longer reads
`INTEGRATION_LIFECARE_PROFESSIONALWEB_TEST_DECISION_MAKER`: a test environment sets the integrator's
`integration.lifecare-professionalweb.test-decision-maker` instead. `LifecareDecisionView` no longer carries
`decisionMaker`, and `LifecareDecisionType` no longer carries `requiresFromDate` or `requiresToDate`.

Done when every environment runs an integrator with the family-care decisions before this version is deployed there,
every test environment sets its decision maker in the integrator, and the unused variable is removed from careM's
configuration.

## lifecare-integrator's family-care normberäkningar

careM creates, reads and changes a normberäkning, and reads the previous one, through the integrator's
`/{municipalityId}/family-care/` norm-calculation resources, and an integrator without them answers 404.
`NormberakningPreviousPerson` no longer carries `deviationDays` or `relationType`, which drakel does not show.

Done when every environment runs an integrator with the family-care normberäkningar before this version is deployed
there.

## lifecare-integrator's family-care jobbstimulans and drakel's period form

careM reads and adds jobbstimulans periods through the integrator's
`/{municipalityId}/family-care/services/{serviceId}/job-stimulus-periods`, and an integrator without it answers 404.
`DELETE …/lifecare/job-stimulus-periods/{periodId}` is gone, and `LifecareJobStimulusPeriodRequest` no longer takes
`role`: a period is always the sökande's. drakel calls neither, but its contract and the BFF comment on careM refusing
a medsökande are out of date.

Done when every environment runs an integrator with the family-care jobbstimulans before this version is deployed
there, and drakel's contract no longer names `role`.

## lifecare-integrator's family-care bevakningar

careM reads, creates, changes and removes bevakningar through the integrator's
`/{municipalityId}/family-care/services/{serviceId}/reminders`, and an integrator without it answers 404. A date in
the past and an unknown priority or status now answer 422 in the integrator's English words, where careM answered 400
in Swedish.

Done when every environment runs an integrator with the family-care bevakningar before this version is deployed
there.

## lifecare-integrator's family-care journal notes and documents

careM reads, creates and changes journal notes and documents, and reads the section status's normberäkningar, through
the integrator's `/{municipalityId}/family-care/` record and norm-calculation resources, and an integrator without them
answers 404. A note or document type Lifecare does not offer now answers 422 in the integrator's English words, where
careM answered 400. A create answers only the new record's id and category, and no `Location` when Lifecare gives no
id.

Done when every environment runs an integrator with the family-care journal notes and documents before this version
is deployed there.

## Deploy careM before lifecare-integrator's ownership checks

lifecare-integrator's ownership checks make `POST /{municipalityId}/actualisations/{actualisationId}/attachments`
require a `partyId` part. careM sends the applicant's partyId on it. An integrator without the checks ignores it.

Done when every environment runs this careM version before the integrator's ownership checks are deployed there.

## lifecare-integrator's attached-file operation must be deployed first

careM reads a stored document's PDF from lifecare-integrator's
`GET /{municipalityId}/family-care/persons/{partyId}/documents/{id}/file`, and an integrator without it answers 404, so
the PDF cannot be opened from the records tab.

Done when every environment runs an integrator with the operation before this version is deployed there.

## careM calls Operaton's engine-rest before api-operaton drops its facade

careM evaluates the rule tables through `/engine-rest/decision-definition/key/{key}/evaluate` on
`INTEGRATION_OPERATON_URL`, no longer through api-operaton's `/{municipalityId}/decision-definitions/evaluate`, which
api-operaton removes. An environment whose `Decision_*` tables are deployed under a tenant sets
`INTEGRATION_OPERATON_TENANT_ID`; without it those tables answer 404 and every rule check fails. Which tenant they
have can be read with `GET /engine-rest/decision-definition?key=Decision_utgiftRegelverk&latestVersion=true`.

Done when every environment runs this version, with its tenant set where the tables have one, before api-operaton
without the facade is deployed there.

## Deploy careM before lifecare-integrator's access log

lifecare-integrator's access log version answers 400 to a call without `X-Sent-By`. careM sends it from event
listeners and scheduled jobs only from this version on. An integrator without the access log ignores the header.

Done when every environment runs this careM version before the integrator's access log version is deployed there.

## Financial assistance errands with a process in Operaton at cutover

An errand whose process started in Operaton before this version has an instance without a tenant, which pw-drakel
does not know. careM keeps its `processInstanceId`, so neither the start retry nor a caseworker release starts it
again, and its decision and withdrawal go to pw-drakel for a process that does not exist there. For each environment:
list the financial assistance errands that are not closed and have a `processInstanceId`, end their old instances in
the engine, and set `processInstanceId` back to null in the database. The column cannot be changed through the API.
The start retry, or the caseworker's release, then starts them again in DRAKEL.

Done when no open financial assistance errand points at an instance outside DRAKEL in any environment.

## Keep the process messages that gave up

V1_39 drops `process_message_retry`. Its rows with status `GAVE_UP` are the messages Operaton never took, and they are
not moved to the outbox. Export them before the migration runs, so someone can check which errands they concern.

Done when the `GAVE_UP` rows of every environment are exported before V1_39 runs there.
