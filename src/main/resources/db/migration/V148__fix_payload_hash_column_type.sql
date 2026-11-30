-- V146 tao payload_hash kieu CHAR(64), nhung UnmatchedPayment entity khai @Column(length = 64)
-- khong columnDefinition -> Hibernate suy ra VARCHAR(64), gay Schema-validation mismatch luc start app.
-- Doi lai thanh VARCHAR(64) cho khop entity, khong doi du lieu.
ALTER TABLE `payment_unmatched_payments`
  MODIFY COLUMN `payload_hash` VARCHAR(64) NULL;
