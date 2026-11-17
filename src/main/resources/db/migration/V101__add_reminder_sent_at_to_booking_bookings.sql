-- Nhac lich lam viec 20:00 (gio Viet Nam) toi hom truoc ngay hen cho ca Poster va Tasker (quyet dinh
-- nguoi dung 2026-11-04, xem docs/PROGRESS-BOOKING-MODULE.md va BookingReminderJob). reminder_sent_at
-- danh dau booking da duoc nhac cho gio hen HIEN TAI - chong gui trung khi job quet lai nhieu lan
-- trong cung buoi toi. NULL = chua nhac. Booking.updateScheduledAt() xoa ve NULL khi gio hen doi
-- (Dong y de xuat doi lich) de gio moi duoc nhac lai dung hom truoc.
ALTER TABLE `booking_bookings`
  ADD COLUMN `reminder_sent_at` DATETIME(3) NULL
    COMMENT 'Thoi diem da gui nhac lich cho gio hen hien tai, NULL neu chua nhac' AFTER `completed_at`,
  -- Phuc vu truy van quet cua BookingReminderJob: status = CONFIRMED + scheduled_at trong 1 ngay.
  ADD KEY `idx_booking_bookings_status_scheduled` (`status`, `scheduled_at`);
