INSERT INTO `admin_system_parameters` (`id`, `param_key`, `param_value`, `description`, `created_at`, `updated_at`)
VALUES
  (UNHEX(REPLACE('00000000-0000-4000-b000-000000000014', '-', '')), 'rework_deadline_default_days', '3',
    'So ngay mac dinh Tasker duoc lam lai khi 2 ben tu thoa thuan (khong qua Admin phan xu).', UTC_TIMESTAMP(3), UTC_TIMESTAMP(3));
