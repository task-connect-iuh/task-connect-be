-- Khoa idempotency CO DINH cho nhanh hoan tien do HUY LICH HEN (PaymentFacadeImpl.payoutEscrowRefund).
--
-- Truoc dot nay, nhanh do sinh UUID.randomUUID() lam x-idempotency-key o MOI lan goi
-- POST /v1/payouts - do duoc bang PaymentPayoutIdempotencyMeasurementTest: 6 lan thu lai cua cung
-- mot khoan hoan tien gui di 6 khoa khac nhau. Hai nhanh chi ho con lai khong co diem yeu nay
-- (payment_withdraw_requests.payos_attempt_key o V85, payment_late_payment_refunds.idempotency_key
-- o V140). Hau qua: neu lan goi truoc THUC RA da toi PayOS nhung he thong mat ket noi nen khong
-- nhan duoc phan hoi, lan thu tiep theo mang mot khoa moi nen PayOS coi la mot lenh chi MOI - chi
-- ho hai lan cho cung mot khoan tien that. Day dung la loai loi "mat tien that" ma ca luong escrow
-- duoc thiet ke de chan, nen sua thay vi de lai o phan huong phat trien.
--
-- Gia tri khoa = chinh id cua ban ghi tam giu (UUID dang co dau gach ngang, dung dinh dang PayOS
-- yeu cau), gan MOT LAN luc markRefunded() va khong bao gio doi. Chon gia tri tat dinh thay vi
-- UUID.randomUUID() de entity khong chua nguon ngau nhien - phep do lap lai duoc chinh xac.
-- KHAC payment_withdraw_requests.payos_attempt_key (co REGENERATE moi chu ky retry thu cong): o
-- nhanh nay khong co trang thai "that bai han" - EscrowRefundPayoutJob cu thu lai moi phut cho den
-- khi xong (mirror LatePaymentRefundJob), nen khoa phai co dinh suot doi ban ghi.
ALTER TABLE `payment_escrow_holds`
  ADD COLUMN `refund_idempotency_key` CHAR(36) NULL
    COMMENT 'x-idempotency-key gui PayOS khi hoan tien do huy lich hen - co dinh suot doi ban ghi, NULL khi chua REFUNDED'
    AFTER `refund_payos_payout_id`;

-- Backfill cho cac ban ghi da REFUNDED truoc migration nay: dung lai dung id, giong cach V85 lam
-- cho payment_withdraw_requests. Cac ban ghi nay co the da duoc chi ho xong bang mot khoa ngau
-- nhien cu; backfill chi bao dam tu lan goi TIEP THEO tro di moi lan thu deu mang cung mot khoa.
UPDATE `payment_escrow_holds`
SET `refund_idempotency_key` = LOWER(CONCAT(
  SUBSTR(HEX(id), 1, 8), '-',
  SUBSTR(HEX(id), 9, 4), '-',
  SUBSTR(HEX(id), 13, 4), '-',
  SUBSTR(HEX(id), 17, 4), '-',
  SUBSTR(HEX(id), 21, 12)
))
WHERE `status` = 'REFUNDED' AND `refund_idempotency_key` IS NULL;
