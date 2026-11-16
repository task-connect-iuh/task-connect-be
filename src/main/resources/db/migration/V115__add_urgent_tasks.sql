-- Viec gap (quyet dinh nguoi dung 2026-11-15):
--  * task_tasks.is_urgent: co "viec gap" TU SUY RA tu gio hen luc dang/sua gio (cung ngay Viet Nam voi luc dang,
--    hoac cach luc dang khong qua task_urgent_window_hours), KHONG co cong tac cho Poster. Chi gan nhan + goi
--    y/thong bao cho Tasker bat "Nhan viec gap", phi y nhu viec thuong; viec gap qua gio hen het han ngay, khong an han.
--  * user_profiles.accepting_new_jobs (mac dinh 1 = giu nguyen hanh vi cu): tat thi Tasker khong xuat hien trong goi y
--    Tasker cho Poster va khong nhan thong bao viec gap. user_profiles.accepts_urgent_jobs (mac dinh 0): Tasker chu
--    dong bat de nhan thong bao viec gap; CHECK bao dam chi bat duoc khi accepting_new_jobs = 1.
--  * Them loai thong bao TASK_URGENT_NEW (DROP roi ADD lai CHECK, cung cach V114/V102).
--  * Seed tham so task_urgent_window_hours = 6 (khong hardcode trong Java, .claude/rules/02-source-of-truth.md).
ALTER TABLE `task_tasks`
  ADD COLUMN `is_urgent` TINYINT(1) NOT NULL DEFAULT 0 AFTER `scheduled_at`;

ALTER TABLE `user_profiles`
  ADD COLUMN `accepting_new_jobs` TINYINT(1) NOT NULL DEFAULT 1 AFTER `availability_mode`,
  ADD COLUMN `accepts_urgent_jobs` TINYINT(1) NOT NULL DEFAULT 0 AFTER `accepting_new_jobs`,
  ADD CONSTRAINT `ck_user_profiles_urgent_requires_accepting`
    CHECK (`accepts_urgent_jobs` = 0 OR `accepting_new_jobs` = 1);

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
      'TASK_OVERDUE', 'TASK_OVERDUE_APPLICANT', 'TASK_EXPIRED',
      'TASK_URGENT_NEW'));

INSERT INTO `admin_system_parameters`
  (`id`, `param_key`, `param_value`, `description`, `created_at`, `updated_at`)
VALUES
  (UNHEX(REPLACE('00000000-0000-4000-b000-000000000015', '-', '')), 'task_urgent_window_hours', '6',
   'Viec co gio hen cach luc dang khong qua so gio nay (hoac trong cung ngay Viet Nam) duoc coi la viec gap', UTC_TIMESTAMP(3), UTC_TIMESTAMP(3));
