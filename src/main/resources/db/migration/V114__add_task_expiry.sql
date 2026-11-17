-- Viec OPEN qua gio hen ma chua giao thi tu het han (quyet dinh nguoi dung 2026-11-13):
--  * Them trang thai EXPIRED cho task_tasks (DROP roi ADD lai CHECK, cung cach V73/V102) va 2 cot moc:
--    overdue_notified_at (da bao "qua gio hen" cho Poster/ung vien chua, reset khi Poster doi gio) va
--    expired_at (luc tu dong het han).
--  * Them 3 loai thong bao TASK_OVERDUE (Poster), TASK_OVERDUE_APPLICANT (Tasker dang cho), TASK_EXPIRED
--    (ca hai ben) vao CHECK cua notification_items.
--  * Seed 2 tham so he thong (khong hardcode trong Java, .claude/rules/02-source-of-truth.md):
--    task_min_lead_minutes = 180 (gio hen phai cach luc dang/sua gio/chon Tasker it nhat 3 gio; chi ap dung
--    khi viec con OPEN, viec da ASSIGNED giu nguyen), task_expiry_grace_hours = 24 (an han ke tu gio hen
--    cho viec da co ung vien dang cho; viec chua co ai thi het han ngay khi qua gio).
ALTER TABLE `task_tasks`
  DROP CONSTRAINT `ck_task_tasks_status`;
ALTER TABLE `task_tasks`
  ADD CONSTRAINT `ck_task_tasks_status`
    CHECK (`status` IN ('PENDING_REVIEW', 'OPEN', 'ASSIGNED', 'COMPLETED', 'CLOSED', 'CANCELLED', 'REJECTED', 'EXPIRED'));
ALTER TABLE `task_tasks`
  ADD COLUMN `overdue_notified_at` TIMESTAMP(3) NULL AFTER `cancel_reason`,
  ADD COLUMN `expired_at` TIMESTAMP(3) NULL AFTER `overdue_notified_at`;

ALTER TABLE `notification_items`
  DROP CONSTRAINT `ck_notification_items_type`;
ALTER TABLE `notification_items`
  ADD CONSTRAINT `ck_notification_items_type`
    CHECK (`type` IN ('TASK_APPLICATION_CREATED', 'TASK_ASSIGNED', 'EXTRA_COST_APPROVED',
      'BOOKING_REPORTED_COMPLETED', 'BOOKING_COMPLETED', 'PAYMENT_RELEASED', 'REVIEW_INVITED',
      'REVIEW_RECEIVED', 'TASK_CLOSED', 'TASK_CANCELLED', 'PRICE_PROPOSAL_CREATED',
      'PRICE_PROPOSAL_ACCEPTED', 'PRICE_PROPOSAL_REJECTED', 'TASK_APPLICATION_WITHDRAWN',
      'TASK_TIME_CHANGED_NEEDS_RECONFIRM', 'TASK_TIME_RECONFIRMED', 'TASK_APPLICATION_REJECTED',
      'TASK_APPLICATION_REJECTED_AUTO', 'TASK_REJECTED_BY_ADMIN', 'TASK_APPLICATION_REJECTED_BY_ADMIN',
      'RESCHEDULE_PROPOSAL_CREATED', 'RESCHEDULE_PROPOSAL_ACCEPTED', 'RESCHEDULE_PROPOSAL_REJECTED',
      'BOOKING_TASKER_MOVING', 'BOOKING_TASKER_ARRIVED',
      'KYC_APPROVED', 'KYC_REJECTED', 'CERTIFICATION_APPROVED', 'CERTIFICATION_REJECTED',
      'TASKER_INVITE_RECEIVED', 'TASKER_INVITE_ACCEPTED', 'TASKER_INVITE_DECLINED',
      'EXTRA_COST_SUBMITTED', 'EXTRA_COST_REJECTED',
      'BOOKING_SCHEDULE_REMINDER',
      'TASK_OVERDUE', 'TASK_OVERDUE_APPLICANT', 'TASK_EXPIRED'));

INSERT INTO `admin_system_parameters`
  (`id`, `param_key`, `param_value`, `description`, `created_at`, `updated_at`)
VALUES
  (UNHEX(REPLACE('00000000-0000-4000-b000-000000000013', '-', '')), 'task_min_lead_minutes', '180',
   'Khoang cach toi thieu (phut) tu luc dang viec / sua gio hen / chon Tasker den gio hen cua viec con OPEN', UTC_TIMESTAMP(3), UTC_TIMESTAMP(3)),
  (UNHEX(REPLACE('00000000-0000-4000-b000-000000000014', '-', '')), 'task_expiry_grace_hours', '24',
   'So gio an han ke tu gio hen cho viec OPEN da co ung vien dang cho truoc khi tu dong het han (EXPIRED)', UTC_TIMESTAMP(3), UTC_TIMESTAMP(3));
