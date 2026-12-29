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

|                                      Call                                       |                      Purpose                      |
|---------------------------------------------------------------------------------|---------------------------------------------------|
| `POST /engine-rest/decision-definition/key/{key}/evaluate`                      | Evaluate a DMN decision deployed without a tenant |
| `POST /engine-rest/decision-definition/key/{key}/tenant-id/{tenantId}/evaluate` | Evaluate a DMN decision deployed under the tenant |

The keys are the `Decision_*` constants of the rule services. careM calls Operaton's own REST API through the gateway
at `integration.operaton.url`, and uses the tenant route when `integration.operaton.tenant-id` is set.

The DMN files are not in this repository. TODO: link to where they are kept and deployed.

## Authentication

OAuth2 client credentials, registration `operaton`. TODO: `application.yml` sets neither a client id, a secret nor a
token URI for this registration, and no `integration.operaton.url`. Find out how each environment supplies them.

## Code and configuration

- Client: `src/main/java/se/sundsvall/caremanagement/operaton/integration/`. The request and response models of the
  evaluate call are hand-written in `operaton/integration/model/`.
- Service: `src/main/java/se/sundsvall/caremanagement/operaton/service/ProcessService.java`.
- Configuration: `integration.operaton`, its `tenant-id` included, and the `operaton` circuit breaker in
  `application.yml`.

## Behaviour worth knowing

- **Values are typed both ways.** `ProcessService` sends each variable with its Operaton type: `String`, `Boolean`,
  `Integer`, `Long`, `Double` (a `BigDecimal` too) or `Null`, and takes only the `value` of each output. Another Java
  type is refused before the call.
- **The municipality chooses nothing.** `evaluateDecision` still takes the errand's municipality, but the call does
  not carry it; a table that should differ per municipality reads it as a variable, as `DefaultAssigneeService` sends
  it.
- A `404`, a rule table that is not deployed, stays a `404` client problem; every other error answer becomes a 502
  (`OperatonConfiguration`). No `4xx` answer counts against the circuit breaker, so one missing table does not open it
  for all the others.

