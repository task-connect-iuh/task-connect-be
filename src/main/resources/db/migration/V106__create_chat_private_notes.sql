-- Ghi chu rieng cua tung ben trong 1 hoi thoai (quyet dinh nguoi dung 2026-11-09): Poster va Tasker
-- moi nguoi tu ghi chu cho chinh minh (ma cong, cho dau xe, so sanh ung vien...), doi phuong KHONG
-- thay, Admin cung khong xem khi xu ly khieu nai - khong phai can cu phan xu (khac noi dung chat).
-- Gan theo application_id (khong theo chat_channels.id) vi kenh chat chi lazy-create khi co tin
-- dau tien, ghi chu van phai dung duoc truoc do. Cung quy uoc module Chat: id BINARY(16) rieng +
-- UNIQUE tren cap khoa logic (xem chat_channel_read_states o V54).

CREATE TABLE `chat_private_notes` (
  `id` BINARY(16) NOT NULL,
  `application_id` BINARY(16) NOT NULL,
  `account_id` BINARY(16) NOT NULL,
  `content` VARCHAR(2000) NOT NULL
    COMMENT 'noi dung ghi chu, toi da 2000 ky tu (cung nguong tin nhan TEXT) - ghi chu rong thi xoa dong, khong luu chuoi rong',
  `updated_at` DATETIME(3) NOT NULL,
  PRIMARY KEY (`id`),
  CONSTRAINT `uq_chat_private_notes_application_account` UNIQUE (`application_id`, `account_id`),
  CONSTRAINT `fk_chat_private_notes_application`
    FOREIGN KEY (`application_id`) REFERENCES `task_applications` (`id`),
  CONSTRAINT `fk_chat_private_notes_account`
    FOREIGN KEY (`account_id`) REFERENCES `auth_accounts` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci
  COMMENT='Ghi chu rieng cua 1 tai khoan cho 1 hoi thoai - 1 dong/(application_id, account_id), chi chinh chu doc/ghi';
