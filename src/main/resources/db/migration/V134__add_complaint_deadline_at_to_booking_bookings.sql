-- Chot (snapshot) han khieu nai ngay luc booking COMPLETED, thay vi de ComplaintFacadeImpl tinh
-- lai tu tham so complaint_window_hours HIEN TAI moi lan Poster gui khieu nai (doi tham so sau khi
-- booking da hoan tat khong duoc anh huong nguoc lai han cua booking do - xem
-- design_handoff_system_parameters/README.md muc 2.3). Booking COMPLETED tu truoc khi co cot nay
-- duoc backfill bang 72h (gia tri mac dinh cu cua complaint_window_hours).
ALTER TABLE `booking_bookings`
  ADD COLUMN `complaint_deadline_at` DATETIME(3) NULL AFTER `completed_at`;

UPDATE `booking_bookings`
SET `complaint_deadline_at` = `completed_at` + INTERVAL 72 HOUR
WHERE `status` = 'COMPLETED' AND `completed_at` IS NOT NULL;
