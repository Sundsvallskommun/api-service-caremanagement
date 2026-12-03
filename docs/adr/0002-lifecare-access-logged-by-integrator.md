# 0002 lifecare-integrator logs each Lifecare access, careM does not

## Status

Accepted.

## Context

Lifecare shows the integration account on every change careM makes, so careM used to write its own row for each
Lifecare read and write in the errand's event log, with source `LIFECARE` and the caseworker from `X-Sent-By`. A read
it could not log was not served. api-service-lifecare-integrator now logs every Lifecare read and write itself, with
the caller and the object (its ADR 0008). Every Lifecare call careM makes goes through the integrator, so the same
access ended up in two logs.

## Decision

careM stops logging Lifecare accesses and leaves that to the integrator.

- careM writes no `LIFECARE` rows. `LifecareAccessRecorder` and the event log's Lifecare entry point are gone.
- careM sends `X-Sent-By` on every integrator call as an explicit parameter: the caller's identity on a request
  thread, and `caremanagement; type=custom` from event listeners and scheduled jobs, which have no caller.
- careM sends the errand id as `X-Reference` on every call made for an errand, so the integrator's rows can be found
  per errand.
- careM does not read the integrator's log and offers no endpoint for it.

SSBTEK reads are not affected. careM still logs them as `FINANCIAL_AID` rows.

## Consequences

- A read the integrator cannot log is refused there with 503, and careM answers 502 as for any integrator failure.
  careM no longer refuses anything because of logging.
- The `LIFECARE` rows already written stay in `errand_event`, with `lifecare_id`, and the API still returns them. No
  new ones are written.
- Following up who saw or changed what in Lifecare for an errand now means asking the integrator's log, by
  `X-Reference`. careM's event log answers only for careM's own requests and SSBTEK reads.
- A call careM makes without an errand, such as the eligibility check, is logged by the integrator with no reference.

