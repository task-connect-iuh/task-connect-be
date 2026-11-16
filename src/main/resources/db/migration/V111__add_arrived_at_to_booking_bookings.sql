-- Luu thoi diem Tasker bam "Toi da den noi" (yeu cau nguoi dung 2026-11-10) de tinh "% dung gio" tren ho so cong khai
-- cua Tasker: dung gio = arrived_at <= scheduled_at (den dung hoac truoc gio hen). Truoc V111 booking chi doi trang thai
-- sang ARRIVED chu khong ghi thoi diem, nen cac booking cu de NULL va khong duoc tinh vao % dung gio (chi tinh tu viec
-- moi). Xem BookingFacade.getTaskerPerformance().
ALTER TABLE `booking_bookings`
  ADD COLUMN `arrived_at` DATETIME(3) NULL COMMENT 'Thoi diem Tasker bam "Toi da den noi"; NULL voi booking truoc V111';
