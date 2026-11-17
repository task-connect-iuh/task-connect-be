-- Cua so danh gia 14 ngay ke tu luc booking COMPLETED (quyet dinh nguoi dung 2026-11-09, thay cho dac ta
-- cu "14 ngay ke tu khi ben dau tien gui" - cach cu khong phu duoc truong hop KHONG AI danh gia, xem
-- docs/PROGRESS-REVIEW-MODULE.md va ReviewWindowExpiryJob). Het cua so: cong khai cac danh gia da gui, dong
-- kenh chat, dong Task (COMPLETED -> CLOSED) va khong cho gui danh gia nua.
--
-- review_window_closed_at danh dau booking da "chot" cua so danh gia (da dong Task) - dung cho 2 viec:
--   1. ReviewWindowExpiryJob chi quet booking chua chot, khong quet lai vo han booking cu.
--   2. Chong dong Task / gui thong bao TASK_CLOSED 2 lan (ca nhanh "ca hai da danh gia" lan nhanh het han
--      deu chot qua BookingFacade.closeTaskAfterReviews()).
-- NULL = chua chot.
ALTER TABLE `booking_bookings`
  ADD COLUMN `review_window_closed_at` DATETIME(3) NULL
    COMMENT 'Thoi diem chot cua so danh gia (da dong Task), NULL neu chua chot' AFTER `reminder_sent_at`,
  -- Phuc vu truy van quet cua ReviewWindowExpiryJob: status = COMPLETED, chua chot, completed_at < moc het han.
  ADD KEY `idx_booking_bookings_review_window` (`status`, `review_window_closed_at`, `completed_at`);

-- Task da CLOSED tu truoc (nhanh "ca hai da danh gia", 2026-10-14) coi nhu da chot, lay luc Task dong lam moc.
UPDATE `booking_bookings` b
  JOIN `task_tasks` t ON t.`id` = b.`task_id`
  SET b.`review_window_closed_at` = t.`updated_at`
  WHERE t.`status` = 'CLOSED';

-- So ngay cua so danh gia. Doc tu tham so, khong hardcode trong Java
-- (.claude/rules/02-source-of-truth.md) - xem AdminFacade.getReviewWindowDays().
INSERT INTO `admin_system_parameters`
  (`id`, `param_key`, `param_value`, `description`, `created_at`, `updated_at`)
VALUES
  (UNHEX(REPLACE('00000000-0000-4000-b000-000000000012', '-', '')), 'review_window_days', '14',
   'So ngay ke tu luc cong viec hoan tat de hai ben gui danh gia; het han thi dong chat, dong cong viec va cong khai danh gia da gui', UTC_TIMESTAMP(3), UTC_TIMESTAMP(3));
