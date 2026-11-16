-- Cua so trung gio giua 2 viec cua cung 1 Tasker (phut) - quyet dinh nguoi dung 2026-11-05: Tasker
-- da duoc chon cho viec hen luc T thi khong the duoc Poster khac chon cho viec co gio hen cach T
-- it hon 180 phut (ca truoc lan sau T). Tinh xap xi thoi gian lam + di chuyen vi task chua co truong
-- "thoi luong du kien". Doc tu tham so, khong hardcode trong Java
-- (.claude/rules/02-source-of-truth.md) - xem AdminFacade.getBookingConflictWindowMinutes().
INSERT INTO `admin_system_parameters`
  (`id`, `param_key`, `param_value`, `description`, `created_at`, `updated_at`)
VALUES
  (UNHEX(REPLACE('00000000-0000-4000-b000-000000000011', '-', '')), 'booking_conflict_window_minutes', '180',
   'Khoang cach toi thieu (phut) giua gio hen cua 2 viec cung mot Tasker; nho hon muc nay duoc coi la trung gio', UTC_TIMESTAMP(3), UTC_TIMESTAMP(3));
