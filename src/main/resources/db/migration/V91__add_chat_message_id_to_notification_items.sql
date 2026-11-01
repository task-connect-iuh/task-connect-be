-- Them cot luu id tin nhan chat (chat_messages.id) lien quan truc tiep toi 1 thong bao de xuat
-- gia (PRICE_PROPOSAL_CREATED/ACCEPTED/REJECTED) - FE dung de cuon thang toi dung PriceProposalCard
-- trong khung chat khi bam vao thong bao, thay vi chi mo dung hoi thoai roi bat nguoi dung tu tim.
-- NULL cho ca 11 loai thong bao khac (khong gan voi 1 tin nhan cu the nao). Khong them FK sang
-- chat_messages - Notification khong duoc FK xuyen module toi bang do Chat so huu.
ALTER TABLE `notification_items`
  ADD COLUMN `chat_message_id` BINARY(16) NULL
    COMMENT 'tin nhan PRICE_PROPOSAL lien quan, de FE cuon toi dung card - NULL cho cac loai thong bao khac'
    AFTER `application_id`;
