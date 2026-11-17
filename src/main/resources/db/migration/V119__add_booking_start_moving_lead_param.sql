-- Moc mo khoa nut "Bat dau di chuyen" (quyet dinh nguoi dung 2026-11-16): Tasker chi bam duoc khi con toi da so phut nay
-- toi gio hen hien tai (qua gio hen van bam duoc); sau khi duoc chon, Tasker van duoc xem truoc tuyen duong bat ky luc nao.
-- Gia tri mac dinh 180 khop task_min_lead_minutes (V114) va booking_conflict_window_minutes (V104). Doc tu tham so,
-- khong hardcode trong Java (.claude/rules/02-source-of-truth.md) - xem AdminFacade.getBookingStartMovingLeadMinutes().
INSERT INTO `admin_system_parameters`
  (`id`, `param_key`, `param_value`, `description`, `created_at`, `updated_at`)
VALUES
  (UNHEX(REPLACE('00000000-0000-4000-b000-000000000018', '-', '')), 'booking_start_moving_lead_minutes', '180',
   'Tasker chi bam duoc "Bat dau di chuyen" khi con toi da so phut nay toi gio hen (qua gio hen van bam duoc)', UTC_TIMESTAMP(3), UTC_TIMESTAMP(3));
