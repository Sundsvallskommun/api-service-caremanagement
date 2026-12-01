-- What pw-drakel reports back about the process of an errand. errand_process holds one row per process instance;
-- active_marker is 1 while the instance lives and NULL once it is terminal, so the unique key on
-- (errand_id, active_marker) allows one live instance per errand and any number of finished ones.
CREATE TABLE `errand_process` (
  `id` varchar(36) NOT NULL,
  `errand_id` varchar(36) NOT NULL,
  `municipality_id` varchar(8) NOT NULL,
  `namespace` varchar(32) NOT NULL,
  `process_service` varchar(64) NOT NULL,
  `process_key` varchar(128) NOT NULL,
  `process_instance_id` varchar(64) DEFAULT NULL,
  `process_status` varchar(32) NOT NULL,
  `current_activity_id` varchar(255) DEFAULT NULL,
  `current_activity_name` varchar(255) DEFAULT NULL,
  `outstanding_external_task_id` varchar(64) DEFAULT NULL,
  `error_code` varchar(64) DEFAULT NULL,
  `error_message` varchar(2048) DEFAULT NULL,
  `started` datetime(6) DEFAULT NULL,
  `ended` datetime(6) DEFAULT NULL,
  `active_marker` bit(1) DEFAULT NULL,
  `created` datetime(6) NOT NULL,
  `modified` datetime(6) DEFAULT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uq_errand_process_process_instance_id` (`process_instance_id`),
  UNIQUE KEY `uq_errand_process_one_active_per_errand` (`errand_id`,`active_marker`),
  KEY `idx_errand_process_errand_id` (`errand_id`),
  CONSTRAINT `fk_errand_process_errand_id` FOREIGN KEY (`errand_id`) REFERENCES `errand` (`id`) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci;

-- The activity log of an errand's processes. The unique key makes a replayed report add no duplicate entries.
CREATE TABLE `errand_process_activity` (
  `id` varchar(36) NOT NULL,
  `errand_process_id` varchar(36) DEFAULT NULL,
  `errand_id` varchar(36) NOT NULL,
  `external_task_id` varchar(64) DEFAULT NULL,
  `activity_type` varchar(64) NOT NULL,
  `activity_id` varchar(255) DEFAULT NULL,
  `activity_name` varchar(255) DEFAULT NULL,
  `severity` varchar(16) NOT NULL DEFAULT 'INFO',
  `message` varchar(2048) DEFAULT NULL,
  `error_code` varchar(64) DEFAULT NULL,
  `occurred_at` datetime(6) NOT NULL,
  `created` datetime(6) NOT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uq_errand_process_activity_idempotency` (`errand_process_id`,`external_task_id`,`activity_id`),
  KEY `idx_errand_process_activity_process_occurred` (`errand_process_id`,`occurred_at`),
  KEY `idx_errand_process_activity_errand_occurred` (`errand_id`,`occurred_at`),
  KEY `idx_errand_process_activity_created` (`created`),
  CONSTRAINT `fk_errand_process_activity_process_id` FOREIGN KEY (`errand_process_id`) REFERENCES `errand_process` (`id`) ON DELETE CASCADE,
  CONSTRAINT `fk_errand_process_activity_errand_id` FOREIGN KEY (`errand_id`) REFERENCES `errand` (`id`) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci;

-- The signals a process instance waits for from a caseworker right now. The name is compared byte for byte, as the
-- process engine compares message names.
CREATE TABLE `errand_process_signal` (
  `id` varchar(36) NOT NULL,
  `errand_process_id` varchar(36) NOT NULL,
  `name` varchar(128) CHARACTER SET utf8mb4 COLLATE utf8mb4_nopad_bin NOT NULL,
  `label` varchar(255) DEFAULT NULL,
  `sort_order` int NOT NULL DEFAULT 0,
  `created` datetime(6) NOT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uq_errand_process_signal_process_name` (`errand_process_id`,`name`),
  CONSTRAINT `fk_errand_process_signal_process_id` FOREIGN KEY (`errand_process_id`) REFERENCES `errand_process` (`id`) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci;
