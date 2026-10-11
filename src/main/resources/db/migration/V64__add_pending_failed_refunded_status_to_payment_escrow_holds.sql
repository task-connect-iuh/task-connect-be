-- Fix-forward: mo rong CHECK status them PENDING, FAILED, REFUNDED - chuan bi nen tang cho tich
-- hop PayOS thuc (xem docs/PROGRESS-PAYMENT-MODULE.md dot moi). Dot nay CHI wiring REFUNDED qua
-- PaymentFacade.refund()/PaymentEscrowHold.markRefunded() - PENDING/FAILED van la gia tri "chet"
-- (chua co code path nao set toi), danh truoc cho dot sau khi holdInitial()/topUpToTarget() doi
-- sang cho PayOS webhook xac nhan thay vi luon thanh cong ngay (cung tien le voi cach RELEASED
-- tung duoc khai bao truoc o V59).
ALTER TABLE `payment_escrow_holds`
  DROP CONSTRAINT `ck_payment_escrow_holds_status`;
ALTER TABLE `payment_escrow_holds`
  ADD CONSTRAINT `ck_payment_escrow_holds_status`
    CHECK (`status` IN ('PENDING', 'HELD', 'RELEASED', 'REFUNDED', 'FAILED'));
