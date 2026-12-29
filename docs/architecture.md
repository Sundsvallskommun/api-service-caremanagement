# Architecture

CareManagement (careM) holds errands for social care. Each errand belongs to a municipality and a namespace and has
a type. The only type so far is financial assistance (ekonomiskt bistånd), in its three variants new, renewal and
supplementary application. careM keeps the errand, its conversation, notes, attachments and audit trail in its own
database, has each errand's process run by pw-drakel, and reads and writes the case in Lifecare.

TODO: list the services and frontends that call this one. The code names Draken as the caseworker interface and the
citizen portal as the place outbound messages are shown, but neither is named as a caller.

## Modules

careM is a Spring Modulith application. Each top-level package under `src/main/java/se/sundsvall/caremanagement/` is a
module with its own `api`, `service` and `integration` layers, described in its `package-info.java`. `core`, `shared`,
`operaton` and `process` are shared modules that every module may use, see `Application.java`. Type modules live under
`types/`.

|                                    Module                                    |                                                                          Role                                                                          |
|------------------------------------------------------------------------------|--------------------------------------------------------------------------------------------------------------------------------------------------------|
| `core`                                                                       | The errand envelope: create, read, search, patch, delete, the errand type registry and the errand events                                               |
| `types/financialassistance`                                                  | The financial assistance type: its data, eligibility routing, calculation draft, warnings, finalising, and every Lifecare read and write for an errand |
| `stakeholders`                                                               | People on an errand, with roles contributed per type                                                                                                   |
| `conversation`                                                               | Messages between caseworker and applicant, with attachments and read state                                                                             |
| `attachments`                                                                | Files on an errand                                                                                                                                     |
| `notes`                                                                      | Free-text notes on an errand                                                                                                                           |
| `decisions`                                                                  | The errand's decision trail                                                                                                                            |
| `permit`, `referral`                                                         | Permits issued on an errand, and referrals to other authorities                                                                                        |
| `cocaseworkers`                                                              | Co-caseworkers besides the assignee                                                                                                                    |
| `notifications`                                                              | Notifications to caseworkers, raised from events                                                                                                       |
| `statushistory`                                                              | Every status change, recorded from `ErrandStatusChanged`                                                                                               |
| `eventlog`                                                                   | Who did what on which errand, for every errand-scoped request and every SSBTEK read                                                                    |
| `formsnapshot`                                                               | The application form exactly as the citizen saw and answered it, stored once per errand                                                                |
| `errandtypes`                                                                | The catalogue of errand types and their form fields                                                                                                    |
| `metadata`, `namespaceconfig`, `document`, `journal`                         | Lookup values, per-namespace settings, and the catalogues of Lifecare document and journal types                                                       |
| `statistics`                                                                 | Errand counts per status and assignee                                                                                                                  |
| `usersettings`                                                               | Per-user preferences for the caseworker interface                                                                                                      |
| `operaton`, `citizen`, `messaging`, `templating`, `financialaid`, `lifecare` | Integrations, see [integrations/](integrations/)                                                                                                       |
| `process`                                                                    | The link to pw-drakel, which runs the financial assistance processes                                                                                   |
| `shared`                                                                     | Auditing, the errand access guard and other types any module uses                                                                                      |

Tables and migrations: [data-model.md](data-model.md).

## Cross-cutting rules

- **Every business request names its actor.** A request under `/{municipalityId}/**` without a valid `X-Sent-By`
  header is refused with 400, see `eventlog/web/RequireIdentifierInterceptor.java`. `caremanagement.identifier.required`
  turns this off. CORS preflight is exempt.
- **Every errand-scoped request is logged.** `eventlog/web/ErrandEventInterceptor.java` writes one row per request
  under `/{municipalityId}/{namespace}/errands/{errandId}/…` and `…/errands/financial-assistance/{errandId}/…`, reads
  included. A search writes one row per errand on the returned page. Counts, the unread count, mark-as-read and reads
  of the event log itself are not logged, nor are pw-drakel's process reports, nor a served SSBTEK read, which logs
  itself. A failed log write never fails the request.
- **lifecare-integrator logs Lifecare accesses, careM does not.** The integrator logs each read and write with the
  caller (`X-Sent-By`) and the errand (`X-Reference`), see
  [lifecare-integrator.md](integrations/lifecare-integrator.md#headers). careM's event log writes no `LIFECARE` rows
  any more, and the ones written before stay. See [adr/0002](adr/0002-lifecare-access-logged-by-integrator.md).
- **SSBTEK reads are logged on the errand.** `…/fa/{errandId}/ssbtek` writes a `FINANCIAL_AID` row with the person
  and the period before it answers, and a read that cannot be logged is not served. See
  [financial-aid.md](integrations/financial-aid.md).
- **A sub-resource checks its errand first.** Modules call `shared/ErrandAccessGuard.java`, which answers 404 when the
  errand does not exist in the caller's municipality and namespace. Each module's own repository query then scopes
  the child row by errand.
- **Modules talk through events.** `core` publishes `ErrandCreated`, `ErrandStatusChanged`, `ErrandAssigned` and
  `ErrandDeleted` (`core/service/event/`). Other modules react with `@ApplicationModuleListener`, which runs after the
  commit in its own transaction, and Spring Modulith stores each event until a listener has handled it.
- **Deleting an errand removes its rows in two ways.** Modules whose tables have an `ON DELETE CASCADE` foreign key
  to `errand` go with it. `attachments`, `decisions`, `permit`, `referral` and `stakeholders` delete their rows from an
  `ErrandDeleted` listener. The event log has no foreign key and keeps its rows.
- **A type sets its own statuses.** A type's `ErrandTypeContribution` lists its statuses and the status changes it
  allows, see `core/service/registry/`. `ErrandService.updateErrand` refuses any other change with `409`. This covers
  every PATCH, from a caseworker or from pw-drakel, and careM's own status changes. Keeping the status is no change,
  and a type without transitions accepts any status. Financial assistance registers its lifecycle in
  `types/financialassistance/configuration/FinancialAssistanceModuleConfig.java`.
- **lifecare-integrator traffic is never logged.** Feign logging of its client is pinned to `NONE`, and its
  `/professional-web/` paths are also excluded from logbook in `application.yml`, since the bodies carry personnummer
  and free text.

## Flows

### A financial assistance errand is created

1. A client posts to `POST /{municipalityId}/{namespace}/errands/{typeSlug}` with one of the three financial
   assistance slugs. `FinancialAssistanceErrandService` stores the errand, its data, stakeholders, attachments and
   form snapshot, and `core` publishes `ErrandCreated`.
2. `FinancialAssistanceErrandCreatedListener` picks it up after the commit. An errand without an assignee gets the
   default caseworker.
3. The errand is frozen as `NEEDS_MANUAL_REVIEW` when the applicant, co-applicant or a child has protected identity,
   or the flag could not be read (`ProtectedIdentityGate`, reading [Citizen](integrations/citizen.md) and
   [Lifecare FamilyCare](integrations/lifecare-integrator.md)). The recently-closed guard can freeze it too, and is
   switched off by default.
4. Otherwise a process start is written to the process event outbox, one process per application type, see the
   next flow. `FinancialAssistanceProcessStartRetryScheduler` writes it later if the intake failed before it did.
5. A caseworker releases a frozen errand, which starts its process then (`FinancialAssistanceReleaseListener`).

Every start goes through `FinancialAssistanceProcessStarter`, which writes none for an errand that already has a start
in the outbox. A start says `startAllowed: false` once a process of the errand has completed.

The start retry takes errands still in `RECEIVED` with no process instance, created between
`financial-assistance.process-start-retry.min-age` and `max-age` ago, and writes their start unless the outbox already
holds one. `NEEDS_MANUAL_REVIEW` and every other status are left alone. An errand still unstarted after `max-age` is
logged once as an error and needs its process started by hand. See
`types/financialassistance/service/event/FinancialAssistanceProcessStartRetryWorker.java`.

### Process events reach pw-drakel

The financial assistance type publishes three events: a process start at intake or release, the caseworker's
decision from finalize, and a withdrawal when the errand is withdrawn. When any errand is deleted,
`process/service/event/ProcessErrandDeletedListener.java` drops its undelivered rows and, if pw-drakel took a process
start for it, writes a `DELETE`/`ERRAND` event.
A caseworker can start a failed process again with `POST …/errands/{errandId}/processes/retry`, handled by
`process/service/ErrandProcessService.java`. A process that stands on an incident is reported `FAILED`. The sender must
be an ad account (`403` otherwise), an unknown errand is `404`, and an errand whose newest process is not reported
`FAILED`, or that has none, is `409`. The request is written as an `UPDATE`/`PROCESS` event in the same transaction,
and pw-drakel gives each step that has run out of retries one more attempt.

1. A row goes to `process_event_outbox` through `process/service/ProcessEventPublisher.java`. Only finalize writes
   it in the transaction of the change itself, so a decision that cannot be written to the outbox is not saved either.
   The start and the withdrawal are written by module listeners after the change has committed, in a transaction of
   their own. A start the listener failed to write is written later by the start retry. A failed withdrawal is lost, see
   [todo/process-events.md](todo/process-events.md).
2. After the commit that wrote a row, `ProcessEventDirectRun` delivers the errand's waiting rows to
   [pw-drakel](integrations/pw-drakel.md) on a small thread pool (`process-event.direct-run`). A run that finds every
   thread busy and the queue full is dropped. `process-event-relay` delivers whatever is left, every minute.
3. An errand's rows go in the order they were written. Any `2xx`, and a `400` or `422` refusal (logged as an error),
   mark a row delivered. Anything else leaves it, and the errand's later rows, for the next run, except a `409` on a
   row older than `scheduler.process-event.conflict-max-age`: that row is logged as an error, marked delivered, and the
   errand's later rows go on. An open circuit breaker ends the run. See `process/service/scheduler/ProcessEventRelay.java`.
4. A row still waiting after `scheduler.process-event.max-age` is dropped and logged as an error. The relay's health
   indicator goes `RESTRICTED` while the oldest waiting row is older than `scheduler.process-event.unhealthy-after`.
5. `process-event-cleanup` removes delivered rows nightly, once they are older than
   `scheduler.process-cleanup.delivered-retention`.

### pw-drakel reports on the process

pw-drakel reports the state of each process instance back with `PUT …/errands/{errandId}/processes/{processInstanceId}`,
handled by `process/service/ErrandProcessService.java`.

1. The sender (`X-Sent-By`) must be `pw-drakel` and not an ad account, and `processService` must be `pw-drakel`,
   otherwise `400`. A
   process instance id in the body that differs from the path is `400` as well; normally the body carries none.
2. The errand row is locked for the rest of the transaction, so reports on one errand run one at a time. An unknown
   errand is `404`.
3. The first report on an instance creates its `errand_process` row (`201` with a `Location`); later reports update it
   (`200`). An instance of another errand, a different process key, a second live instance or a new instance after a
   completed one is `409`. A completed instance stays completed whatever is reported, and so does a failed one once
   another instance of the errand has completed. A report that loses the race for its instance id to a report on another
   errand is tried once more; any other integrity violation fails it.
4. The activities in the report are appended to `errand_process_activity`. An activity already logged for the same
   instance, external task and activity id is left out, so a replayed report adds nothing. A second external task
   reporting `RUNNING` while another still works is logged once per instance as a `CONCURRENCY` warning.
5. The first report sets the errand's `processInstanceId` if it is still empty; one already set is kept.
6. `errandVersion` is accepted but not checked, since errands have no version.

`process-event-cleanup` also removes process activities older than `scheduler.process-cleanup.activity-retention`.

### pw-drakel records the actualisation

Once pw-drakel has created the errand's actualisation in Lifecare, it records it with
`PUT …/financial-assistance/{errandId}/actualisation`, handled by
`types/financialassistance/service/FinancialAssistanceActualisationService.java`.

1. The sender (`X-Sent-By`) must be `pw-drakel` and not an ad account, otherwise `403`. An errand without a financial
   assistance row is `404`.
2. An errand whose newest `Decision(ACTUALISATION)` already holds the id answers `204` and writes nothing, so a retry
   cannot undo a reassignment. Another id on the errand, or the id on another errand, is `409`.
3. One transaction writes the `Decision(ACTUALISATION)`, then replaces `lifecareServiceId` when a service id is given,
   then assigns the errand when a caseworker is given.

### A closed errand's conversation is archived

`MessageArchiveScheduler` runs nightly. For each closed financial assistance errand that has waited long enough, it
renders the conversation and its attachments into one PDF, stores it on the errand as a `MESSAGE_HISTORY` attachment,
and then uploads it to the errand's Lifecare actualisation with the applicant's partyId. The attachment marks the
errand as done and is written first, because the upload is not idempotent: a failed upload is not tried again, so it
never leaves a duplicate in Lifecare, and a failed attachment write uploads nothing and is tried again the next night.
An errand without an applicant is skipped. See `types/financialassistance/archive/MessageArchiveService.java`.

### Scheduled jobs

|           Job           |                                            Class                                             |                             Does                             |
|-------------------------|----------------------------------------------------------------------------------------------|--------------------------------------------------------------|
| `process-event-relay`   | `process/service/scheduler/ProcessEventScheduler.java`                                       | Delivers the process event outbox to pw-drakel               |
| `process-event-cleanup` | `process/service/scheduler/ProcessEventScheduler.java`                                       | Removes delivered process events and old process activities  |
| `process-start-retry`   | `types/financialassistance/service/event/FinancialAssistanceProcessStartRetryScheduler.java` | Writes the process start of errands the intake did not start |
| `notification-cleanup`  | `notifications/service/scheduler/NotificationCleanupScheduler.java`                          | Removes expired notifications                                |
| `message-archive`       | `types/financialassistance/archive/MessageArchiveScheduler.java`                             | Archives closed errands' conversations to Lifecare           |

All are `@Dept44Scheduled` with ShedLock, so one instance runs each job at a time.

## Endpoints and their sources

All paths are under `/{municipalityId}/{namespace}`, except user settings, which is under `/{municipalityId}`. The
financial assistance paths are under `/errands/financial-assistance`, shortened to `…/fa` below. "Database" means the
module's own tables.

|                                           Endpoint                                           |                                         Resource                                          |                                                 Source                                                 |
|----------------------------------------------------------------------------------------------|-------------------------------------------------------------------------------------------|--------------------------------------------------------------------------------------------------------|
| `/errands`, `/errands/{errandId}`, `/errands/count`                                          | `core/api/ErrandResource.java`                                                            | Database                                                                                               |
| `/errands/{errandId}/attachments/**`                                                         | `attachments/api/AttachmentResource.java`                                                 | Database                                                                                               |
| `/errands/{errandId}/co-caseworkers/**`                                                      | `cocaseworkers/api/CoCaseworkerResource.java`                                             | Database                                                                                               |
| `/errands/{errandId}/messages/**`                                                            | `conversation/api/MessageResource.java`                                                   | Database                                                                                               |
| `/errands/{errandId}/decisions/**`                                                           | `decisions/api/DecisionResource.java`                                                     | Database                                                                                               |
| `/errands/{errandId}/notes/**`                                                               | `notes/api/NoteResource.java`                                                             | Database                                                                                               |
| `/errands/{errandId}/notifications/**`, `/notifications`                                     | `notifications/api/NotificationResource.java`                                             | Database                                                                                               |
| `/errands/{errandId}/permits/**`                                                             | `permit/api/PermitResource.java`                                                          | Database                                                                                               |
| `/errands/{errandId}/referrals/**`                                                           | `referral/api/ReferralResource.java`                                                      | Database                                                                                               |
| `/errands/{errandId}/stakeholders/**`                                                        | `stakeholders/api/StakeholderResource.java`                                               | Database                                                                                               |
| `/errands/{errandId}/status-history`                                                         | `statushistory/api/StatusHistoryResource.java`                                            | Database                                                                                               |
| `/errands/{errandId}/events/**`, `/events`                                                   | `eventlog/api/ErrandEventResource.java`, `ActorEventResource.java`                        | Database                                                                                               |
| `PUT /errands/{errandId}/processes/{processInstanceId}`, `GET /errands/{errandId}/processes` | `process/api/ErrandProcessResource.java`                                                  | Database                                                                                               |
| `GET /errands/{errandId}/process-activities`                                                 | `process/api/ErrandProcessResource.java`                                                  | Database                                                                                               |
| `POST /errands/{errandId}/processes/retry`                                                   | `process/api/ErrandProcessResource.java`                                                  | Database, then the process event outbox                                                                |
| `/errands/documents/metadata`, `/errands/journal-entries/metadata`                           | `document/api/`, `journal/api/`                                                           | Database lookups, with a built-in fallback                                                             |
| `/errand-types/**`                                                                           | `errandtypes/api/ErrandTypeResource.java`                                                 | The type registries in memory                                                                          |
| `/metadata/**`                                                                               | `metadata/api/MetadataResource.java`                                                      | Database                                                                                               |
| `/namespace-config`                                                                          | `namespaceconfig/api/NamespaceConfigResource.java`                                        | Database                                                                                               |
| `/statistics`                                                                                | `statistics/api/StatisticsResource.java`                                                  | Database                                                                                               |
| `/user-settings/{adAccount}`                                                                 | `usersettings/api/UserSettingsResource.java`                                              | Database                                                                                               |
| `POST /errands/{typeSlug}`, `…/fa/{errandId}`, `…/form-snapshot`, `…/data`                   | `FinancialAssistanceErrandResource.java`                                                  | Database. Creating starts the flow above                                                               |
| `…/fa/eligibility`, `…/fa/prefill`                                                           | `FinancialAssistanceIntakeResource.java`                                                  | [Citizen](integrations/citizen.md) and [FamilyCare](integrations/lifecare-integrator.md)               |
| `…/fa/actualisations/**`                                                                     | `FinancialAssistanceIntakeResource.java`                                                  | [FamilyCare](integrations/lifecare-integrator.md) actualisations: list, upload an attachment           |
| `PUT …/fa/{errandId}/actualisation`                                                          | `FinancialAssistanceIntakeResource.java`                                                  | Database. pw-drakel records the actualisation it created                                               |
| `…/fa/metadata`                                                                              | `FinancialAssistanceIntakeResource.java`                                                  | Constants in `FinancialAssistanceTypes.java`                                                           |
| `…/fa/calculation/prepare`, `…/fa/{errandId}/calculation/draft/**`                           | `FinancialAssistanceCalculationResource.java`, `FinancialAssistanceDraftRowResource.java` | Database draft, seeded from FamilyCare and Citizen                                                     |
| `…/fa/{errandId}/calculation/ssbtek-changes/**`                                              | `FinancialAssistanceCalculationSyncResource.java`                                         | Database, against FamilyCare history                                                                   |
| `…/fa/{errandId}/decision-proposal`                                                          | `FinancialAssistanceProposalResource.java`                                                | FamilyCare decisions and calculations, and the database                                                |
| `…/fa/payment-status`                                                                        | `FinancialAssistancePaymentResource.java`                                                 | FamilyCare payments                                                                                    |
| `…/fa/{errandId}/ssbtek`                                                                     | `FinancialAssistanceSsbtekResource.java`                                                  | [Financial aid](integrations/financial-aid.md) (SSBTEK) and Citizen                                    |
| `…/fa/{errandId}/household-identifiers`                                                      | `HouseholdIdentifiersResource.java`                                                       | Citizen                                                                                                |
| `…/fa/{errandId}/warnings/**`                                                                | `FinancialAssistanceWarningResource.java`                                                 | Database                                                                                               |
| `…/fa/{errandId}/finalize`                                                                   | `FinancialAssistanceFinalizeResource.java`                                                | [lifecare-integrator](integrations/lifecare-integrator.md) decision, then pw-drakel through the outbox |
| `…/fa/{errandId}/lifecare/calculation/**`, `…/lifecare/normberakning/**`                     | `FinancialAssistanceLifecareCalculationResource.java`                                     | lifecare-integrator family-care normberäkningar; the PDF through its pass-through                      |
| `…/fa/{errandId}/lifecare/decision/**`, `…/fa/lifecare/decision-types/**`                    | `FinancialAssistanceLifecareDecisionResource.java`                                        | lifecare-integrator family-care decisions; the PDF through its pass-through                            |
| `…/fa/{errandId}/lifecare/job-stimulus-periods/**`                                           | `FinancialAssistanceLifecareJobStimulusResource.java`                                     | lifecare-integrator family-care job stimulus                                                           |
| `…/fa/{errandId}/lifecare/payment-options`, `…/payment-status`, `…/payments`                 | `FinancialAssistanceLifecarePaymentResource.java`                                         | lifecare-integrator family-care payments                                                               |
| `…/fa/{errandId}/lifecare/documents/**`, `…/journal-note-bodies`, `…/document-bodies`        | `FinancialAssistanceLifecareRecordResource.java`                                          | lifecare-integrator family-care journal notes and documents; the PDF through its pass-through          |
| `…/fa/{errandId}/lifecare/reminders/**`                                                      | `FinancialAssistanceLifecareReminderResource.java`                                        | lifecare-integrator family-care reminders                                                              |
| `…/fa/{errandId}/lifecare/section-status`                                                    | `FinancialAssistanceLifecareSectionStatusResource.java`                                   | lifecare-integrator family-care normberäkningar and payments                                           |

The financial assistance resources are in `types/financialassistance/api/`. Every `…/fa/{errandId}/lifecare/…`
endpoint takes its Lifecare keys from the errand through `LifecareErrandService`, never from the caller. Citizen is
asked for personnummer in one place: `NormberakningDraftReader` resolves those of the draft's persons, and of the
members of a beräkning saved in Lifecare, for the Normberäkning tab of `…/lifecare/normberakning/**`.
