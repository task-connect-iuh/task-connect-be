-- Them 1 loai thong bao moi vao notification_items (UC17): don PENDING chuyen
-- TIME_CHANGED_NEEDS_RECONFIRM vi Poster doi "Thoi gian mong muon" (TaskService.updateTask(),
-- UC07 Tier 3) - truoc migration nay hanh dong nay khong bao cho Tasker ngoai SYSTEM message
-- trong khung chat. Cung cach V67 da lam (DROP roi ADD lai CHECK constraint).
ALTER TABLE `notification_items`
  DROP CONSTRAINT `ck_notification_items_type`;
ALTER TABLE `notification_items`
  ADD CONSTRAINT `ck_notification_items_type`
    CHECK (`type` IN ('TASK_APPLICATION_CREATED', 'TASK_ASSIGNED', 'EXTRA_COST_APPROVED',
      'BOOKING_REPORTED_COMPLETED', 'BOOKING_COMPLETED', 'PAYMENT_RELEASED', 'REVIEW_INVITED',
      'REVIEW_RECEIVED', 'TASK_CLOSED', 'TASK_CANCELLED', 'PRICE_PROPOSAL_CREATED',
      'PRICE_PROPOSAL_ACCEPTED', 'PRICE_PROPOSAL_REJECTED', 'TASK_APPLICATION_WITHDRAWN',
      'TASK_TIME_CHANGED_NEEDS_RECONFIRM'));
