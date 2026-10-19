-- Tach WITHDRAWN khoi REJECTED cho chat_messages.proposal_status (quyet dinh nguoi dung
-- 2026-10-12) - truoc day ChatMessage.markProposalRejected() dung chung 1 gia tri REJECTED cho
-- ca "bi doi phuong Tu choi" lan "chinh nguoi tao Thu hoi", khien man "Lich su gia" (Tasker)
-- hien sai thanh "Nguoi dang tu choi" khi thuc ra la chinh Tasker tu thu hoi de xuat cua minh.
-- Du lieu REJECTED cu (truoc migration nay) giu nguyen - khong the phan biet nguoc, chi ap dung
-- dung cho cac luot Thu hoi/Tu choi moi tu day.
ALTER TABLE `chat_messages`
  DROP CONSTRAINT `ck_chat_messages_proposal_status`;
ALTER TABLE `chat_messages`
  ADD CONSTRAINT `ck_chat_messages_proposal_status`
    CHECK (`proposal_status` IN ('PROPOSED', 'ACCEPTED', 'REJECTED', 'WITHDRAWN'));
