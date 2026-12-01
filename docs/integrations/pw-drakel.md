# pw-drakel

The process worker for the financial assistance processes. It starts, moves along and ends each errand's BPMN process
in Operaton (tenant DRAKEL), and runs the external tasks those processes call.

## Used by

Nothing yet. `PwDrakelIntegration` has no callers in `src/main`. See [architecture.md](../architecture.md).

## Calls

|                            Call                            |                               Purpose                                |
|------------------------------------------------------------|----------------------------------------------------------------------|
| `POST /{municipalityId}/{namespace}/process/errand-events` | Hand pw-drakel an errand event: start, move along or end the process |

## Authentication

OAuth2 client credentials, registration `pw-drakel`, through the API gateway.

## Code and configuration

- Client: `src/main/java/se/sundsvall/caremanagement/process/integration/pwdrakel/`, models generated from
  `src/main/resources/integrations/api-pw-drakel.yaml`, a copy of pw-drakel's OpenAPI document.
- Configuration: `integration.pw-drakel`, the `pw-drakel` registration and the `pw-drakel` circuit breaker in
  `application.yml`.

## Behaviour worth knowing

- pw-drakel answers `202` without a body, both when it acted on an event and when it chose to ignore it.
- A `400` or `422` refuses the event for good: it is logged as an error and not sent again. A `409` (no step of the
  running process waits for the event), any other answer, a timeout or a failed connection is worth sending again
  (`PwDrakelIntegration`).
- The circuit breaker counts only timeouts, failed connections and tokens that cannot be fetched. An answer about one
  event, a `5xx` included, does not open it for every errand.

