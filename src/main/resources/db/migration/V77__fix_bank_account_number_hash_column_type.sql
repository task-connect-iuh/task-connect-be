-- Fix-forward: V66 khai bao bank_account_number_hash la CHAR(64), nhung PaymentBankAccount entity
-- (truong String, length=64, khong co columnDefinition rieng) khien Hibernate validate mong doi
-- VARCHAR(64) - lech kieu phat hien luc khoi dong that (SchemaManagementException). Doi sang
-- VARCHAR(64) cho khop entity, khong anh huong du lieu (bang chua co dong nao, tinh nang chua
-- duoc noi logic - xem docs/PROGRESS-PAYMENT-MODULE.md).
ALTER TABLE `payment_bank_accounts`
  MODIFY COLUMN `bank_account_number_hash` VARCHAR(64) NOT NULL COMMENT 'SHA-256 cua so tai khoan tho, dung chong trung lap - khong the UNIQUE truc tiep tren cot _enc vi IV random moi lan ma hoa';
