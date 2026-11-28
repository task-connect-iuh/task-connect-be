-- Tu dong xac nhan hoan tat booking sau N gio neu Poster khong phan hoi (quyet dinh nguoi dung
-- 2026-11-28 - DAO NGUOC quyet dinh "khong timeout" 2026-10-05, xem Javadoc BookingStatus).
-- awaiting_confirmation_at = thoi diem Tasker bam "Bao da xong" (Booking.reportCompleted()), dung
-- lam moc tinh han tu dong xac nhan VA tinh "thoi gian giai ngan trung binh" cua Poster. Booking
-- COMPLETED/CANCELLED tu truoc cot nay KHONG duoc backfill (khong biet chinh xac luc bao xong) -
-- BookingAutoConfirmJob chi xet booking co awaiting_confirmation_at khac NULL nen an toan.
-- auto_confirmed = true khi he thong tu xac nhan thay Poster (thay vi Poster tu bam) - dung tinh
-- "thanh toan dung han" cua PosterPerformance.onTimePayoutRatePercent (chi tinh la dung han khi
-- Poster TU xac nhan truoc khi he thong tu dong chuyen, yeu cau nguoi dung).
ALTER TABLE `booking_bookings`
  ADD COLUMN `awaiting_confirmation_at` DATETIME(3) NULL AFTER `arrived_at`,
  ADD COLUMN `auto_confirmed` TINYINT(1) NOT NULL DEFAULT 0 AFTER `completed_at`;

INSERT INTO `admin_system_parameters` (`id`, `param_key`, `param_value`, `description`, `created_at`, `updated_at`)
VALUES
  (UNHEX(REPLACE('00000000-0000-4000-b000-000000000027', '-', '')), 'booking_auto_confirm_window_hours', '6',
    'So gio toi da cho Poster xac nhan hoan tat sau khi Tasker bao xong, qua han he thong tu dong xac nhan thay.', UTC_TIMESTAMP(3), UTC_TIMESTAMP(3));
