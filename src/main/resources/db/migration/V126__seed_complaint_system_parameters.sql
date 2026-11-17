INSERT INTO `admin_system_parameters` (`id`, `param_key`, `param_value`, `description`, `created_at`, `updated_at`)
VALUES
  (UNHEX(REPLACE('00000000-0000-4000-b000-000000000010', '-', '')), 'complaint_window_hours', '72',
    'So gio Poster duoc mo khieu nai sau khi xac nhan hoan tat booking.', UTC_TIMESTAMP(3), UTC_TIMESTAMP(3)),
  (UNHEX(REPLACE('00000000-0000-4000-b000-000000000011', '-', '')), 'complaint_negotiation_hours', '48',
    'So gio thuong luong truoc khi tu dong chuyen sang phan xu Admin.', UTC_TIMESTAMP(3), UTC_TIMESTAMP(3)),
  (UNHEX(REPLACE('00000000-0000-4000-b000-000000000012', '-', '')), 'complaint_arbitration_sla_hours', '24',
    'SLA Admin phai phan xu sau khi khieu nai chuyen ARBITRATION (khong tu dong hanh dong).', UTC_TIMESTAMP(3), UTC_TIMESTAMP(3)),
  (UNHEX(REPLACE('00000000-0000-4000-b000-000000000013', '-', '')), 'refund_obligation_payment_deadline_days', '3',
    'So ngay Tasker phai thanh toan phan hoan tien (92%) qua PayOS.', UTC_TIMESTAMP(3), UTC_TIMESTAMP(3));
