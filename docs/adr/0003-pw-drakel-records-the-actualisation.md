# 0003 pw-drakel creates the actualisation and records it on the errand in one call

## Status

Accepted.

## Context

pw-drakel takes over the actualisation step from careM and calls Lifecare itself. FamilyCare cannot delete an
actualisation and has no lookup by errand. careM's own step guards a retry with a marker and adopts an earlier
attempt's actualisation, which pw-drakel would need four new careM calls to repeat. careM's archive route also
records a `Decision(ACTUALISATION)`, and when Draken uses it for a supplementary application it records an
actualisation that another errand created.

## Decision

pw-drakel runs the step in two parts: it creates the actualisation in Lifecare and keeps the id as a process variable,
then records it with `PUT …/financial-assistance/{errandId}/actualisation`.

- The record stays a `Decision(ACTUALISATION)`. The message history archive reads the actualisation from it, and
  creating it writes the event log row and the caseworkers' notification as before.
- One transaction writes the decision, then the service id, then the assignment. A repeat with the id already
  recorded writes nothing.
- Another id on the errand, or the id on another errand, is `409`. The check is in the application, with no unique
  constraint, so the archive route can still record an actualisation another errand holds.
- Only pw-drakel may call it, since it writes the Lifecare keys later reads take from the errand.

## Consequences

- A create that timed out in Lifecare but succeeded leaves a second actualisation on the retry. careM never saw the
  first id, so the `409` cannot catch it. pw-drakel accepts that until it is seen to happen.
- Two errands recording the same id at the same moment are not stopped by the database. Only one worker ever gets an
  id from Lifecare, so the race is left open.
- careM's own create step, its `actualisation_requested_at` marker and the adoption go once pw-drakel has taken over.

