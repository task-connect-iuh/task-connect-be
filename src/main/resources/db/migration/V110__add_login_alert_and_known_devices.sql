-- Email canh bao khi dang nhap tu thiet bi la (yeu cau nguoi dung 2026-11-10, man Cai dat -> Tai khoan & bao mat).
--
-- 1) auth_accounts.login_alert_enabled: cong tac bat/tat email canh bao. Mac dinh BAT cho moi tai khoan (ke ca tai
--    khoan co san) - da thong nhat voi nguoi dung.
-- 2) auth_known_devices: cac thiet bi da tung dang nhap thanh cong vao tai khoan. Khong dung lai auth_refresh_tokens
--    de suy ra "thiet bi quen" vi bang do bi AuthTokenCleanupService don khi token het han - thiet bi cu se bi coi la
--    la lai. device_key la SHA-256 (hex) cua "<app>|<nhan thiet bi>" (nhan = ten thiet bi mobile hoac "Trinh duyet -
--    He dieu hanh" suy tu User-Agent, KHONG dung User-Agent tho vi no doi theo moi ban cap nhat trinh duyet). Khong
--    luu IP: IP di dong doi lien tuc, dung de canh bao se gui thu rat nhieu.
--    Tai khoan chua co dong nao (tai khoan cu luc trien khai tinh nang) duoc AuthNewDeviceDetector tu nap tu cac
--    refresh token con luu o lan dang nhap dau tien, khong gui canh bao.
ALTER TABLE `auth_accounts`
  ADD COLUMN `login_alert_enabled` TINYINT(1) NOT NULL DEFAULT 1
    COMMENT 'Gui email canh bao khi dang nhap tu thiet bi chua tung dung';

CREATE TABLE `auth_known_devices` (
  `id` BINARY(16) NOT NULL,
  `account_id` BINARY(16) NOT NULL,
  `device_key` CHAR(64) NOT NULL COMMENT 'SHA-256 hex cua "<app>|<nhan thiet bi>"',
  `label` VARCHAR(160) NOT NULL COMMENT 'Nhan de doc, vd "Chrome - Windows"',
  `first_seen_at` DATETIME(3) NOT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uq_auth_known_devices_account_device` (`account_id`, `device_key`),
  CONSTRAINT `fk_auth_known_devices_account`
    FOREIGN KEY (`account_id`) REFERENCES `auth_accounts` (`id`) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci
  COMMENT='Thiet bi da tung dang nhap thanh cong - dung de nhan ra dang nhap tu thiet bi la';
