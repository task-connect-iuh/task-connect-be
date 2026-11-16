-- Vai tro cua nguoi nhan (Poster/Tasker) trong giao dich ma thong bao noi toi. 1 tai khoan co the vua
-- la Poster vua la Tasker; truoc migration nay FE phai doan vai tro tu type (va goi them API cho cac
-- loai gui ca 2 phia) - thieu sot o buoc doan lam bam thong bao cua Poster tu giao dien Tasker bi
-- RoleGuard chan. Cot nay cho FE dan nhan "Dang viec"/"Nhan viec", loc theo vai tro va doi activeRole
-- dung truoc khi dieu huong. NULL = khong xac dinh duoc (task/don khong con).

ALTER TABLE `notification_items`
  ADD COLUMN `recipient_role` VARCHAR(10) NULL
    COMMENT 'POSTER | TASKER - vai tro cua nguoi nhan trong giao dich, NULL neu khong xac dinh duoc' AFTER `type`,
  ADD CONSTRAINT `ck_notification_items_recipient_role`
    CHECK (`recipient_role` IS NULL OR `recipient_role` IN ('POSTER', 'TASKER')),
  ADD KEY `idx_notification_items_recipient_role_created` (`recipient_account_id`, `recipient_role`, `created_at`);

-- Backfill dong cu. Loai luon gui cho Poster (khop RecipientRoleResolver.POSTER_TYPES).
UPDATE `notification_items` SET `recipient_role` = 'POSTER'
WHERE `type` IN ('TASK_APPLICATION_CREATED', 'BOOKING_REPORTED_COMPLETED', 'TASK_APPLICATION_WITHDRAWN',
  'TASK_TIME_RECONFIRMED', 'TASK_REJECTED_BY_ADMIN', 'BOOKING_TASKER_MOVING', 'BOOKING_TASKER_ARRIVED',
  'TASKER_INVITE_ACCEPTED', 'TASKER_INVITE_DECLINED', 'EXTRA_COST_SUBMITTED');

-- Loai luon gui cho Tasker (khop RecipientRoleResolver.TASKER_TYPES).
UPDATE `notification_items` SET `recipient_role` = 'TASKER'
WHERE `type` IN ('TASK_ASSIGNED', 'EXTRA_COST_APPROVED', 'BOOKING_COMPLETED', 'PAYMENT_RELEASED',
  'TASK_CANCELLED', 'TASK_TIME_CHANGED_NEEDS_RECONFIRM', 'TASK_APPLICATION_REJECTED',
  'TASK_APPLICATION_REJECTED_AUTO', 'TASK_APPLICATION_REJECTED_BY_ADMIN', 'KYC_APPROVED', 'KYC_REJECTED',
  'CERTIFICATION_APPROVED', 'CERTIFICATION_REJECTED', 'TASKER_INVITE_RECEIVED', 'EXTRA_COST_REJECTED');

-- Loai gui ca 2 phia, co task_id: nguoi nhan la chu task thi POSTER, nguoc lai TASKER.
UPDATE `notification_items` n
  JOIN `task_tasks` t ON t.`id` = n.`task_id`
SET n.`recipient_role` = IF(t.`poster_id` = n.`recipient_account_id`, 'POSTER', 'TASKER')
WHERE n.`recipient_role` IS NULL;

-- Loai gui ca 2 phia khong kem task_id (REVIEW_RECEIVED): suy task qua don ung tuyen.
UPDATE `notification_items` n
  JOIN `task_applications` a ON a.`id` = n.`application_id`
  JOIN `task_tasks` t ON t.`id` = a.`task_id`
SET n.`recipient_role` = IF(t.`poster_id` = n.`recipient_account_id`, 'POSTER', 'TASKER')
WHERE n.`recipient_role` IS NULL AND n.`task_id` IS NULL;
