-- SYSTEM message chi danh cho 1 ben (vd "Ban can tu nop phi nen tang..." chi Tasker thay): NULL = ca hai ben
-- cung thay (hanh vi cu, giu nguyen cho moi dong da co), co gia tri = chi tai khoan do thay (loc o
-- ChatService khi liet ke tin nhan/preview Inbox va chi push realtime cho dung tai khoan nay).
ALTER TABLE `chat_messages`
  ADD COLUMN `visible_to_account_id` BINARY(16) NULL
    COMMENT 'NULL = ca hai ben thay; co gia tri = chi tai khoan nay thay (SYSTEM message dinh huong 1 ben)'
    AFTER `sender_account_id`;

ALTER TABLE `chat_messages`
  ADD CONSTRAINT `fk_chat_messages_visible_to_account`
    FOREIGN KEY (`visible_to_account_id`) REFERENCES `auth_accounts` (`id`);
