-- Gio trong ngay (gio Viet Nam, 0-23) gui nhac lich lam viec cho ngay hom sau - quyet dinh nguoi dung
-- 2026-11-04: nhac 1 lan duy nhat luc 20:00 toi hom truoc, khong nhac them sat gio (tranh thong bao
-- luc nua dem cho viec sang som). Doc tu tham so, khong hardcode trong Java
-- (.claude/rules/02-source-of-truth.md) - xem AdminFacade.getBookingReminderHourOfDay().
INSERT INTO `admin_system_parameters`
  (`id`, `param_key`, `param_value`, `description`, `created_at`, `updated_at`)
VALUES
  (UNHEX(REPLACE('00000000-0000-4000-b000-000000000010', '-', '')), 'booking_reminder_hour_of_day', '20',
   'Gio trong ngay (gio Viet Nam, 0-23) gui nhac lich lam viec cho cac viec hen ngay hom sau', UTC_TIMESTAMP(3), UTC_TIMESTAMP(3));
