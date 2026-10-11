-- Theo doi moc "da doc toi dau" cua tung tai khoan trong tung kenh chat - phuc vu badge so tin
-- nhan chua doc o Inbox (quyet dinh nguoi dung 2026-10-04: tin SYSTEM cung tinh vao, xem
-- ChatService.countUnread). Khong dung composite PK, theo dung quy uoc hien co cua module Chat
-- (vd chat_pinned_messages o V43): 1 id BINARY(16) rieng + UNIQUE tren cap khoa logic.

CREATE TABLE `chat_channel_read_states` (
  `id` BINARY(16) NOT NULL,
  `channel_id` BINARY(16) NOT NULL,
  `account_id` BINARY(16) NOT NULL,
  `last_read_at` DATETIME(3) NOT NULL
    COMMENT 'tin nhan co created_at sau moc nay (va khong phai do chinh account_id gui) duoc tinh la chua doc',
  PRIMARY KEY (`id`),
  CONSTRAINT `uq_chat_channel_read_states_channel_account` UNIQUE (`channel_id`, `account_id`),
  CONSTRAINT `fk_chat_channel_read_states_channel`
    FOREIGN KEY (`channel_id`) REFERENCES `chat_channels` (`id`),
  CONSTRAINT `fk_chat_channel_read_states_account`
    FOREIGN KEY (`account_id`) REFERENCES `auth_accounts` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci
  COMMENT='Moc da doc cua 1 tai khoan trong 1 kenh - 1 dong/(channel_id, account_id), upsert moi lan FE mark-as-read';

-- Backfill: coi nhu moi hoi thoai da co san deu "da doc" tai thoi diem trien khai tinh nang nay,
-- tranh dot bien hang loat badge chua doc cho lich su tin nhan da ton tai truoc do - ghi ca 2
-- phia cua tung application (poster qua task_tasks.poster_id, tasker qua
-- task_applications.tasker_id).
INSERT INTO `chat_channel_read_states` (`id`, `channel_id`, `account_id`, `last_read_at`)
SELECT UNHEX(REPLACE(UUID(), '-', '')), c.`id`, t.`poster_id`, NOW(3)
FROM `chat_channels` c
JOIN `task_applications` a ON a.`id` = c.`application_id`
JOIN `task_tasks` t ON t.`id` = a.`task_id`;

INSERT INTO `chat_channel_read_states` (`id`, `channel_id`, `account_id`, `last_read_at`)
SELECT UNHEX(REPLACE(UUID(), '-', '')), c.`id`, a.`tasker_id`, NOW(3)
FROM `chat_channels` c
JOIN `task_applications` a ON a.`id` = c.`application_id`;
