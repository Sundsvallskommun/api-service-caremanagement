# Lifecare Integrator

api-service-lifecare-integrator. It runs inside the municipal network and is careM's only way to Lifecare. careM
calls it through one Feign client, `LifecareIntegratorClient`, for both the FamilyCare reads and writes and the
ProfessionalWeb resources, with `integration.lifecare-integrator.url`, the `lifecare-integrator` OAuth2 registration
and the `lifecare-integrator` circuit breaker. Everything goes through `LifecareIntegratorIntegration`, the one class
the type modules call.

## Used by

- FamilyCare: everything that uses [Lifecare FamilyCare](lifecare-familycare.md). `LifecareIntegratorIntegration`
  implements its `LifecareFamilyCare` contract.
- Payments: `ErrandLifecarePaymentService` (`FinancialAssistanceLifecarePaymentResource`), the payment registration in
  `LifecarePaymentRegistrationService` and the payment check in `LifecareSectionStatusService`, all in
  `types/financialassistance/service/lifecare/`.
- ProfessionalWeb: every ProfessionalWeb call, see
  [Lifecare ProfessionalWeb](lifecare-professionalweb.md).

See [architecture.md](../architecture.md) for the endpoints behind them.

## Calls

FamilyCare, all under `/{municipalityId}`:

|                                      Call                                       |      Stands in for FamilyCare's      |
|---------------------------------------------------------------------------------|--------------------------------------|
| `GET /person`                                                                   | `Persons`                            |
| `GET /actualisations`, `/calculations`, `/decisions`, `/payments`, `/documents` | The period reads                     |
| `GET /documents/{documentId}/content`                                           | `DocumentContent`                    |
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
| `GET /services/{serviceId}/norm-calculations/catalogue`      | The norms and types a new normberäkning on the insats can name                                        |
| `POST /services/{serviceId}/norm-calculations`               | Creates a normberäkning from careM's draft, answering it as Lifecare counted it                       |
| `GET /norm-calculations/{calculationId}`                     | A saved normberäkning with its rows, summering and catalogue                                          |
| `PATCH /norm-calculations/{calculationId}`                   | Makes one change to a normberäkning, or saves it again or as slutlig, answering it recounted          |
| `GET /persons/{partyId}/calculations/previous?before=`       | The person's normberäkning with the latest period before the month                                    |
| `GET /services/{serviceId}/job-stimulus-periods`             | The sökandes and then the medsökandes jobbstimulans periods                                           |
| `GET /services/{serviceId}/reminders`                        | The bevakningar on the insats and on what is under it, soonest first, without personnummer            |
| `GET /services/{serviceId}/reminders/options`                | The active priorities and statuses, and the ones Lifecare proposes                                    |
| `POST /services/{serviceId}/reminders`                       | Creates a manual bevakning for the applicant's partyId, bevakad av the insats's caseworker            |
| `PUT`, `DELETE /services/{serviceId}/reminders/{reminderId}` | Changes or removes a bevakning on the insats                                                          |
| `POST /services/{serviceId}/job-stimulus-periods`            | Adds a jobbstimulans period for the sökande, answering every period after the save                    |

ProfessionalWeb: one resource per operation under `/2281/professional-web/`, listed in
[lifecare-professionalweb.md](lifecare-professionalweb.md#calls). The integrator answers with Lifecare's JSON untouched, or
with a problem whose detail carries Lifecare's sentence.

The FamilyCare model is generated from `src/main/resources/integrations/lifecare-integrator-api.yaml` into
`generated.se.sundsvall.lifecareintegrator`. The family-care payment calls use the generated types too. The ProfessionalWeb calls take and return JSON trees.

## Authentication

OAuth2 client credentials, registration `lifecare-integrator`. See `LifecareIntegratorConfiguration`. The url, client id, client secret and token uri have no defaults. The application does not start without
`INTEGRATION_LIFECARE_INTEGRATOR_URL`, `_CLIENT_ID`, `_CLIENT_SECRET` and `_TOKEN_URI`.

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
- Configuration: `integration.lifecare-integrator` in `application.yml`, plus the `lifecare-integrator` registration
  under `spring.security.oauth2.client`.

## Behaviour worth knowing

- **The integrator takes partyIds.** Arguments pass straight through, and FamilyCare responses carry partyIds. careM
  never passes it a personnummer as an argument. ProfessionalWeb bodies and answers are Lifecare's own objects and
  carry Lifecare's personnummer.
- **Responses are mapped back to FamilyCare's types.** The `Integrator*Mapper` classes turn the integrator's model
  into the generated FamilyCare DTOs. Amounts lose `BigDecimal` precision on the way, and an id that is not a number
  becomes `null` rather than failing the page. See `IntegratorValues`.
- **The create is checked before it is sent.** A calculation without `normId` or its dates answers 400 naming the
  missing fields instead of reaching the integrator.
- **FamilyCare failures become 502** with the action and the upstream status. ProfessionalWeb failures keep 400,
  403, 404, 409 and 422, see [lifecare-professionalweb.md](lifecare-professionalweb.md#behaviour-worth-knowing).
- **Two ways of failing.** The `LifecareFamilyCare` reads and writes turn any failure into a 502 naming the action.
  The other calls pass the integrator's 400, 403, 404, 409 and 422 on, so a caseworker sees Lifecare's reason, and
  make anything else a 502. A JSON call answered without a body returns a missing node, and payment options without a
  body are empty.
- **One error decoder.** `LifecareIntegratorErrorDecoder` keeps the integrator's status for 400, 403, 404, 409 and
  422 and its `detail`. It keeps 503 as well, which the integrator answers when it refused without trying. Anything
  else is a 502. `LifecareIntegratorCircuitBreakerFailures` does not count those
  answers against the `lifecare-integrator` breaker. See
  [lifecare-professionalweb.md](lifecare-professionalweb.md#behaviour-worth-knowing).
- **One breaker for every call.** Failing ProfessionalWeb calls, such as Lifecare's session being down, can open the
  breaker for the FamilyCare reads too: the protected identity check of a new errand and the nightly message archive
  then fail fast with the rest.
- **An unknown person is `null` only for the right 404.** `getPerson` answers `null` when the integrator says
  `No person found for partyId`. Its other 404, when Party cannot resolve the partyId, stays a failure.
- **The read timeout is 90 s.** An attachment upload onto an actualisation took 41.5 s against the live API on
  2026-09-23, and the integrator's own read timeout to FamilyCare was raised to 90 s to match. The two are equal, so a
  FamilyCare call that runs the full 90 s may be cut in careM first. The timeout skips the error decoder, so that
  failure arrives without Lifecare's explanation. Raise careM's timeout above the integrator's if it happens.
- **The ProfessionalWeb calls always name municipality 2281.** The typed payment calls pass the errand's. It is hard-coded in `LifecareIntegratorIntegration`. careM
  holds no Lifecare session and registers no health indicator for Lifecare or the integrator.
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
- **Nothing is logged.** Feign logging is pinned to `NONE`.

