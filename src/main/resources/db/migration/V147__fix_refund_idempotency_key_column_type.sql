-- V145 tao refund_idempotency_key kieu CHAR(36), nhung PaymentEscrowHold entity khai @Column(length = 36)
-- khong columnDefinition -> Hibernate suy ra VARCHAR(36), gay Schema-validation mismatch luc start app.
-- Doi lai thanh VARCHAR(36) cho khop entity, khong doi du lieu.
ALTER TABLE `payment_escrow_holds`
  MODIFY COLUMN `refund_idempotency_key` VARCHAR(36) NULL;
