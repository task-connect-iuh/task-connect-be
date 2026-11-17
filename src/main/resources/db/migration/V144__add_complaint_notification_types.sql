-- Them cot complaint_id + 4 loai thong bao khieu nai (COMPLAINT_FILED/COMPLAINT_PROPOSAL_RECEIVED/
-- COMPLAINT_PROPOSAL_REJECTED/COMPLAINT_VERDICT_GIVEN, 2026-11-17) vao notification_items - xem
-- Javadoc NotificationType.java va NotificationItem.complaintId. Khieu nai khong gan truc tiep voi
-- 1 task/don nao Poster/Tasker da biet qua taskId/applicationId nen can cot rieng de FE dieu huong
-- thang toi /khieu-nai/{complaintId}.
--
-- Nhan tien SUA LOI CU tuong tu V139 da gap: ck_notification_items_type tai day da ROI MAT nhieu
-- gia tri hop le tu V96/V98/V102/V114/V115/V118 (vd BOOKING_TASKER_MOVING, KYC_APPROVED,
-- CERTIFICATION_APPROVED, EXTRA_COST_SUBMITTED, BOOKING_SCHEDULE_REMINDER, TASK_OVERDUE*,
-- TASK_EXPIRED, TASK_URGENT_NEW, RESCHEDULE_PROPOSAL_EXPIRED) vi V139 va V142 ca 2 deu viet lai
-- CHECK constraint tu 1 danh sach cu hon, nham tuong V95 la lan sua cuoi. Insert cac loai nay tren
-- production se vi pham CHECK va nem loi (bi nuot im lang vi listener @Async) - danh sach duoi day
-- gom DAY DU moi gia tri dang co trong enum NotificationType, khong chi 4 gia tri moi.
-- Khong them FK sang complaint_complaints - Notification khong duoc FK xuyen module toi bang do
-- Complaint so huu (cung nguyen tac voi chat_message_id, xem V91).
ALTER TABLE `notification_items`
  ADD COLUMN `complaint_id` BINARY(16) NULL
    COMMENT 'khieu nai lien quan (4 loai COMPLAINT_*), de FE dieu huong /khieu-nai/{id} - NULL cho cac loai thong bao khac'
    AFTER `chat_message_id`;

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
      'RESCHEDULE_PROPOSAL_EXPIRED', 'BOOKING_CANCELLED_BY_POSTER', 'ESCROW_PAYMENT_EXPIRED',
      'TASK_INVITE_RECEIVED', 'TASK_INVITE_ACCEPTED', 'TASK_INVITE_DECLINED', 'TASK_INVITE_EXPIRED',
      'TASK_INVITE_REVOKED', 'BOOKING_TASKER_MOVING', 'BOOKING_TASKER_ARRIVED',
      'KYC_APPROVED', 'KYC_REJECTED', 'CERTIFICATION_APPROVED', 'CERTIFICATION_REJECTED',
      'EXTRA_COST_SUBMITTED', 'EXTRA_COST_REJECTED', 'BOOKING_SCHEDULE_REMINDER',
      'TASK_OVERDUE', 'TASK_OVERDUE_APPLICANT', 'TASK_EXPIRED', 'TASK_URGENT_NEW',
      'COMPLAINT_FILED', 'COMPLAINT_PROPOSAL_RECEIVED', 'COMPLAINT_PROPOSAL_REJECTED',
      'COMPLAINT_VERDICT_GIVEN'));
