-- Them 4 loai thong bao moi vao notification_items (UC17): TASK_APPLICATION_REJECTED (Poster tu
-- choi thu cong 1 ung vien), TASK_APPLICATION_REJECTED_AUTO (Poster chon nguoi khac, cac don con
-- lai tu dong dong), TASK_REJECTED_BY_ADMIN (Admin tu choi ca cong viec - bao Poster),
-- TASK_APPLICATION_REJECTED_BY_ADMIN (cung su kien - bao tung Tasker con don active). Cung cach
-- V67/V69/V70 (DROP roi ADD lai CHECK constraint).
ALTER TABLE `notification_items`
  DROP CONSTRAINT `ck_notification_items_type`;
ALTER TABLE `notification_items`
  ADD CONSTRAINT `ck_notification_items_type`
    CHECK (`type` IN ('TASK_APPLICATION_CREATED', 'TASK_ASSIGNED', 'EXTRA_COST_APPROVED',
      'BOOKING_REPORTED_COMPLETED', 'BOOKING_COMPLETED', 'PAYMENT_RELEASED', 'REVIEW_INVITED',
      'REVIEW_RECEIVED', 'TASK_CLOSED', 'TASK_CANCELLED', 'PRICE_PROPOSAL_CREATED',
      'PRICE_PROPOSAL_ACCEPTED', 'PRICE_PROPOSAL_REJECTED', 'TASK_APPLICATION_WITHDRAWN',
      'TASK_TIME_CHANGED_NEEDS_RECONFIRM', 'TASK_TIME_RECONFIRMED', 'TASK_APPLICATION_REJECTED',
      'TASK_APPLICATION_REJECTED_AUTO', 'TASK_REJECTED_BY_ADMIN', 'TASK_APPLICATION_REJECTED_BY_ADMIN'));
