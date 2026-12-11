# pw-drakel

The process worker for the financial assistance processes. It starts, moves along and ends each errand's BPMN process
in Operaton (tenant DRAKEL), and runs the external tasks those processes call.

## Used by

Every call goes through the process event outbox: `ProcessEventPublisher` writes a row in the caller's transaction,
and `ProcessEventRelay` delivers it. See [architecture.md](../architecture.md).

|                                Event                                |                                      Written by                                      |
|---------------------------------------------------------------------|--------------------------------------------------------------------------------------|
| `CREATE`/`ERRAND`, a process start with its key and start variables | `FinancialAssistanceProcessStarter`, at intake, at release and from the start retry  |
| `UPDATE`/`DECISION`, `APPROVED` or `REJECTED`                       | `FinancialAssistanceFinalizeService`                                                 |
| `UPDATE`/`WITHDRAWN`                                                | `FinancialAssistanceWithdrawalListener`                                              |
| `DELETE`/`ERRAND`                                                   | `ProcessErrandDeletedListener`, when an errand pw-drakel took a start for is deleted |
| `UPDATE`/`PROCESS`, start a failed process again                    | `ErrandProcessService`, on a caseworker's `POST …/processes/retry`                   |

## Calls

|                            Call                            |                               Purpose                                |
|------------------------------------------------------------|----------------------------------------------------------------------|
| `POST /{municipalityId}/{namespace}/process/errand-events` | Hand pw-drakel an errand event: start, move along or end the process |

## Calls from pw-drakel

|                                           Call                                            |                     Purpose                     |
|-------------------------------------------------------------------------------------------|-------------------------------------------------|
| `PUT /{municipalityId}/{namespace}/errands/{errandId}/processes/{processInstanceId}`      | Report the state of a process instance          |
| `PUT /{municipalityId}/{namespace}/errands/financial-assistance/{errandId}/actualisation` | Record the actualisation it created in Lifecare |

pw-drakel sends `X-Sent-By: pw-drakel; type=processEngine` and `processService: pw-drakel`; careM answers `400` to a
report from any other sender. pw-drakel carries the process instance id in the path only. It sends no `errandVersion` or `started` and no activities; `error`
(code `RETRY` or `INCIDENT`) comes with `RETRYING` and `FAILED`. It ignores the answer's body and takes any `2xx` as
accepted. How careM handles the report is in [architecture.md](../architecture.md).

careM answers `403` to an actualisation record from any sender but pw-drakel, see
[architecture.md](../architecture.md#pw-drakel-records-the-actualisation).

## Authentication

OAuth2 client credentials, registration `pw-drakel`, through the API gateway.

## Code and configuration

- Client: `src/main/java/se/sundsvall/caremanagement/process/integration/pwdrakel/`, models generated from
  `src/main/resources/integrations/api-pw-drakel.yaml`, a copy of pw-drakel's OpenAPI document.
- Configuration: `integration.pw-drakel`, the `pw-drakel` registration and the `pw-drakel` circuit breaker in
  `application.yml`.

## Behaviour worth knowing

- pw-drakel answers `202` without a body, both when it acted on an event and when it chose to ignore it. It starts
  nothing when the errand already has a running process, and answers a withdrawal of an errand without one as done.
- The answer carries no process instance id. The errand's `processInstanceId` is filled from the first process report
  pw-drakel sends for the errand, and kept after that.
- The start variables are party ids, the application month and the SSBTEK window: the first day of M−2 through the last
  day of M, where M is the application month, but never past the day the start is written (see
  [financial-aid.md](financial-aid.md)). Personnummer are never sent: the
  engine keeps process variables in its history, out of reach of gallring.
- The outbox row's id is the event's `eventId`, so a row sent twice is recognisable as one event.
- A `400` or `422` refuses the event for good: it is logged as an error and not sent again. A `409` (no step of the
  running process waits for the event), any other answer, a timeout or a failed connection is worth sending again
  (`PwDrakelIntegration`). A row answered `409` for longer than `scheduler.process-event.conflict-max-age` (24 hours)
  is given up, logged as an error and marked delivered, so it stops holding back the errand's later events.
- The circuit breaker counts only timeouts, failed connections and tokens that cannot be fetched. An answer about one
  event, a `5xx` included, does not open it for every errand.

