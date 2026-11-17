INSERT INTO `admin_system_parameters` (`id`, `param_key`, `param_value`, `description`, `created_at`, `updated_at`)
VALUES
  (UNHEX(REPLACE('00000000-0000-4000-b000-000000000015', '-', '')), 'booking_cancellation_window_hours', '6',
    'So gio toi thieu con lai truoc scheduledAt de Poster duoc huy 1 booking dang CONFIRMED.', UTC_TIMESTAMP(3), UTC_TIMESTAMP(3));
