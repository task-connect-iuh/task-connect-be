-- Them 1 loai thong bao moi vao notification_items (UC17): Tasker vua xac nhan lai van nhan
-- viec sau khi Poster doi "Thoi gian mong muon" (TaskApplicationService.reconfirmAfterTimeChange(),
-- UC07 Tier 3) - bao cho Poster, doi xung voi TASK_TIME_CHANGED_NEEDS_RECONFIRM da them o V69.
-- Cung cach V67/V69 (DROP roi ADD lai CHECK constraint).
ALTER TABLE `notification_items`
  DROP CONSTRAINT `ck_notification_items_type`;
ALTER TABLE `notification_items`
  ADD CONSTRAINT `ck_notification_items_type`
    CHECK (`type` IN ('TASK_APPLICATION_CREATED', 'TASK_ASSIGNED', 'EXTRA_COST_APPROVED',
      'BOOKING_REPORTED_COMPLETED', 'BOOKING_COMPLETED', 'PAYMENT_RELEASED', 'REVIEW_INVITED',
      'REVIEW_RECEIVED', 'TASK_CLOSED', 'TASK_CANCELLED', 'PRICE_PROPOSAL_CREATED',
      'PRICE_PROPOSAL_ACCEPTED', 'PRICE_PROPOSAL_REJECTED', 'TASK_APPLICATION_WITHDRAWN',
      'TASK_TIME_CHANGED_NEEDS_RECONFIRM', 'TASK_TIME_RECONFIRMED'));
