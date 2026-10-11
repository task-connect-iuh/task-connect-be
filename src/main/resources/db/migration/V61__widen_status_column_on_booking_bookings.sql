-- Fix-forward: cot status dang VARCHAR(20) (V31) - AWAITING_CONFIRMATION dai 21 ky tu nen khong
-- vua, gay loi "Data too long for column 'status'" that su khi Tasker bam "Bao da xong" (phat
-- hien 2026-10-07 luc test tay qua trinh duyet). CHECK constraint da duoc noi rong du cho cac
-- gia tri moi tu V55/V58, chi rieng do VARCHAR cot chua theo kip - cung loi/cung cach sua voi
-- V46 (task_applications.status, TIME_CHANGED_NEEDS_RECONFIRM dai 28 ky tu). Tach DROP/ADD
-- CHECK thanh cau rieng sau MODIFY COLUMN - xem ghi chu trong V46 (MariaDB am tham bo qua phan
-- ADD neu DROP/ADD cung ten constraint trong 1 cau lenh).
ALTER TABLE `booking_bookings`
  MODIFY COLUMN `status` VARCHAR(30) NOT NULL DEFAULT 'PENDING_ESCROW';

ALTER TABLE `booking_bookings`
  DROP CONSTRAINT `ck_booking_bookings_status`;

ALTER TABLE `booking_bookings`
  ADD CONSTRAINT `ck_booking_bookings_status`
    CHECK (`status` IN ('PENDING_ESCROW', 'CONFIRMED', 'MOVING', 'ARRIVED', 'WORKING',
      'AWAITING_CONFIRMATION', 'COMPLETED'));
