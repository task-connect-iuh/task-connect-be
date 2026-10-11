-- Moc "Poster da xem danh sach ung vien cua task nay toi dau" (yeu cau nguoi dung 2026-10-06) -
-- dung de biet 1 task_application_events (CREATED/WITHDRAWN) co con "moi" hay khong: event co
-- created_at sau moc nay la moi, truoc hoac bang la da xem roi. Cung quy uoc 1 id BINARY(16)
-- rieng + UNIQUE tren cap khoa logic nhu chat_channel_read_states (V54) - khac bang do o cho day
-- scope theo (task_id, account_id) thay vi (channel_id, account_id), account_id luon la poster_id
-- cua task.
CREATE TABLE `task_applicant_read_states` (
  `id` BINARY(16) NOT NULL,
  `task_id` BINARY(16) NOT NULL,
  `account_id` BINARY(16) NOT NULL,
  `last_read_at` DATETIME(3) NOT NULL
    COMMENT 'task_application_events co created_at sau moc nay duoc tinh la moi/chua xem',
  PRIMARY KEY (`id`),
  CONSTRAINT `uq_task_applicant_read_states_task_account` UNIQUE (`task_id`, `account_id`),
  CONSTRAINT `fk_task_applicant_read_states_task`
    FOREIGN KEY (`task_id`) REFERENCES `task_tasks` (`id`),
  CONSTRAINT `fk_task_applicant_read_states_account`
    FOREIGN KEY (`account_id`) REFERENCES `auth_accounts` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci
  COMMENT='Moc da xem danh sach ung vien cua 1 Poster cho 1 task - 1 dong/(task_id, account_id), upsert moi lan FE roi trang chi tiet cong viec';

-- Backfill: coi nhu moi task OPEN da co san deu "da xem" tai thoi diem trien khai tinh nang nay,
-- tranh dot bien hang loat badge "moi" cho du lieu da ton tai truoc do (cung ly do voi backfill
-- cua V54).
INSERT INTO `task_applicant_read_states` (`id`, `task_id`, `account_id`, `last_read_at`)
SELECT UNHEX(REPLACE(UUID(), '-', '')), t.`id`, t.`poster_id`, NOW(3)
FROM `task_tasks` t
WHERE t.`status` = 'OPEN';
