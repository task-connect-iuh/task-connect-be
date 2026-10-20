-- Bao cao nguoi dung: payout loi code=606 "Idempotency key da ton tai" lap lai het ca 6/6 lan thu
-- sau khi Tasker bam "Thu lai" (retryFailedPayout()) tren 1 yeu cau da FAILED han. Nguyen nhan:
-- PaymentFacadeImpl.attemptPayout() dung THANG payment_withdraw_requests.id (khong doi qua cac
-- chu ky retry) lam x-idempotency-key gui PayOS - dung cho 6 lan thu TU DONG trong CUNG 1 chu ky
-- (dung muc dich: PayOS tra loi an toan "da xu ly roi" neu lan truoc thanh cong ma minh bi mat
-- ket noi khong biet), nhung khi 1 chu ky da het han that bai va Tasker kich hoat lai qua
-- reopenForRetry(), key nay van la UUID cu - neu PayOS da tung ghi nhan key do (vd 1 trong 6 lan
-- truoc do thuc ra da toi duoc PayOS truoc khi loi o buoc sau), moi chu ky retry tiep theo se LUON
-- bi tu choi 606 vinh vien, khong co cach nao thoat ra.
--
-- payos_attempt_key: UUID rieng cho "x-idempotency-key" gui PayOS, TACH khoi id va khoi
-- idempotency_key (cot do la khoa dedupe NOI BO theo accountId, vd "release:{bookingId}", khong
-- lien quan PayOS). Gan = id luc tao (gia tri ban dau), REGENERATE moi lan reopenForRetry() mo 1
-- chu ky retry moi - 6 lan thu TU DONG trong cung 1 chu ky van dung chung 1 gia tri (giu dung tinh
-- idempotent that su cho retry ngan han).
ALTER TABLE `payment_withdraw_requests`
  ADD COLUMN `payos_attempt_key` CHAR(36) NULL COMMENT 'UUID dung lam x-idempotency-key gui PayOS, doi moi khi mo 1 chu ky retry thu cong' AFTER `payos_payout_id`;

-- Backfill cho du lieu cu: dung lai dung id (dang UUID chuan co dau gach ngang, khop dinh dang
-- PayOS yeu cau) - hanh vi KHONG doi cho cac yeu cau dang PENDING/PROCESSING/COMPLETED tu truoc,
-- chi khac tu lan reopenForRetry() dau tien sau nay tro di.
UPDATE `payment_withdraw_requests`
SET `payos_attempt_key` = LOWER(CONCAT(
  SUBSTR(HEX(id), 1, 8), '-',
  SUBSTR(HEX(id), 9, 4), '-',
  SUBSTR(HEX(id), 13, 4), '-',
  SUBSTR(HEX(id), 17, 4), '-',
  SUBSTR(HEX(id), 21, 12)
))
WHERE `payos_attempt_key` IS NULL;

ALTER TABLE `payment_withdraw_requests`
  MODIFY COLUMN `payos_attempt_key` CHAR(36) NOT NULL;
