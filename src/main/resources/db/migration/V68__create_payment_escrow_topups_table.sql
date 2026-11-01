-- Nen tang cho thanh toan chi phi phat sinh theo tung giao dich qua PayOS (thay cho
-- topUpToTarget() tu tru vi nhu hien tai) - xem docs/PROGRESS-PAYMENT-MODULE.md dot moi. Moi
-- chi phi phat sinh duoc duyet se tao 1 dong o day gan voi escrow_hold_id, status PENDING cho
-- den khi webhook PayOS xac nhan PAID moi duoc cong vao held_amount. Bang nay moi chi la lop du
-- lieu, chua noi vao PaymentFacade.topUpToTarget() (dot sau, can PayOsClient).
CREATE TABLE `payment_escrow_topups` (
  `id` BINARY(16) NOT NULL,
  `escrow_hold_id` BINARY(16) NOT NULL,
  `delta_amount` BIGINT UNSIGNED NOT NULL,
  `payos_order_code` VARCHAR(100) NULL,
  `checkout_url` VARCHAR(500) NULL,
  `status` VARCHAR(20) NOT NULL DEFAULT 'PENDING',
  `created_at` DATETIME(3) NOT NULL,
  `paid_at` DATETIME(3) NULL,
  PRIMARY KEY (`id`),
  CONSTRAINT `ck_payment_escrow_topups_status`
    CHECK (`status` IN ('PENDING', 'PAID', 'FAILED')),
  CONSTRAINT `uq_payment_escrow_topups_order_code` UNIQUE (`payos_order_code`),
  CONSTRAINT `fk_payment_escrow_topups_hold` FOREIGN KEY (`escrow_hold_id`) REFERENCES `payment_escrow_holds` (`id`),
  KEY `idx_payment_escrow_topups_hold` (`escrow_hold_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci
  COMMENT='Phien thanh toan chi phi phat sinh qua PayOS cho 1 escrow hold - lop du lieu, chua noi logic (dot sau).';
