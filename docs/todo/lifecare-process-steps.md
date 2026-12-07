# Lifecare process steps

Paths are under `src/main/java/se/sundsvall/caremanagement/`.

## Move the process's Lifecare steps to pw-drakel

pw-drakel's financial assistance process reaches Lifecare through careM. `…/fa/actualisation` creates the
actualisation, `…/fa/payment-status` reads the payments, and `…/fa/calculation/prepare` reads Lifecare for the daily
preparation and creates the normberäkning proposal.

These steps move to pw-drakel. pw-drakel calls api-service-lifecare-integrator itself and writes the results back to
the errand in careM. careM does not fetch Lifecare data only to pass it on to the process.

careM keeps Lifecare for what the caseworker interface drives: the `…/lifecare/**` endpoints, finalize,
decision-proposal, ssbtek-changes, the actualisations list and archive, and GET errand.

The order:

1. pw-drakel starts. It gets its own ADR and an integrator client, and takes over payment status first, then the
   actualisation, then the preparation. Rules that mix in application data stay in careM.
2. careM adds what pw-drakel needs. The actualisation write-back is built, see
   [architecture.md](../architecture.md#pw-drakel-records-the-actualisation). Two drafts remain, not final contracts:
   - `GET …/{errandId}/lifecare-keys` returns the errand's Lifecare keys. It logs nothing, since the integrator logs
     pw-drakel's own Lifecare calls.
   - Idempotent `PUT …/payments` for the payment status step.
3. Once pw-drakel has taken over, careM removes `POST …/fa/actualisation`, `POST …/fa/payment-status` and the
   Lifecare part of `…/fa/calculation/prepare`. With the actualisation goes the `actualisation_requested_at` marker on
   `errand_financial_assistance` (a new migration drops the column) and the adoption of an earlier attempt's
   actualisation in `lifecare/service/ActualisationService.java`.

### The actualisation, as agreed with pw-drakel

pw-drakel runs it in two steps:

1. Create. Done at once when the errand already has a `Decision(ACTUALISATION)`. Otherwise pw-drakel creates the
   actualisation in Lifecare and keeps its id as a process variable. A failed create is retried like any other step.
2. Record. pw-drakel calls `PUT …/financial-assistance/{errandId}/actualisation` with the id, then archives the
   application to the actualisation. It reads the documents through the existing `GET …/attachments` and `…/file`,
   and reports the archive outcome as a process activity. See
   [adr/0003-pw-drakel-records-the-actualisation.md](../adr/0003-pw-drakel-records-the-actualisation.md).

Not needed: `actualisation/requested`, `GET …/actualisations/{id}/errand`, `PUT …/lifecare/service`, a 409 on
`POST …/decisions`, `POST …/lifecare-access` and `GET …/application-attachments`.

What the move has to keep:

- careM stores what the steps create on the errand: the insats (`lifecareServiceId`), the normberäkning
  (`lifecareCalculationId`), the payments (`lifecarePaymentIds`) and the actualisation as a `Decision(ACTUALISATION)`.
  `types/financialassistance/archive/MessageArchiveService.java` finds the actualisation through that decision.
- careM takes the Lifecare keys from the errand, never from the caller, through
  `types/financialassistance/service/lifecare/LifecareErrandService.java`. A caller that could name an insats or a
  person could reach any client in Lifecare. The write-back calls are the exception and accept only pw-drakel.
- Every call today uses careM's account at the integrator, see
  [lifecare-familycare.md](../integrations/lifecare-familycare.md).
- lifecare-integrator logs each Lifecare access. It logs pw-drakel's own calls under pw-drakel's `X-Sent-By`, and
  pw-drakel should send the errand id as `X-Reference` so the rows can be found per errand, see
  [lifecare-integrator.md](../integrations/lifecare-integrator.md#headers).

Still open:

- Which api-service-lifecare-integrator branch pw-drakel builds against.
- Whether careM or pw-drakel owns the holiday calendar for the deadline. careM has
  `types/financialassistance/service/NonRedDayCalendar.java`.
- The threshold comparison in `types/financialassistance/service/IncomeChangeFeeder.java`. It compares with the
  previous normberäkning, so it depends on where the preparation's Lifecare reads end up.

Done when pw-drakel performs the three steps and careM's process-only paths are removed.
