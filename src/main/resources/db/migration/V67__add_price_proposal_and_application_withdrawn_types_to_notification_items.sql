-- Them 4 loai thong bao moi vao notification_items (UC17): gui/dong y/tu choi de xuat gia
-- (ChatService.createPriceProposal()/acceptPriceProposal()/rejectPriceProposal()) va Tasker rut
-- ung tuyen (TaskApplicationService.withdraw()) - truoc migration nay 4 hanh dong tren khong bao
-- cho ben lien quan ngoai SYSTEM message trong khung chat. Cung cach V64 da lam khi them
-- WITHDRAWN vao chat_messages.proposal_status (DROP roi ADD lai CHECK constraint).
ALTER TABLE `notification_items`
  DROP CONSTRAINT `ck_notification_items_type`;
ALTER TABLE `notification_items`
  ADD CONSTRAINT `ck_notification_items_type`
    CHECK (`type` IN ('TASK_APPLICATION_CREATED', 'TASK_ASSIGNED', 'EXTRA_COST_APPROVED',
      'BOOKING_REPORTED_COMPLETED', 'BOOKING_COMPLETED', 'PAYMENT_RELEASED', 'REVIEW_INVITED',
      'REVIEW_RECEIVED', 'TASK_CLOSED', 'TASK_CANCELLED', 'PRICE_PROPOSAL_CREATED',
      'PRICE_PROPOSAL_ACCEPTED', 'PRICE_PROPOSAL_REJECTED', 'TASK_APPLICATION_WITHDRAWN'));
