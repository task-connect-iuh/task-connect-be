-- Nguong thoi gian Poster phai thanh toan qua PayOS truoc khi escrow PENDING tu chuyen FAILED
-- (xem docs/PROGRESS-PAYMENT-MODULE.md dot moi) - doc tu tham so, khong hardcode trong Java
-- (.claude/rules/02-source-of-truth.md). Chua co job nao doc tham so nay (dot sau, se dung khi
-- holdInitial() thuc su phat sinh phien PayOS).
INSERT INTO `admin_system_parameters`
  (`id`, `param_key`, `param_value`, `description`, `created_at`, `updated_at`)
VALUES
  (UNHEX(REPLACE('00000000-0000-4000-b000-00000000000f', '-', '')), 'escrow_payment_timeout_minutes', '15',
   'So phut toi da cho Poster thanh toan escrow qua PayOS truoc khi tu huy (chuyen FAILED)', UTC_TIMESTAMP(3), UTC_TIMESTAMP(3));
