# Lifecare Integrator

api-service-lifecare-integrator. It runs inside the municipal network and is careM's only way to Lifecare. careM
calls it through one Feign client, `LifecareIntegratorClient`, for the FamilyCare reads and writes, the typed
family-care operations and the few pass-through calls left, with `integration.lifecare-integrator.url`, the
`lifecare-integrator` OAuth2 registration and the `lifecare-integrator` circuit breaker. Everything goes through
`LifecareIntegratorIntegration`, the one class the type modules call.

## Used by

- The person-based FamilyCare reads and writes, from the services in `lifecare/service/`. They back the financial
  assistance flows in `types/financialassistance` and work on the integrator's own types:
  |           Service            |                                         Calls                                          |                                 Used for                                 |
  |------------------------------|----------------------------------------------------------------------------------------|--------------------------------------------------------------------------|
  | `LifecareCaseService`        | `getPerson`, `getActualisations`, `getDecisions`, `getCalculations`                    | Eligibility, the protected-identity gate, renewal prefill, the household |
  | `LifecareCaseHistoryService` | `getCalculations`, `getDecisions`, `getPayments`, `getDocuments`, `getDocumentContent` | Decision proposal, proposal basis, Lifecare records, calculation sync    |
  | `ActualisationService`       | `getActualisationProposal`, `getActualisations`, `postActualisationAttachment`         | The EB insats lookup, the actualisations list and the archive uploads    |
  | `CalculationService`         | `getCalculationProposal`, `createCalculation`                                          | Writing the calculation (normberäkning) back                             |
  | `PaymentStatusService`       | `getPayments`                                                                          | Payment status of an errand                                              |

- The financial assistance resources under `/{municipalityId}/{namespace}/errands/financial-assistance`, mostly below
  `/{errandId}/lifecare`, and the finalize flow. See [architecture.md](../architecture.md) for the endpoints.

|                 Caller in `types/financialassistance/service/lifecare/`                  |                       What it uses                        |
|------------------------------------------------------------------------------------------|-----------------------------------------------------------|
| `ErrandLifecarePaymentService`, `LifecarePaymentRegistrationService`                     | Family-care payments                                      |
| `LifecareDecisionService`, `LifecareFinalizeService`                                     | Family-care decisions; the beslut PDF                     |
| `calculation/ErrandLifecareCalculationService`, `calculation/ErrandNormberakningService` | Family-care normberäkningar; the beräkning PDF            |
| `calculation/SurplusCalculationRemover`                                                  | The removal of a beräkning careM created twice            |
| `ErrandLifecareJobStimulusService`                                                       | Family-care jobbstimulans                                 |
| `LifecareReminderService`                                                                | Family-care bevakningar                                   |
| `LifecareRecordService`                                                                  | Family-care journal notes and documents; the document PDF |
| `LifecareSectionStatusService`                                                           | Family-care normberäkningar and payments                  |

## Calls

FamilyCare, all under `/{municipalityId}`:

|                                      Call                                       |      Stands in for FamilyCare's      |
|---------------------------------------------------------------------------------|--------------------------------------|
| `GET /person`                                                                   | `Persons`                            |
| `GET /actualisations`, `/calculations`, `/decisions`, `/payments`, `/documents` | The period reads                     |
| `GET /documents/{documentId}/content?partyId=`                                  | `DocumentContent`                    |
| `GET /actualisations/proposal`, `GET /calculations/proposal`                    | The two proposals                    |
| `POST /calculations`                                                            | The create, answering the created id |
| `POST /actualisations/{actualisationId}/attachments`                            | The attachment upload                |

Family care, typed, under `/{municipalityId}/family-care`:

|                             Call                             |                                             What it does                                              |
|--------------------------------------------------------------|-------------------------------------------------------------------------------------------------------|
| `GET /services/{serviceId}/payments/options`                 | What a payment can be registered with: betalsätt, payees, konteringsrader, saldon, months, a proposal |
| `GET /services/{serviceId}/payments`                         | The payments registered on the insats                                                                 |
| `POST /services/{serviceId}/payments`                        | Registers a payment, answering its id                                                                 |
| `GET /services/{serviceId}/decision-types`                   | The beslutstyper active on the insats, each with Lifecare's category                                  |
| `GET /decision-types/{code}/reasons`                         | The orsaker a beslut of the beslutstyp can give                                                       |
| `GET /decisions/{decisionId}`                                | A saved beslut, without personnummer                                                                  |
| `POST /services/{serviceId}/decisions`                       | Registers a beslut, read with the normberäkning given as `calculationId`, answering its id            |
| `PUT /decisions/{decisionId}`                                | Changes a saved beslut                                                                                |
| `GET /services/{serviceId}/norm-calculations`                | The insats's latest normberäkningar, each with whether it is slutlig                                  |
| `GET /services/{serviceId}/norm-calculations/catalogue`      | The norms and types a new normberäkning on the insats can name                                        |
| `POST /services/{serviceId}/norm-calculations`               | Creates a normberäkning from careM's draft, answering it as Lifecare counted it                       |
| `GET /norm-calculations/{calculationId}`                     | A saved normberäkning with its rows, summering and catalogue                                          |
| `PATCH /norm-calculations/{calculationId}`                   | Makes one change to a normberäkning, or saves it again or as slutlig, answering it recounted          |
| `GET /persons/{partyId}/calculations/previous?before=`       | The person's normberäkning with the latest period before the month                                    |
| `GET /services/{serviceId}/job-stimulus-periods`             | The sökandes and then the medsökandes jobbstimulans periods                                           |
| `POST /services/{serviceId}/job-stimulus-periods`            | Adds a jobbstimulans period for the sökande, answering every period after the save                    |
| `GET /services/{serviceId}/reminders`                        | The bevakningar on the insats and on what is under it, soonest first, without personnummer            |
| `GET /services/{serviceId}/reminders/options`                | The active priorities and statuses, and the ones Lifecare proposes                                    |
| `POST /services/{serviceId}/reminders`                       | Creates a manual bevakning for the applicant's partyId, bevakad av the insats's caseworker            |
| `PUT`, `DELETE /services/{serviceId}/reminders/{reminderId}` | Changes or removes a bevakning on the insats                                                          |
| `GET /persons/{partyId}/records?areas=`                      | The person's journal notes and documents written under one of the areas                               |
| `GET /persons/{partyId}/journal-notes/contents?areas=`       | The bodies of those journal notes                                                                     |
| `GET /persons/{partyId}/documents/contents?areas=`           | The bodies of those documents that have one                                                           |
| `GET`, `PUT /persons/{partyId}/journal-notes/{id}?areas=`    | Reads or changes one of those journal notes                                                           |
| `GET`, `PUT /persons/{partyId}/documents/{id}?areas=`        | Reads or changes one of those documents                                                               |
| `GET /services/{serviceId}/journal-note-types`               | The note types a new journal note on the insats can have                                              |
| `GET /services/{serviceId}/document-types`                   | The document types a new document on the insats can have, blanketter left out                         |
| `POST /services/{serviceId}/journal-notes`, `/documents`     | Writes a journal note or a document on the insats, answering its id when Lifecare gives one           |

Pass-through, under `/2281/professional-web/`, for what the integrator has no typed operation for:

|    Area     |                                                    Resources                                                     |
|-------------|------------------------------------------------------------------------------------------------------------------|
| Calculation | `DELETE calculations/{calculationId}`                                                                            |
| Prints      | `GET calculations/{calculationId}/pdf`, `decisions/{decisionId}/pdf`, `documents/{id}/pdf`, as `application/pdf` |

The integrator makes the matching api2 or print call in Lifecare. The model of every call that has a body is generated
from `src/main/resources/integrations/lifecare-integrator-api.yaml` into `generated.se.sundsvall.lifecareintegrator`.

## Authentication

OAuth2 client credentials, registration `lifecare-integrator`. See `LifecareIntegratorConfiguration`. The url, client id, client secret and token uri have no defaults. The application does not start without
`INTEGRATION_LIFECARE_INTEGRATOR_URL`, `_CLIENT_ID`, `_CLIENT_SECRET` and `_TOKEN_URI`.

Lifecare itself wants a signed-in session of an integration account, not an API key. The integrator holds the account
and the session, and does the session escalation. careM authenticates only to the integrator.

## Headers

The integrator logs who read or changed which Lifecare object, and refuses a call without `X-Sent-By` with 400. A read
it cannot log is refused with 503, which careM passes on as 502 like any other integrator failure. This log is the only
one of careM's Lifecare accesses, and careM does not read it, see
[adr/0002](../adr/0002-lifecare-access-logged-by-integrator.md).

- `X-Sent-By`: a parameter on each method of the client, filled in by `IntegratorSender` when
  `LifecareIntegratorIntegration` calls it. On a request thread dept44's own Feign
  interceptor already sends the caller's identity, so careM passes `null` and the header goes out once. Event
  listeners and scheduled jobs have no caller, so careM passes `caremanagement; type=custom`. Without it the protected
  identity check of a new errand and the nightly message archive would fail.
- `X-Reference`: the errand id, which the integrator stores on each log row so the rows can be found per errand.
  careM sends it on every call made for an errand, as a parameter on each method of the client. Calls with no
  errand send no header. On FamilyCare those are the eligibility check, the renewal prefill, the actualisation
  listing, an actualisation archived without an errand id, the payment status check without one, and the decision
  reasons catalogue, which belongs to a decision type and not to an errand.

## Code and configuration

- `src/main/java/se/sundsvall/caremanagement/lifecare/integration/integrator/`: the client, its error decoder and
  circuit breaker predicate, and `LifecareIntegratorIntegration`, which the other modules call.
- Callers: `src/main/java/se/sundsvall/caremanagement/types/financialassistance/service/lifecare/`.
- Configuration: `integration.lifecare-integrator` in `application.yml`, plus the `lifecare-integrator` registration
  under `spring.security.oauth2.client`. The areas whose journal notes and documents are shown are
  `financial-assistance.lifecare.record-areas`. The print templates are configured in the integrator, not here.
  `integration.lifecare-familycare` holds only `LifecareCaseService`'s lookback window and open actualisation
  statuses.

## Behaviour worth knowing

- **The integrator takes partyIds.** Arguments pass straight through, and its answers carry partyIds. careM never
  passes it a personnummer. A document's content and an attachment upload name the applicant's partyId too, and the
  integrator refuses with 404 a document or actualisation that is not that person's. The nightly message archive skips
  an errand without an applicant. A print is Lifecare's own PDF and carries Lifecare's personnummer.
- **A person the integrator cannot resolve has a `null` partyId.** `LifecareCaseService` keeps that person and
  marks the previous household and family as incomplete.
- **The create is checked before it is sent.** A calculation without `normId` or its dates answers 400 naming the
  missing fields instead of reaching the integrator.
- **Two ways of failing.** The person-based FamilyCare reads and writes turn any failure into a 502 naming the action
  and the upstream status. The other calls pass the integrator's 400, 403, 404, 409 and 422 on, so a caseworker sees
  Lifecare's reason, and make anything else a 502. A typed call answered without a body is empty.
- **One error decoder.** `LifecareIntegratorErrorDecoder` (with `LifecareIntegratorErrors`) keeps the integrator's
  status for 400, 403, 404, 409 and 422 and its `detail`, which carries Lifecare's sentence when there is one. A
  problem without a detail gets `lifecare-integrator answered <status>`. It keeps 503 as well, which the integrator
  answers when it refused without trying. Anything else, a timeout, an integrator that cannot be reached or an open
  circuit is a 502. A 401 whose `WWW-Authenticate` says `invalid_token` is retryable, so dept44's OAuth2 retryer drops
  the token and tries once more with a new one.
- **One breaker for every call.** `LifecareIntegratorCircuitBreakerFailures` does not count 400, 403, 404, 409, 422 or
  503 against the `lifecare-integrator` breaker, so refused writes do not open it. Other failures, such as Lifecare's
  session being down, open it for every call: the protected identity check of a new errand and the nightly message
  archive then fail fast with the rest.
- **An unknown person is empty only for the right 404.** `getPerson` answers empty when the integrator says
  `No person found for partyId`. Its other 404, when Party cannot resolve the partyId, stays a failure.
- **The read timeout is 90 s.** An attachment upload onto an actualisation took 41.5 s against the live API on
  2026-09-23, and the integrator's own read timeout to FamilyCare was raised to 90 s to match. The two are equal, so a
  FamilyCare call that runs the full 90 s may be cut in careM first. The timeout skips the error decoder, so that
  failure arrives without Lifecare's explanation. Raise careM's timeout above the integrator's if it happens.
- **The pass-through calls always name municipality 2281.** The typed family-care calls pass the errand's. It is
  hard-coded in `LifecareIntegratorIntegration`. careM holds no Lifecare session and registers no health indicator for
  Lifecare or the integrator.
- **A print that is not a PDF is a 502.** The integrator answers the parameter questions some templates ask, such as
  "Beslut" for a decision with a medsökande, so careM only checks that the answer starts with `%PDF`.
- **The payment register is checked by the integrator.** It refuses with 422 what Lifecare does not offer on the
  insats or a person without hushåll on the payment date, and with 409 a payment Lifecare already holds. careM holds
  the errand's row lock over the call, so a double click waits and is then refused by that check. Its 502 means the
  payment may have been registered, and careM tells the caseworker to check Lifecare. Its 503, and careM's own open
  breaker, mean nothing was sent, and careM says so. The create is never retried.
- **The decision is checked by the integrator.** It refuses with 422 what Lifecare does not offer on the insats: the
  beslutstyp, a period the beslutstyp requires, the caller as beslutsfattare, a missing orsak for a medsökande, write
  protection without a message, a locked beslut and a changed beslutstyp. Its texts are English. careM refuses on its
  own only a beslutstyp whose category it does not register, after reading the insats's beslutstyper. A test
  environment's beslutsfattare is set in the integrator. The create is never retried; its 502 means the beslut may
  have been saved, and careM tells the caseworker to check Lifecare.
- **The normberäkning is placed and counted by the integrator.** careM sends its draft by catalogue names and
  partyIds, leaving out a person without a partyId, and each change in the tab as one change. The integrator places
  the members, carries their days over from the insats's previous beräkning, counts the amounts, the shared costs and
  jobbstimulans, and refuses with 422, in English, what Lifecare's catalogue or household does not have. careM creates
  the beräkning before it is final, links it to the errand, and only then saves it as slutlig, so a failed finalize
  leaves a linked beräkning. The create is never retried; a failure other than a refusal means it may have been saved.
- **The jobbstimulans period is added by the integrator.** careM sends the start and, when the caseworker set one,
  the end; the integrator keeps the other periods and, without an end, sets Lifecare's. A period is only ever added
  for the sökande, and careM removes none. Its 502 means the period may have been saved.
- **The bevakning is checked by the integrator.** It finds the insats's manual bevakning type and caseworker, and
  refuses with 422, in English, a date in the past (on a change only when the date changes), a priority or status
  that is not active, and an insats without a caseworker. A bevakning that is not on the insats answers 404.
- **Journal notes and documents are filtered by the integrator.** careM sends the applicant's partyId and the
  configured areas. The integrator keeps the records whose owner starts with one of them, and answers 404 for a
  record read or changed by id outside them, so an errand reaches neither another person's record nor another
  unit's. It refuses with 422 a note or document type Lifecare does not offer, and with 409 a change to a
  write-protected or locked record. A create answers only the new id, or nothing; careM then answers without a `Location`.
- **A stored document's PDF comes from FamilyCare.** A written document or a blankett is printed through the
  pass-through. Any other document is read from FamilyCare's documents, picked by the row's title and date: none
  answers 404, several 409.
- **Nothing is logged.** Feign logging is pinned to `NONE`, and the pass-through paths `/**/professional-web/**` are
  also excluded from logbook in `application.yml`.

