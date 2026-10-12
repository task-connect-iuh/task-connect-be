-- Outbox pattern bat buoc cho luong thanh toan (.claude/rules/13-async-messaging.md) - ghi ban
-- ghi nghiep vu va ban ghi outbox trong CUNG 1 transaction, 1 tien trinh nen (PaymentOutboxRelayJob)
-- doc bang nay va day len RabbitMQ. Chi Payment publish dot nay (PaymentHeldEvent/PaymentFailedEvent),
-- xem docs/PROGRESS-PAYMENT-MODULE.md.
CREATE TABLE `payment_outbox_messages` (
  `id` BINARY(16) NOT NULL,
  `aggregate_type` VARCHAR(30) NOT NULL COMMENT 'vd ESCROW_HOLD',
  `aggregate_id` BINARY(16) NOT NULL,
  `event_type` VARCHAR(50) NOT NULL COMMENT 'vd PaymentHeld, PaymentFailed',
  `payload` TEXT NOT NULL COMMENT 'JSON phang, khong chua entity JPA/du lieu dinh danh ca nhan',
  `created_at` DATETIME(3) NOT NULL,
  `published_at` DATETIME(3) NULL COMMENT 'NULL = chua day len RabbitMQ, job quet dinh ky',
  PRIMARY KEY (`id`),
  KEY `idx_payment_outbox_unpublished` (`published_at`, `created_at`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci
  COMMENT='Outbox cho luong thanh toan - xem 13-async-messaging.md.';
