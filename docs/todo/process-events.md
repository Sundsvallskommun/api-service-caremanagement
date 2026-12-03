# Process events

Paths are under `src/main/java/se/sundsvall/caremanagement/`.

## A withdrawal is lost when its listener fails

`types/financialassistance/service/event/FinancialAssistanceWithdrawalListener.java` writes the withdrawal to the
outbox in an `@ApplicationModuleListener` after the status change has committed. If that listener throws, Spring
Modulith keeps the publication as incomplete, but nothing in careM republishes incomplete publications. The process
then never hears of the withdrawal. A failed start has the start retry behind it. A failed withdrawal has nothing.

Done when incomplete publications are republished, or the withdrawal is written in the transaction of the status
change.

## The start retry relies on the outbox retention being longer than its max age

The start retry reads a start still in the outbox as already asked for. `scheduler.process-cleanup.delivered-retention`
(8 days) must stay above `financial-assistance.process-start-retry.max-age` (7 days), or the retry asks again for a
start the cleanup has removed. Only the comments in `application.yml` keep the two apart, and
`FINANCIAL_ASSISTANCE_PROCESS_START_RETRY_MAX_AGE` can raise the max age past the retention.

Done when the application refuses to start with a retention at or below the max age, or the retry no longer depends
on the retention.
