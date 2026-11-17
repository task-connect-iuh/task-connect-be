-- Tien chuyen khoan VE MUON cho 1 escrow hold da FAILED (het han thanh toan) - duong mat tien nang
-- nhat trong luong "booking bang chuyen khoan full escrow" (bao cao nguoi dung 2026-11-14).
--
-- Duong di cu: PaymentEscrowExpiryJob huy hold (PENDING -> FAILED) va huy booking; Poster chuyen
-- khoan muon vai giay sau; webhook PayOS ve, PaymentWebhookService.handleHoldPayment() thay hold
-- khong con PENDING va "return" IM LANG. Tien da roi khoi tai khoan Poster, nam trong tai khoan thu
-- ho cua TaskConnect, khong he co ban ghi nao noi no ton tai, khong co duong nao hoan lai. Chinh
-- sach da chon (quyet dinh nguoi dung): TU DONG hoan 100% ve dung tai khoan nguon, KHONG tru phi
-- nen tang (Poster khong nhan duoc dich vu gi ca).
--
-- Bang nay la BAN GHI PHAI CO cua khoan tien do - webhook chi GHI (trong transaction, khong goi
-- PayOS, theo .claude/rules/14-payment-escrow.md), LatePaymentRefundJob moi chi ho that ben ngoai
-- transaction. Co bang nay thi tien "muon" khong bao gio con bien mat khong dau vet: hoac
-- payos_payout_id khac NULL (da hoan xong), hoac dong do con treo va job con dang thu lai.
--
-- payos_order_code UNIQUE la chot idempotency: 1 ma don hang PayOS chi sinh ra dung 1 dong hoan
-- tien, webhook PayOS gui lai nhieu lan (retry phia ho) cung khong tao duoc dong thu 2 - khoa nay
-- la lop bao ve CUOI CUNG, dung ngay trong DB, khong phu thuoc vao bang dedupe
-- payment_webhook_events co con ban ghi hay khong.
--
-- idempotency_key sinh MOT LAN luc ghi dong nay va tai su dung cho moi lan goi POST /v1/payouts -
-- khac payoutEscrowRefund() dang tu sinh UUID.randomUUID() moi lan goi (diem yeu co san o do, de
-- lai nguyen, khong sua trong dot nay). Nho khoa co dinh nay, retry sau khi mat mang giua luc goi
-- PayOS khong the chi ho 2 lan cho cung 1 khoan.
--
-- payer_account_number_enc la BLOB ma hoa AES-256-GCM (EncryptionService), KHONG BAO GIO luu so tai
-- khoan tho - cung quy tac voi payment_escrow_holds.payer_account_number_enc (xem
-- .claude/rules/14-payment-escrow.md). Ca 3 cot payer_* lay tu payload webhook
-- (counterAccountBankId/counterAccountNumber/counterAccountName). Neu PayOS KHONG gui du 3 cot nay
-- thi khong the hoan tu dong - truong hop do KHONG ghi dong nao vao bang nay, chi log.error de Admin
-- doi soat tay (xem handleHoldPayment()).
--
-- amount la SO TIEN THAT webhook bao, khong phai held_amount cua hold - Poster co the da chuyen sai
-- so tien; nhanh nay CO Y khong nem WEBHOOK_AMOUNT_MISMATCH (nem loi se lam PayOS retry mai va van
-- khong ai hoan tien), cu hoan dung so da nhan.
--
-- attempt_count/last_error chi de quan sat: job KHONG dung chung de bo cuoc (mirror
-- EscrowRefundPayoutJob - cu thu lai moi phut cho den khi xong, khong co trang thai "FAILED han"),
-- nhung qua nguong PayoutRetryPolicy.MAX_ATTEMPTS thi log len muc ERROR de dong treo nay noi len
-- trong monitoring thay vi chim trong log.warn moi phut.
CREATE TABLE `payment_late_payment_refunds` (
  `id` BINARY(16) NOT NULL,
  `escrow_hold_id` BINARY(16) NOT NULL,
  `booking_id` BINARY(16) NOT NULL COMMENT 'denormalized tu hold, de doi soat/log khong phai join',
  `poster_id` BINARY(16) NOT NULL COMMENT 'denormalized tu hold - nguoi se nhan lai tien',
  `payos_order_code` VARCHAR(100) NOT NULL COMMENT 'ma don hang PayOS cua lan thanh toan muon',
  `amount` BIGINT UNSIGNED NOT NULL COMMENT 'so tien THAT webhook bao, hoan 100% khong tru phi',
  `payer_bank_bin` VARCHAR(20) NOT NULL,
  `payer_account_number_enc` VARBINARY(255) NOT NULL COMMENT 'AES-256-GCM, cam luu so tai khoan tho',
  `payer_account_name` VARCHAR(150) NULL,
  `idempotency_key` VARCHAR(100) NOT NULL COMMENT 'co dinh suot doi dong nay, dung lai o moi lan goi POST /v1/payouts',
  `payos_payout_id` VARCHAR(100) NULL COMMENT 'khac NULL = da chi ho xong, job bo qua dong nay',
  `attempt_count` INT UNSIGNED NOT NULL DEFAULT 0,
  `last_error` VARCHAR(500) NULL,
  `created_at` DATETIME(3) NOT NULL,
  `updated_at` DATETIME(3) NOT NULL,
  `refunded_at` DATETIME(3) NULL,
  PRIMARY KEY (`id`),
  CONSTRAINT `uq_payment_late_payment_refunds_order_code` UNIQUE (`payos_order_code`),
  CONSTRAINT `fk_payment_late_payment_refunds_hold` FOREIGN KEY (`escrow_hold_id`) REFERENCES `payment_escrow_holds` (`id`),
  CONSTRAINT `fk_payment_late_payment_refunds_booking` FOREIGN KEY (`booking_id`) REFERENCES `booking_bookings` (`id`),
  CONSTRAINT `fk_payment_late_payment_refunds_poster` FOREIGN KEY (`poster_id`) REFERENCES `auth_accounts` (`id`),
  KEY `idx_payment_late_payment_refunds_pending` (`payos_payout_id`, `created_at`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci
  COMMENT='Tien ve MUON sau khi escrow hold da FAILED - phai hoan 100% ve tai khoan nguon, xem LatePaymentRefund.java';
