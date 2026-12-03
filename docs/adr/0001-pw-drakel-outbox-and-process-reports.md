# 0001 pw-drakel runs the processes, careM talks to it through an outbox

## Status

Accepted.

## Context

careM used to start, correlate and end the financial assistance processes by calling Operaton itself. It kept its
own retry queue (`process_message_retry`), and a start retry asked the engine which instances ran. pw-drakel now owns
those processes in Operaton tenant DRAKEL and takes errand events on one endpoint, which answers `202` without a body.
api-service-support-management already talks to pw-alkt this way, and the two services should work alike.

## Decision

careM copies support-management's pattern.

- Every event goes to `process_event_outbox`. A decision is written in the transaction of the finalize that makes
  it. A start, a withdrawal or a deletion is written by a module listener right after its change has committed. A relay
  delivers each row right after the commit that wrote it and every minute after that. Any `2xx`, `400` or `422` marks
  a row delivered. A `409` keeps it for 24 hours, after which careM gives it up so it no longer holds back the errand's
  later events. Anything else keeps it for 30 days. support-management treats only `422` as final; careM adds `400`
  because pw-drakel answers it for an event that can never be right.
- pw-drakel reports each process back through `PUT …/errands/{errandId}/processes/{processInstanceId}`. That report is
  the only way careM learns the instance id, so the errand's `processInstanceId` comes from the first report.
- careM takes a report only from `X-Sent-By: pw-drakel` with `processService: pw-drakel`.
- `process-messages` is gone, and careM has no endpoint to signal a process: no process model waits for a signal from a
  caseworker today. A signal endpoint can come back when one does.
- Deleting an errand drops its undelivered rows. When pw-drakel took a process start for the errand, careM writes a
  `DELETE` event so the process does not outlive the errand.
- careM still evaluates its DMN tables in Operaton directly.

Left out on purpose: support-management's namespace process consumer, labels that pick the process key, the loop
guard and manual start. careM has three fixed processes chosen by the errand type. `errandVersion` in a report is
accepted but not checked, since errands have no optimistic lock.

## Consequences

- A start, decision or withdrawal can no longer be lost when pw-drakel is down, and finalize no longer reports
  whether the process heard of it. A withdrawal is still lost if its listener fails, since nothing runs a failed
  module listener again. `processMessageCorrelated` left the finalize response.
- The start retry stays as a safety net for an intake that failed before it wrote its start. It reads the outbox, so
  delivered rows are kept 8 days, longer than the retry's 7.
- pw-drakel drops a report it cannot deliver and never sends it again, so careM can show a stale process status
  until the next report.
- A caseworker can ask pw-drakel to retry a stuck step. careM allows it while the errand has a process that has not
  completed, as far as the reports say. A stale report can therefore let a retry through that pw-drakel ignores, or
  refuse one with `409` that would have worked.

