-- Process messages still waiting in process_message_retry move to process_event_outbox, so pw-drakel receives them
-- instead of Operaton. A PaymentDecisionReceived becomes a DECISION and an ErrandWithdrawn a WITHDRAWN; any other
-- message is not moved, since pw-drakel takes no signals. A decision other than APPROVED or REJECTED is dropped, since
-- pw-drakel would refuse it. The retry table then goes.
INSERT INTO `process_event_outbox` (`id`, `municipality_id`, `namespace`, `errand_id`, `event_type`, `event_sub_type`,
  `start_allowed`, `decision`, `created`, `delivered_at`)
SELECT UUID(), `municipality_id`, `namespace`, `errand_id`, 'UPDATE',
  CASE `message_name`
    WHEN 'PaymentDecisionReceived' THEN 'DECISION'
    WHEN 'ErrandWithdrawn' THEN 'WITHDRAWN'
  END,
  b'0',
  CASE WHEN `message_name` = 'PaymentDecisionReceived' THEN JSON_VALUE(`variables`, '$.paymentDecision') END,
  `created`, NULL
FROM `process_message_retry`
WHERE `status` = 'PENDING'
  AND (`message_name` = 'ErrandWithdrawn'
    OR (`message_name` = 'PaymentDecisionReceived'
      AND BINARY JSON_VALUE(`variables`, '$.paymentDecision') IN ('APPROVED', 'REJECTED')));

DROP TABLE `process_message_retry`;
