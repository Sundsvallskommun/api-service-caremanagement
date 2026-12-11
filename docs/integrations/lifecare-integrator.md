# Lifecare Integrator

api-service-lifecare-integrator. It runs inside the municipal network and is careM's only way to Lifecare. careM
uses it two ways:

|             Use             |              Client               |
|-----------------------------|-----------------------------------|
| FamilyCare reads and writes | `LifecareIntegratorClient`        |
| ProfessionalWeb resources   | `ProfessionalWebIntegratorClient` |

Both share `integration.lifecare-integrator.url` and the `lifecare-integrator` OAuth2 registration, but each client has
its own circuit breaker (`lifecare-integrator` and `lifecare-integrator-professionalweb`).

## Used by

- FamilyCare: everything that uses [Lifecare FamilyCare](lifecare-familycare.md). `LifecareIntegratorIntegration`
  implements its `LifecareFamilyCare` contract.
- ProfessionalWeb: every ProfessionalWeb call, through `ProfessionalWebClient`, see
  [Lifecare ProfessionalWeb](lifecare-professionalweb.md).

See [architecture.md](../architecture.md) for the endpoints behind them.

## Calls

FamilyCare, all under `/{municipalityId}`:

|                                             Call                                             |        Stands in for FamilyCare's         |
|----------------------------------------------------------------------------------------------|-------------------------------------------|
| `GET /person`                                                                                | `Persons`                                 |
| `GET /actualisations`, `/calculations`, `/decisions`, `/payments`, `/services`, `/documents` | The period reads                          |
| `GET /documents/{documentId}/content`                                                        | `DocumentContent`                         |
| `GET /users`                                                                                 | `Users/GetUsers`                          |
| `GET /actualisations/proposal`, `GET /calculations/proposal`                                 | The two proposals                         |
| `POST /actualisations`, `POST /calculations`                                                 | The two creates, answering the created id |
| `POST /actualisations/{actualisationId}/attachments`                                         | The attachment upload                     |

ProfessionalWeb: one resource per operation under `/2281/professional-web/`, listed in
[lifecare-professionalweb.md](lifecare-professionalweb.md#calls). The integrator answers with Lifecare's JSON untouched, or
with a problem whose detail carries Lifecare's sentence.

The FamilyCare model is generated from `src/main/resources/integrations/lifecare-integrator-api.yaml` into
`generated.se.sundsvall.lifecareintegrator`. The ProfessionalWeb client takes and returns JSON trees and
uses no generated types.

## Authentication

OAuth2 client credentials, registration `lifecare-integrator`. See `LifecareIntegratorConfiguration` for the FamilyCare
client and `ProfessionalWebIntegratorConfiguration` for the ProfessionalWeb client, which differ only in their error
decoder. The url, client id, client secret and token uri have no defaults. The application does not start without
`INTEGRATION_LIFECARE_INTEGRATOR_URL`, `_CLIENT_ID`, `_CLIENT_SECRET` and `_TOKEN_URI`.

## Headers

The integrator logs who read or changed which Lifecare object, and refuses a call without `X-Sent-By` with 400. A read
it cannot log is refused with 503, which careM passes on as 502 like any other integrator failure. This log is the only
one of careM's Lifecare accesses, and careM does not read it, see
[adr/0002](../adr/0002-lifecare-access-logged-by-integrator.md).

- `X-Sent-By`: a parameter on each method of both clients, filled in by `IntegratorSender` when
  `LifecareIntegratorIntegration` and `ProfessionalWebClient` call them. On a request thread dept44's own Feign
  interceptor already sends the caller's identity, so careM passes `null` and the header goes out once. Event
  listeners and scheduled jobs have no caller, so careM passes `caremanagement; type=custom`. Without it the protected
  identity check of a new errand and the nightly message archive would fail.
- `X-Reference`: the errand id, which the integrator stores on each log row so the rows can be found per errand.
  careM sends it on every call made for an errand, as a parameter on each method of both clients. Calls with no
  errand send no header. On FamilyCare those are the eligibility check, the renewal prefill, the actualisation
  listing, an actualisation created or archived without an errand id, and the payment status check without one. On
  ProfessionalWeb it is only the decision reasons catalogue, which belongs to a decision type and not to an errand.

## Code and configuration

- FamilyCare: `src/main/java/se/sundsvall/caremanagement/lifecare/integration/integrator/`.
- ProfessionalWeb: `src/main/java/se/sundsvall/caremanagement/lifecare/professionalweb/integrator/`.
- Configuration: `integration.lifecare-integrator` in `application.yml`, plus the `lifecare-integrator` registration
  under `spring.security.oauth2.client`.

## Behaviour worth knowing

- **The integrator takes partyIds.** Arguments pass straight through, and FamilyCare responses carry partyIds. careM
  never passes it a personnummer as an argument. ProfessionalWeb bodies and answers are Lifecare's own objects and
  carry Lifecare's personnummer, and the body of a new reminder carries the applicant's, because Lifecare reads it
  from there.
- **Responses are mapped back to FamilyCare's types.** The `Integrator*Mapper` classes turn the integrator's model
  into the generated FamilyCare DTOs. Amounts lose `BigDecimal` precision on the way, and an id that is not a number
  becomes `null` rather than failing the page. See `IntegratorValues`.
- **Creates are checked before they are sent.** A calculation without `normId` or its dates, or an actualisation
  without `date` or `typeId`, answers 400 naming the missing fields instead of reaching the integrator.
- **FamilyCare failures become 502** with the action and the upstream status. ProfessionalWeb failures keep 400,
  403, 404 and 422, see [lifecare-professionalweb.md](lifecare-professionalweb.md#behaviour-worth-knowing).
- **The integrator's explanation is kept.** `BufferingProblemErrorDecoder` buffers the error body before dept44's
  decoder reads it, which it does twice. Without it the detail came back as `Unknown error`.
- **An unknown person is `null` only for the right 404.** `getPerson` answers `null` when the integrator says
  `No person found for partyId`. Its other 404, when Party cannot resolve the partyId, stays a failure.
- **The read timeout is 90 s.** An attachment upload onto an actualisation took 41.5 s against the live API on
  2026-09-23, and the integrator's own read timeout to FamilyCare was raised to 90 s to match. The two are equal, so a
  FamilyCare call that runs the full 90 s may be cut in careM first. The timeout skips the error decoder, so that
  failure arrives without Lifecare's explanation. Raise careM's timeout above the integrator's if it happens.
- **The ProfessionalWeb calls always name municipality 2281.** It is hard-coded in `ProfessionalWebClient`. careM
  holds no Lifecare session and registers no health indicator for Lifecare or the integrator.
- **Nothing is logged.** Feign logging is pinned to `NONE` for both clients.

