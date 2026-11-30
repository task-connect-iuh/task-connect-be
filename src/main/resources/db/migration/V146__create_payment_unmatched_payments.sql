-- Bang "KHOAN TIEN CHUA DINH DANH" - dau vet bat buoc cho moi dong tien THAT da ve tai khoan thu ho
-- cua TaskConnect ma he thong KHONG the tu dong dua ve dung so sach nghiep vu (nhan xet vong 2 cua
-- phan bien SSRC 2026, muc 2.1 + 2.2).
--
-- Truoc V146, ba truong hop duoi day chi de lai log:
--   1) NO_DESTINATION   - webhook co chu ky dung, amount > 0, nhung orderCode khong tra cuu ra
--                         hold/topup/phi nen tang/cong no hoan tien nao (log.warn trong
--                         PaymentWebhookService.handlePaymentRequestWebhook()).
--   2) NO_PAYER_ACCOUNT - tien ve MUON cho 1 hold da FAILED nhung PayOS khong gui kem thong tin tai
--                         khoan nguon, nen khong the ghi payment_late_payment_refunds (bang do
--                         NOT NULL ca payer_bank_bin va payer_account_number_enc) va khong the chi
--                         ho tu dong (log.error trong handleLatePayment()).
--   3) APPLY_FAILED     - transaction webhook da biet tien ve nhung roi NEM LOI va ROLL BACK (vd
--                         lech so tien, xung dot khoa, loi ha tang). Roll back xoa luon ca hang
--                         dedupe payment_webhook_events, nen lan PayOS gui lai van xu ly duoc -
--                         NHUNG viec cuu tien khi do phu thuoc hoan toan vao viec nha cung cap co
--                         retry hay khong. Dong trong bang nay la dau vet KHONG phu thuoc dieu do.
-- Log khong phai so sach: khong truy van duoc, khong co trang thai da/chua xu ly, va se bi xoay vong.
--
-- GHI TRONG TRANSACTION RIENG (REQUIRES_NEW, xem UnmatchedPaymentService) - day la diem khac biet
-- quan trong nhat cua bang nay so voi payment_late_payment_refunds: dong ghi nhan PHAI song sot
-- qua chinh cai roll back da sinh ra no.
--
-- CAM luu so tai khoan tho (.claude/rules/14-payment-escrow.md): payload webhook PayOS co
-- counterAccountNumber, nen bang nay KHONG luu nguyen payload. Chi luu cac truong can cho doi soat
-- (ma don hang, so tien, BIN ngan hang, ten chu tai khoan) cong payer_account_number_enc da ma hoa
-- AES-256-GCM giong payment_escrow_holds, va payload_hash de doi chieu lai dung hang trong
-- payment_webhook_events khi can.
--
-- UNIQUE (payos_order_code, reason) la chot chong ghi lap (replay): PayOS gui lai webhook bao nhieu
-- lan - ke ca payload khac di chut nen vuot qua dedupe payloadHash - cung chi sinh dung 1 dong cho
-- moi cap (ma don hang, ly do). Cho phep 2 dong khac reason tren cung 1 orderCode vi do la 2 van de
-- khac nhau can Admin xu ly khac nhau.
--
-- KHONG co cot version (giong payment_late_payment_refunds): sau khi tao, hang nay chi co DUNG MOT
-- nguon ghi - thao tac danh dau da doi soat cua Admin - va thao tac do idempotent qua dieu kien
-- status = 'PENDING_REVIEW'.
--
-- KHONG co FOREIGN KEY tren escrow_hold_id - CO Y, khong phai bo sot: dong nay duoc INSERT tu mot
-- transaction RIENG trong khi transaction webhook ben ngoai dang giu khoa PESSIMISTIC_WRITE tren
-- dung hang payment_escrow_holds do. InnoDB se kiem tra FK bang cach xin khoa chia se tren hang cha
-- -> cho khoa cua chinh transaction da bi tam dung -> lock wait timeout. Mat FK o day doi lay viec
-- ghi duoc dau vet, va dau vet quan trong hon tinh toan ven tham chieu cua mot bang doi soat.
CREATE TABLE `payment_unmatched_payments` (
  `id` BINARY(16) NOT NULL,
  `payos_order_code` VARCHAR(100) NOT NULL COMMENT 'ma don hang PayOS lay tu webhook',
  `amount` BIGINT UNSIGNED NOT NULL COMMENT 'so tien THAT webhook bao, dong',
  `reason` VARCHAR(32) NOT NULL COMMENT 'NO_DESTINATION | NO_PAYER_ACCOUNT | APPLY_FAILED',
  `status` VARCHAR(32) NOT NULL DEFAULT 'PENDING_REVIEW' COMMENT 'PENDING_REVIEW | RESOLVED',
  `escrow_hold_id` BINARY(16) NULL COMMENT 'hold lien quan neu tra cuu duoc, NULL voi NO_DESTINATION - khong co FK, xem comment dau file',
  `payer_bank_bin` VARCHAR(20) NULL,
  `payer_account_number_enc` VARBINARY(255) NULL COMMENT 'AES-256-GCM, cam luu so tai khoan tho',
  `payer_account_name` VARCHAR(150) NULL,
  `payload_hash` CHAR(64) NULL COMMENT 'SHA-256 cua phan data webhook - doi chieu payment_webhook_events',
  `detail` VARCHAR(500) NULL COMMENT 'mo ta ngan: loai ngoai le/ma loi da lam transaction webhook roll back',
  `resolution_note` VARCHAR(500) NULL COMMENT 'Admin ghi da doi soat/hoan tay the nao',
  `resolved_by` BINARY(16) NULL,
  `resolved_at` DATETIME(3) NULL,
  `created_at` DATETIME(3) NOT NULL,
  `updated_at` DATETIME(3) NOT NULL,
  PRIMARY KEY (`id`),
  CONSTRAINT `uq_payment_unmatched_payments_order_reason` UNIQUE (`payos_order_code`, `reason`),
  CONSTRAINT `fk_payment_unmatched_payments_resolved_by` FOREIGN KEY (`resolved_by`) REFERENCES `auth_accounts` (`id`),
  KEY `idx_payment_unmatched_payments_pending` (`status`, `created_at`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci
  COMMENT='Tien that da ve nhung chua dua duoc vao so sach - hang doi doi soat cua Admin, xem UnmatchedPayment.java';
