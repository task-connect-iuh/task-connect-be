-- Gioi han so Tasker nhan thong bao cho 1 viec gap (quyet dinh nguoi dung 2026-11-15: loc them theo ban kinh + lich ranh,
-- gioi han 50 nguoi gan nhat). Doc tu tham so, khong hardcode trong Java (.claude/rules/02-source-of-truth.md) -
-- xem AdminFacade.getTaskUrgentMaxRecipients(). Tach migration rieng (khong sua V115) de khong lam hong checksum neu V115 da duoc ap dung.
INSERT INTO `admin_system_parameters`
  (`id`, `param_key`, `param_value`, `description`, `created_at`, `updated_at`)
VALUES
  (UNHEX(REPLACE('00000000-0000-4000-b000-000000000016', '-', '')), 'task_urgent_max_recipients', '50',
   'So Tasker toi da nhan thong bao cho 1 viec gap (chon theo khoang cach tang dan sau khi loc ban kinh, lich ranh, trung gio)', UTC_TIMESTAMP(3), UTC_TIMESTAMP(3));
