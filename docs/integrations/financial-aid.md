# Financial aid

api-service-financial-aid, the proxy in front of SSBTEK. Returns what the agencies (af, csn, fk, skv, so, tns, miv)
know about a person's payments for a period.

## Used by

`GET /{municipalityId}/{namespace}/errands/financial-assistance/{errandId}/ssbtek`, through
`FinancialAssistanceSsbtekService`. See [architecture.md](../architecture.md).

The process does not read SSBTEK through careM. pw-drakel calls api-service-financial-aid with its own client, for the
window careM sends in the process start (`fromDate`, `toDate` in
`types/financialassistance/service/event/FinancialAssistanceProcessStarter.java`).

## Calls

|                                  Call                                   |                    Purpose                     |
|-------------------------------------------------------------------------|------------------------------------------------|
| `GET /{municipalityId}/financial-aid?personalNumber=&fromDate=&toDate=` | The per-agency basis for one person and period |

## Authentication

OAuth2 client credentials, registration `financial-aid`.

## Code and configuration

- Client: `src/main/java/se/sundsvall/caremanagement/financialaid/integration/`. No generated model. The answer is an
  untyped map per agency.
- Configuration: `integration.financial-aid` and the `financial-aid` registration in `application.yml`. Connect
  timeout 5 s, read timeout 30 s.
- Circuit breaker: `financial-aid`. `application.yml` has no instance for it, so it runs on the defaults, like the
  `lifecare-integrator` breaker.

## Behaviour worth knowing

- **Who is read.** `person` is `APPLICANT` (the default), `CO_APPLICANT` or `CHILD`. careM resolves the person from
  the errand and never takes a person or personnummer from the caller. A child is named by `childPartyId`, and careM
  reads it only when the application lists that child.
- **Refusals before the call.** 400 when `person` is `CHILD` without `childPartyId`, when `childPartyId` comes with
  another person, or when `from` is after `to`. 404 when the errand does not exist in the municipality and namespace,
  when the household has no one in that role, when the child is not on the application, and when Citizen has no
  personnummer for the person.
- **No future periods.** api-service-financial-aid answers 400 to a `toDate` after today, since the agencies have no
  future payments. Both the endpoint's window and the process window therefore end today at the latest, even when the
  month they are built from runs on. The endpoint reads a later `to` up to today instead of refusing it.
- **The window.** A missing bound is filled in whole months from the other one. With neither given, the window runs
  from the first day of M−2 to the last day of M, where M is the current month. The process window counts from the
  application month instead, so the two differ when the errand is read in another month than the one applied for.
  The response echoes both bounds.
- **The read is logged on the errand.** After the financial-aid call, careM writes a row with source `FINANCIAL_AID`,
  target `ssbtek`, the role read, the child's partyId for a child, and the period. The row names the `X-Sent-By`
  caller. careM refuses a read whose row cannot be written. The request log writes no second row for a served
  read. A refused read gets the request log's row only.
- Every failure, an open circuit and a timeout included, becomes a 502 with the upstream status in the detail
  (`FinancialAidIntegration`). The exception message is dropped, since a transport error carries the URL and with it
  the personnummer.
- Feign logging is off for this client, and careM's own code logs neither the personnummer nor the answer.
- `FinancialAssistanceSsbtekService` stores nothing. It returns only the fields in `SsbtekPaymentViewFields`.

