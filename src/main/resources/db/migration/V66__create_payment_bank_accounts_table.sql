-- Nen tang cho rut tien that qua PayOS (chi ho) - xem docs/PROGRESS-PAYMENT-MODULE.md dot moi.
-- Chi Tasker dung (Poster khong co khai niem lien ket tai khoan - hoan tien tra thang ve tai
-- khoan nguon da thanh toan, xem payment_escrow_holds). status PENDING_VERIFICATION luc moi tao,
-- chuyen VERIFIED sau khi ten chu tai khoan PayOS tra ve khop fullNameOnId da KYC (qua
-- UserFacade, chua noi day o dot nay - bang nay moi chi la lop du lieu).
-- so tai khoan ma hoa AES-256-GCM (AesEncryptionService da co san, dung chung CCCD) - khong luu
-- so tho (.claude/rules/14-payment-escrow.md: cam luu thong tin nhay cam dang tho).
CREATE TABLE `payment_bank_accounts` (
  `id` BINARY(16) NOT NULL,
  `account_id` BINARY(16) NOT NULL,
  `bank_bin` VARCHAR(20) NOT NULL COMMENT 'ma ngan hang theo chuan BIN cua PayOS',
  `bank_account_number_enc` VARBINARY(255) NOT NULL COMMENT 'AES-256-GCM, xem AesEncryptionService',
  `bank_account_number_hash` CHAR(64) NOT NULL COMMENT 'SHA-256 cua so tai khoan tho, dung chong trung lap - khong the UNIQUE truc tiep tren cot _enc vi IV random moi lan ma hoa',
  `account_holder_name` VARCHAR(150) NOT NULL COMMENT 'ten chu tai khoan PayOS tra ve luc lookup',
  `status` VARCHAR(20) NOT NULL DEFAULT 'PENDING_VERIFICATION',
  `verified_at` DATETIME(3) NULL,
  `created_at` DATETIME(3) NOT NULL,
  `updated_at` DATETIME(3) NOT NULL,
  PRIMARY KEY (`id`),
  CONSTRAINT `ck_payment_bank_accounts_status`
    CHECK (`status` IN ('PENDING_VERIFICATION', 'VERIFIED', 'REJECTED')),
  CONSTRAINT `uq_payment_bank_accounts_account_bin_number`
    UNIQUE (`account_id`, `bank_bin`, `bank_account_number_hash`),
  CONSTRAINT `fk_payment_bank_accounts_account` FOREIGN KEY (`account_id`) REFERENCES `auth_accounts` (`id`),
  KEY `idx_payment_bank_accounts_account` (`account_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci
  COMMENT='Tai khoan ngan hang Tasker lien ket de rut tien qua PayOS - lop du lieu, chua noi logic xac thuc ten (can UserFacade, dot sau).';
