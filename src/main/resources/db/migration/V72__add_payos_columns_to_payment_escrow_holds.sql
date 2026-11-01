-- Cot phuc vu tich hop PayOS thuc cho payment_escrow_holds - xem docs/PROGRESS-PAYMENT-MODULE.md.
-- payos_order_code UNIQUE (NULL duoc phep trung nhau trong MariaDB/InnoDB - chi cac hold da tung
-- goi PayOS moi co gia tri). payer_* luu lai tu webhook PAID de PaymentFacade.refund() tra tien
-- thang ve dung tai khoan nguon, khong can Poster tu lien ket lai.
ALTER TABLE `payment_escrow_holds`
  ADD COLUMN `payos_order_code` VARCHAR(100) NULL AFTER `status`,
  ADD COLUMN `checkout_url` VARCHAR(500) NULL AFTER `payos_order_code`,
  ADD COLUMN `payer_bank_bin` VARCHAR(20) NULL AFTER `checkout_url`,
  ADD COLUMN `payer_account_number_enc` VARBINARY(255) NULL AFTER `payer_bank_bin`,
  ADD COLUMN `payer_account_name` VARCHAR(150) NULL AFTER `payer_account_number_enc`,
  ADD COLUMN `expires_at` DATETIME(3) NULL AFTER `payer_account_name`;

ALTER TABLE `payment_escrow_holds`
  ADD CONSTRAINT `uq_payment_escrow_holds_order_code` UNIQUE (`payos_order_code`);
