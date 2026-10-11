-- Moc "Poster da tung bam vao xem trang chi tiet cong viec nay chua" (yeu cau nguoi dung
-- 2026-10-10) - khac task_applicant_read_states (V57, chi hep cho rieng danh sach ung vien):
-- bang nay la 1 co TONG QUAT cho ca task, dung de the cong viec trong "Viec cua toi" hien chu
-- thong bao dam/co dau cham (chua tung xem) hay chu thuong (da xem nhung chua xu ly). Upsert moi
-- lan Poster mo trang chi tiet cong viec (khong phai luc roi trang nhu task_applicant_read_states
-- - xem TaskService.markTaskViewedByPoster).
CREATE TABLE `task_poster_view_states` (
  `id` BINARY(16) NOT NULL,
  `task_id` BINARY(16) NOT NULL,
  `account_id` BINARY(16) NOT NULL,
  `viewed_at` DATETIME(3) NOT NULL
    COMMENT 'Lan gan nhat Poster mo trang chi tiet cong viec nay',
  PRIMARY KEY (`id`),
  CONSTRAINT `uq_task_poster_view_states_task_account` UNIQUE (`task_id`, `account_id`),
  CONSTRAINT `fk_task_poster_view_states_task`
    FOREIGN KEY (`task_id`) REFERENCES `task_tasks` (`id`),
  CONSTRAINT `fk_task_poster_view_states_account`
    FOREIGN KEY (`account_id`) REFERENCES `auth_accounts` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci
  COMMENT='Moc da tung mo trang chi tiet cong viec cua 1 Poster cho 1 task - 1 dong/(task_id, account_id)';

-- Backfill: coi nhu moi task da co san deu "da xem" tai thoi diem trien khai tinh nang nay, tranh
-- dot bien bold+dau cham hang loat cho du lieu da ton tai truoc do (cung ly do voi backfill cua V57).
INSERT INTO `task_poster_view_states` (`id`, `task_id`, `account_id`, `viewed_at`)
SELECT UNHEX(REPLACE(UUID(), '-', '')), t.`id`, t.`poster_id`, NOW(3)
FROM `task_tasks` t;
