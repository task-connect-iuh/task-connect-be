CREATE TABLE `complaint_complaints` (
  `id` BINARY(16) NOT NULL,
  `booking_id` BINARY(16) NOT NULL,
  `poster_id` BINARY(16) NOT NULL,
  `tasker_id` BINARY(16) NOT NULL,
  `reason` VARCHAR(30) NOT NULL,
  `description` VARCHAR(2000) NOT NULL,
  `requested_outcome` VARCHAR(20) NOT NULL,
  `requested_amount` BIGINT UNSIGNED NULL,
  `refund_bank_account_id` BINARY(16) NOT NULL,
  `status` VARCHAR(20) NOT NULL DEFAULT 'NEGOTIATING',
  `verdict_type` VARCHAR(20) NULL,
  `verdict_refund_amount` BIGINT UNSIGNED NULL,
  `verdict_reason` VARCHAR(2000) NULL,
  `verdict_sanction_days` INT NULL,
  `negotiation_expires_at` DATETIME(3) NOT NULL,
  `created_at` DATETIME(3) NOT NULL,
  `updated_at` DATETIME(3) NOT NULL,
  `agreed_at` DATETIME(3) NULL,
  `withdrawn_at` DATETIME(3) NULL,
  `escalated_at` DATETIME(3) NULL,
  `resolved_at` DATETIME(3) NULL,
  PRIMARY KEY (`id`),
  CONSTRAINT `ck_complaint_complaints_reason`
    CHECK (`reason` IN ('QUALITY_NOT_MET', 'INCOMPLETE_SCOPE', 'PROPERTY_DAMAGE', 'OTHER')),
  CONSTRAINT `ck_complaint_complaints_outcome`
    CHECK (`requested_outcome` IN ('PARTIAL_REFUND', 'FULL_REFUND', 'REDO_NO_REFUND')),
  CONSTRAINT `ck_complaint_complaints_status`
    CHECK (`status` IN ('NEGOTIATING', 'AGREED', 'WITHDRAWN', 'ARBITRATION', 'RESOLVED', 'REJECTED')),
  CONSTRAINT `uq_complaint_complaints_booking` UNIQUE (`booking_id`),
  CONSTRAINT `fk_complaint_complaints_booking` FOREIGN KEY (`booking_id`) REFERENCES `booking_bookings` (`id`),
  CONSTRAINT `fk_complaint_complaints_poster` FOREIGN KEY (`poster_id`) REFERENCES `auth_accounts` (`id`),
  CONSTRAINT `fk_complaint_complaints_tasker` FOREIGN KEY (`tasker_id`) REFERENCES `auth_accounts` (`id`),
  CONSTRAINT `fk_complaint_complaints_bank_account` FOREIGN KEY (`refund_bank_account_id`) REFERENCES `payment_bank_accounts` (`id`),
  KEY `idx_complaint_complaints_poster` (`poster_id`),
  KEY `idx_complaint_complaints_tasker` (`tasker_id`),
  KEY `idx_complaint_complaints_status` (`status`),
  KEY `idx_complaint_complaints_negotiation_expires` (`status`, `negotiation_expires_at`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci
  COMMENT='Khieu nai cua Poster sau khi booking da nghiem thu - xem Complaint.java.';

CREATE TABLE `complaint_messages` (
  `id` BINARY(16) NOT NULL,
  `complaint_id` BINARY(16) NOT NULL,
  `sender_account_id` BINARY(16) NULL,
  `message_type` VARCHAR(20) NOT NULL,
  `body` VARCHAR(4000) NULL,
  `proposal_amount` BIGINT UNSIGNED NULL,
  `proposal_status` VARCHAR(20) NULL,
  `evidence_request_target_user_id` BINARY(16) NULL,
  `evidence_request_due_at` DATETIME(3) NULL,
  `evidence_request_answered` TINYINT(1) NOT NULL DEFAULT 0,
  `created_at` DATETIME(3) NOT NULL,
  PRIMARY KEY (`id`),
  CONSTRAINT `ck_complaint_messages_type`
    CHECK (`message_type` IN ('SYSTEM', 'MESSAGE', 'PROPOSAL', 'EVIDENCE_REQUEST')),
  CONSTRAINT `ck_complaint_messages_proposal_status`
    CHECK (`proposal_status` IN ('PENDING', 'ACCEPTED', 'REJECTED', 'SUPERSEDED')),
  CONSTRAINT `fk_complaint_messages_complaint` FOREIGN KEY (`complaint_id`) REFERENCES `complaint_complaints` (`id`),
  CONSTRAINT `fk_complaint_messages_sender` FOREIGN KEY (`sender_account_id`) REFERENCES `auth_accounts` (`id`),
  KEY `idx_complaint_messages_complaint` (`complaint_id`, `created_at`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci
  COMMENT='Tin nhan/de xuat/yeu cau bang chung trong 1 khieu nai - xem ComplaintMessage.java.';

CREATE TABLE `complaint_message_attachments` (
  `id` BINARY(16) NOT NULL,
  `complaint_message_id` BINARY(16) NOT NULL,
  `file_url` VARCHAR(500) NOT NULL,
  `file_type` VARCHAR(20) NOT NULL,
  `file_size_bytes` BIGINT UNSIGNED NOT NULL,
  `uploaded_at` DATETIME(3) NOT NULL,
  PRIMARY KEY (`id`),
  CONSTRAINT `ck_complaint_message_attachments_type` CHECK (`file_type` IN ('IMAGE', 'VIDEO')),
  CONSTRAINT `fk_complaint_message_attachments_message` FOREIGN KEY (`complaint_message_id`) REFERENCES `complaint_messages` (`id`),
  KEY `idx_complaint_message_attachments_message` (`complaint_message_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci
  COMMENT='Tep dinh kem (anh/video) cua 1 tin nhan khieu nai - toi da 8 tep/khieu nai, kiem o service.';
