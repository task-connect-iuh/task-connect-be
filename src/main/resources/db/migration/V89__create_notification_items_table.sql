-- Module Notification (UC17) - trung tam thong bao trong app, tien to `notification_` theo
-- .claude/rules/00-architecture.md. Truoc migration nay module Notification chi gui email
-- (khong luu gi vao DB) - day la bang dau tien cua module.

CREATE TABLE `notification_items` (
  `id` BINARY(16) NOT NULL,
  `recipient_account_id` BINARY(16) NOT NULL COMMENT 'ai nhan thong bao nay',
  `type` VARCHAR(40) NOT NULL,
  `title` VARCHAR(255) NOT NULL COMMENT 'dung san bang tieng Viet luc ghi, khong render lai luc doc',
  `body` VARCHAR(500) NOT NULL,
  `task_id` BINARY(16) NULL COMMENT 'de nut "Ve viec ..." dieu huong dung man hinh, co the rong neu loai thong bao khong gan voi 1 task cu the',
  `application_id` BINARY(16) NULL,
  `is_money_related` TINYINT(1) NOT NULL DEFAULT 0 COMMENT 'quyet dinh to vang o FE, rule 20-design-system.md',
  `read_at` DATETIME(3) NULL COMMENT 'NULL = chua doc',
  `created_at` DATETIME(3) NOT NULL,
  PRIMARY KEY (`id`),
  CONSTRAINT `ck_notification_items_type`
    CHECK (`type` IN ('TASK_APPLICATION_CREATED', 'TASK_ASSIGNED', 'EXTRA_COST_APPROVED',
      'BOOKING_REPORTED_COMPLETED', 'BOOKING_COMPLETED', 'PAYMENT_RELEASED', 'REVIEW_INVITED',
      'REVIEW_RECEIVED', 'TASK_CLOSED', 'TASK_CANCELLED')),
  CONSTRAINT `fk_notification_items_recipient`
    FOREIGN KEY (`recipient_account_id`) REFERENCES `auth_accounts` (`id`),
  CONSTRAINT `fk_notification_items_task`
    FOREIGN KEY (`task_id`) REFERENCES `task_tasks` (`id`),
  CONSTRAINT `fk_notification_items_application`
    FOREIGN KEY (`application_id`) REFERENCES `task_applications` (`id`),
  KEY `idx_notification_items_recipient_created` (`recipient_account_id`, `created_at`),
  KEY `idx_notification_items_recipient_unread` (`recipient_account_id`, `read_at`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci
  COMMENT='Trung tam thong bao ben vung (UC17) - khac voi push realtime cua Chat, phu cac truong hop nguoi dung khong dang mo dung man hinh luc su kien xay ra';
