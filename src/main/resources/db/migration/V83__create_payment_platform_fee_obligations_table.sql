-- Luong "tra tien mat" (quyet dinh nguoi dung 2026-10-15): PaymentMethod.FEE_ONLY_ESCROW tu day
-- KHONG con giu truoc dong nao qua PayOS luc Poster chon Tasker - toan bo 100% la tien mat giua
-- Poster/Tasker, he thong khong quan ly. Doi lai, Tasker no lai phi nen tang cho TaskConnect NGAY
-- SAU KHI Poster bam "Xac nhan hoan tat" (xem BookingFacadeImpl.confirmCompletion()) - 1 dong o
-- day cho moi booking tien mat, status PENDING cho den khi Tasker tu thanh toan qua PayOS
-- (checkout_url, cung 2 buoc voi payment_escrow_topups) hoac qua han (OVERDUE, xem
-- PlatformFeeObligationExpiryJob) - qua han thi chan Tasker ung tuyen viec moi cho den khi tra
-- xong (TaskApplicationService.apply()).
CREATE TABLE `payment_platform_fee_obligations` (
  `id` BINARY(16) NOT NULL,
  `booking_id` BINARY(16) NOT NULL,
  `tasker_id` BINARY(16) NOT NULL,
  `amount` BIGINT UNSIGNED NOT NULL,
  `payos_order_code` VARCHAR(100) NULL,
  `checkout_url` VARCHAR(500) NULL,
  `status` VARCHAR(20) NOT NULL DEFAULT 'PENDING',
  `due_at` DATETIME(3) NOT NULL,
  `created_at` DATETIME(3) NOT NULL,
  `paid_at` DATETIME(3) NULL,
  PRIMARY KEY (`id`),
  CONSTRAINT `ck_payment_platform_fee_obligations_status`
    CHECK (`status` IN ('PENDING', 'PAID', 'OVERDUE')),
  CONSTRAINT `uq_payment_platform_fee_obligations_booking` UNIQUE (`booking_id`),
  CONSTRAINT `uq_payment_platform_fee_obligations_order_code` UNIQUE (`payos_order_code`),
  CONSTRAINT `fk_payment_platform_fee_obligations_booking` FOREIGN KEY (`booking_id`) REFERENCES `booking_bookings` (`id`),
  CONSTRAINT `fk_payment_platform_fee_obligations_tasker` FOREIGN KEY (`tasker_id`) REFERENCES `auth_accounts` (`id`),
  KEY `idx_payment_platform_fee_obligations_tasker_status` (`tasker_id`, `status`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci
  COMMENT='Nghia vu Tasker tu nop phi nen tang cho 1 booking tra tien mat - xem PlatformFeeObligation.';
