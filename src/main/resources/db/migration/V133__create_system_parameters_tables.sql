-- Man "Tham so he thong" cho Admin (xem design_handoff_system_parameters/README.md).
-- Bang rieng co min/max/default/version/lich su - thay cho 6 key dang nam trong
-- admin_system_parameters (key-value don gian, khong co validate/version/history).
-- complaint_arbitration_sla_hours CO Y KHONG dua vao day (chua co job enforce).

CREATE TABLE `system_parameters` (
  `param_key`      VARCHAR(64)    NOT NULL,
  `value_decimal`  DECIMAL(10,4)  NOT NULL,
  `default_value`  DECIMAL(10,4)  NOT NULL,
  `min_value`      DECIMAL(10,4)  NOT NULL,
  `max_value`      DECIMAL(10,4)  NOT NULL,
  `value_type`     VARCHAR(16)    NOT NULL COMMENT 'RATE | HOURS | DAYS',
  `version`        BIGINT         NOT NULL DEFAULT 0,
  `updated_at`     DATETIME(3)    NOT NULL,
  `updated_by`     BINARY(16)     NULL COMMENT 'accountId admin; NULL = seed',
  PRIMARY KEY (`param_key`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci
  COMMENT='Tham so nghiep vu Admin chinh duoc qua man rieng - xem design_handoff_system_parameters/README.md';

CREATE TABLE `system_parameter_changes` (
  `id`          BINARY(16)     NOT NULL,
  `param_key`   VARCHAR(64)    NOT NULL,
  `old_value`   DECIMAL(10,4)  NULL COMMENT 'NULL = gia tri khoi tao',
  `new_value`   DECIMAL(10,4)  NOT NULL,
  `reason`      VARCHAR(500)   NOT NULL,
  `changed_by`  BINARY(16)     NULL,
  `changed_at`  DATETIME(3)    NOT NULL,
  PRIMARY KEY (`id`),
  KEY `idx_spc_key_time` (`param_key`, `changed_at` DESC),
  CONSTRAINT `fk_spc_param_key` FOREIGN KEY (`param_key`) REFERENCES `system_parameters` (`param_key`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci
  COMMENT='Lich su thay doi tung tham so - hien cho Admin trong man chi tiet';

-- Seed 6 tham so voi gia tri dang chay thuc te (lay tu admin_system_parameters hien co).
INSERT INTO `system_parameters`
  (`param_key`, `value_decimal`, `default_value`, `min_value`, `max_value`, `value_type`, `version`, `updated_at`, `updated_by`)
VALUES
  ('platform_fee_rate', 0.08, 0.08, 0.01, 0.15, 'RATE', 0, UTC_TIMESTAMP(3), NULL),
  ('complaint_window_hours', 72, 72, 24, 336, 'HOURS', 0, UTC_TIMESTAMP(3), NULL),
  ('complaint_negotiation_hours', 48, 48, 12, 120, 'HOURS', 0, UTC_TIMESTAMP(3), NULL),
  ('refund_obligation_payment_deadline_days', 3, 3, 1, 14, 'DAYS', 0, UTC_TIMESTAMP(3), NULL),
  ('booking_cancellation_window_hours', 6, 6, 1, 72, 'HOURS', 0, UTC_TIMESTAMP(3), NULL),
  ('rework_deadline_default_days', 3, 3, 1, 14, 'DAYS', 0, UTC_TIMESTAMP(3), NULL);

INSERT INTO `system_parameter_changes`
  (`id`, `param_key`, `old_value`, `new_value`, `reason`, `changed_by`, `changed_at`)
VALUES
  (UNHEX(REPLACE('00000000-0000-4000-b000-000000000020', '-', '')), 'platform_fee_rate', NULL, 0.08,
    'Giá trị khởi tạo khi triển khai.', NULL, UTC_TIMESTAMP(3)),
  (UNHEX(REPLACE('00000000-0000-4000-b000-000000000021', '-', '')), 'complaint_window_hours', NULL, 72,
    'Giá trị khởi tạo khi triển khai.', NULL, UTC_TIMESTAMP(3)),
  (UNHEX(REPLACE('00000000-0000-4000-b000-000000000022', '-', '')), 'complaint_negotiation_hours', NULL, 48,
    'Giá trị khởi tạo khi triển khai.', NULL, UTC_TIMESTAMP(3)),
  (UNHEX(REPLACE('00000000-0000-4000-b000-000000000023', '-', '')), 'refund_obligation_payment_deadline_days', NULL, 3,
    'Giá trị khởi tạo khi triển khai.', NULL, UTC_TIMESTAMP(3)),
  (UNHEX(REPLACE('00000000-0000-4000-b000-000000000024', '-', '')), 'booking_cancellation_window_hours', NULL, 6,
    'Giá trị khởi tạo khi triển khai.', NULL, UTC_TIMESTAMP(3)),
  (UNHEX(REPLACE('00000000-0000-4000-b000-000000000025', '-', '')), 'rework_deadline_default_days', NULL, 3,
    'Giá trị khởi tạo khi triển khai.', NULL, UTC_TIMESTAMP(3));

-- 6 key nay tu nay doc qua system_parameters (co version/lich su) - xoa khoi
-- admin_system_parameters de chi con 1 nguon su that cho moi key.
DELETE FROM `admin_system_parameters` WHERE `param_key` IN (
  'platform_fee_rate',
  'complaint_window_hours',
  'complaint_negotiation_hours',
  'refund_obligation_payment_deadline_days',
  'booking_cancellation_window_hours',
  'rework_deadline_default_days'
);
