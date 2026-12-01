# Operaton

The Operaton engine (api-operaton). careM only evaluates the DMN tables that hold the financial assistance rules.
Processes run in pw-drakel, see [pw-drakel.md](pw-drakel.md).

## Used by

All calls go through `ProcessService.evaluateDecision`, which any module may use (`operaton` is a Modulith shared
module). See [architecture.md](../architecture.md).

|         Flow         |                                                                    Caller                                                                     |
|----------------------|-----------------------------------------------------------------------------------------------------------------------------------------------|
| Evaluate rule tables | `ApplicationRulesService`, `ExpenseRulesService`, `PeriodRulesService`, `IncomeChangeFeeder`, `RenewalDeltaService`, `DefaultAssigneeService` |

## Calls

|                            Call                             |                             Purpose                             |
|-------------------------------------------------------------|-----------------------------------------------------------------|
| `POST /{municipalityId}/decision-definitions/evaluate?key=` | Evaluate a DMN decision, keys `Decision_*` in the rule services |

The DMN files are not in this repository. TODO: link to where they are kept and deployed.

## Authentication

OAuth2 client credentials, registration `operaton`. TODO: `application.yml` sets neither a client id, a secret nor a
token URI for this registration, and no `integration.operaton.url`. Find out how each environment supplies them.

## Code and configuration

- Client: `src/main/java/se/sundsvall/caremanagement/operaton/integration/`. The request and response models of the
  evaluate call are hand-written in `operaton/integration/model/`. `src/main/resources/integrations/api-operaton.yaml`
  still generates models, but none of them is used.
- Service: `src/main/java/se/sundsvall/caremanagement/operaton/service/ProcessService.java`.
- Configuration: `integration.operaton` and the `operaton` circuit breaker in `application.yml`.

## Behaviour worth knowing

- Every error answer becomes a 502 (`OperatonConfiguration`), and every failure counts against the circuit breaker.

