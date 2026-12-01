-- Errand events on their way to pw-drakel. A row is written in the transaction that changes what it reports, and
-- delivered after the commit. delivered_at is null while the row waits and set once pw-drakel has taken it or refused
-- it for good. start_variables holds the process start variables as JSON: party ids and dates, no personal numbers.
CREATE TABLE `process_event_outbox` (
  `id` varchar(36) NOT NULL,
  `municipality_id` varchar(8) NOT NULL,
  `namespace` varchar(32) NOT NULL,
  `errand_id` varchar(36) NOT NULL,
  `event_type` varchar(16) NOT NULL,
  `event_sub_type` varchar(32) NOT NULL,
  `process_key` varchar(128) DEFAULT NULL,
  `start_allowed` bit(1) NOT NULL DEFAULT b'0',
  `start_variables` varchar(1024) DEFAULT NULL,
  `decision` varchar(16) DEFAULT NULL,
  `signal_name` varchar(128) DEFAULT NULL,
  `created` datetime(6) NOT NULL,
  `delivered_at` datetime(6) DEFAULT NULL,
  PRIMARY KEY (`id`),
  KEY `idx_process_event_outbox_dispatch` (`delivered_at`,`created`),
  KEY `idx_process_event_outbox_errand` (`errand_id`,`delivered_at`,`created`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci;
