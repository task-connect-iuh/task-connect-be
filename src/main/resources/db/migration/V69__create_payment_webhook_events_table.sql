-- Bang dedupe webhook PayOS - callback co the gui lai nhieu lan (xem muc "Tich hop Sepay"/
-- nhat quan cua .claude/rules/14-payment-escrow.md, ap dung tuong tu cho PayOS). Insert 1 dong o
-- day TRUOC khi xu ly nghiep vu; trung UNIQUE thi bo qua im lang, khong nem loi. Bang nay moi chi
-- la lop du lieu, chua co controller webhook nao insert vao (dot sau, can PayOsClient).
CREATE TABLE `payment_webhook_events` (
  `id` BINARY(16) NOT NULL,
  `provider` VARCHAR(20) NOT NULL DEFAULT 'PAYOS',
  `order_code` VARCHAR(100) NOT NULL,
  `payload_hash` CHAR(64) NOT NULL COMMENT 'SHA-256 cua payload tho, phat hien webhook gui lai cung noi dung',
  `received_at` DATETIME(3) NOT NULL,
  PRIMARY KEY (`id`),
  CONSTRAINT `uq_payment_webhook_events_dedupe` UNIQUE (`provider`, `order_code`, `payload_hash`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci
  COMMENT='Dedupe webhook cong thanh toan - lop du lieu, chua noi controller nao (dot sau).';
