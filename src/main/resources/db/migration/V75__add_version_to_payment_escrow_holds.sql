-- Khoa lac quan (optimistic lock) cho payment_escrow_holds - BAT BUOC vi hang nay co the bi ghi
-- dong thoi tu 2 nguon doc lap: webhook PayOS (PENDING -> HELD) va job quet het han
-- (PENDING -> FAILED). Khong co cot nay, UPDATE "blind" cua JPA co the ghi de mat du lieu that su
-- (job het han doc duoc PENDING truoc khi webhook commit HELD, roi ghi de FAILED len tren HELD da
-- thanh cong). Xem PaymentEscrowHold.version, PaymentWebhookService, PaymentEscrowExpiryJob.
ALTER TABLE `payment_escrow_holds`
  ADD COLUMN `version` BIGINT NOT NULL DEFAULT 0 AFTER `expires_at`;
