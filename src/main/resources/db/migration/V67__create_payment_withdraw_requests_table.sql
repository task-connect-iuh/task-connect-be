-- Nen tang cho rut tien that qua PayOS payout API - xem docs/PROGRESS-PAYMENT-MODULE.md dot moi.
-- idempotency_key: UNIQUE theo account_id, chong tao trung khi client goi lai (mat mang/timeout)
-- - xem .claude/rules/14-payment-escrow.md muc nhat quan. Bang nay moi chi la lop du lieu, chua
-- noi vao PaymentFacade/outbox/PayOsClient (dot sau).
CREATE TABLE `payment_withdraw_requests` (
  `id` BINARY(16) NOT NULL,
  `wallet_id` BINARY(16) NOT NULL,
  `bank_account_id` BINARY(16) NOT NULL,
  `account_id` BINARY(16) NOT NULL COMMENT 'denormalized tu wallet, dung lam khoa UNIQUE idempotency theo tai khoan',
  `amount` BIGINT UNSIGNED NOT NULL,
  `idempotency_key` VARCHAR(100) NOT NULL,
  `payos_payout_id` VARCHAR(100) NULL COMMENT 'PayOS tra ve sau khi goi payout thanh cong',
  `status` VARCHAR(20) NOT NULL DEFAULT 'PENDING',
  `failure_reason` VARCHAR(255) NULL,
  `created_at` DATETIME(3) NOT NULL,
  `completed_at` DATETIME(3) NULL,
  PRIMARY KEY (`id`),
  CONSTRAINT `ck_payment_withdraw_requests_status`
    CHECK (`status` IN ('PENDING', 'PROCESSING', 'COMPLETED', 'FAILED')),
  CONSTRAINT `uq_payment_withdraw_requests_idempotency` UNIQUE (`account_id`, `idempotency_key`),
  CONSTRAINT `fk_payment_withdraw_requests_wallet` FOREIGN KEY (`wallet_id`) REFERENCES `payment_wallets` (`id`),
  CONSTRAINT `fk_payment_withdraw_requests_bank_account` FOREIGN KEY (`bank_account_id`) REFERENCES `payment_bank_accounts` (`id`),
  KEY `idx_payment_withdraw_requests_wallet` (`wallet_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci
  COMMENT='Yeu cau rut tien Tasker qua PayOS - lop du lieu, chua noi logic goi PayOS (dot sau).';
