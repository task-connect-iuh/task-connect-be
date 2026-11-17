-- Chot (snapshot) ty le phi nen tang NGAY LUC TAO booking - quyet dinh nguoi dung 2026-11-13:
-- doi platform_fee_rate sau khi booking da tao (vd 8% -> 10%) KHONG duoc anh huong booking da
-- cam ket tu truoc, tranh gay boi roi cho Poster/Tasker da biet muc phi luc thanh toan. Khac
-- complaint_deadline_at (V134, chot luc COMPLETED) - cot nay chot NGAY LUC TAO, dung o
-- confirmCompletion() thay cho AdminFacade.getPlatformFeeRate() doc truc tiep nhu truoc.
ALTER TABLE `booking_bookings`
  ADD COLUMN `platform_fee_rate` DECIMAL(10,4) NULL AFTER `payment_method`;

-- Backfill booking da ton tai truoc migration nay: khong the biet chinh xac ty le hieu luc tai
-- thoi diem tao cua tung booking (khong co lich su truoc V133), nen dung gia tri hien hanh cua
-- tham so lam gia tri "tot nhat co the" - chi anh huong booking con dang xu ly (chua COMPLETED/
-- CANCELLED), vi booking da xong thi phi da tinh xong tu truoc, cot nay chi de nhat quan du lieu.
UPDATE `booking_bookings` b
SET b.platform_fee_rate = (
  SELECT sp.value_decimal FROM `system_parameters` sp WHERE sp.param_key = 'platform_fee_rate'
)
WHERE b.platform_fee_rate IS NULL;

ALTER TABLE `booking_bookings`
  MODIFY COLUMN `platform_fee_rate` DECIMAL(10,4) NOT NULL;
