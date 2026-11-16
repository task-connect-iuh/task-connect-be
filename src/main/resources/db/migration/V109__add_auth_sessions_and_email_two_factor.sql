-- Quan ly "Thiet bi dang dang nhap" + xac thuc hai lop qua email (yeu cau nguoi dung 2026-11-09, man Cai dat ->
-- Tai khoan & bao mat).
--
-- 1) auth_refresh_tokens: moi lan refresh, token cu bi thu hoi va sinh dong moi (xoay vong) nen id dong KHONG on
--    dinh qua thoi gian - them session_id dung chung cho ca chuoi token cua cung 1 lan dang nhap, cung thoi diem bat
--    dau phien va thong tin thiet bi (app, ten thiet bi, user agent, IP) de liet ke/dang xuat tung thiet bi.
--    revoked_reason phan biet token bi thu hoi do XOAY VONG (ROTATED - dem lai len la dau hieu bi danh cap, giu co
--    che thu hoi toan bo phien) voi token bi thu hoi chu dong (LOGOUT/REMOTE/PASSWORD - thiet bi do chi bi dang xuat,
--    khong duoc keo theo dang xuat moi thiet bi khac cua chinh chu).
--    Dong cu: backfill session_id = id, session_started_at = created_at (moi dong cu coi la 1 phien rieng).
ALTER TABLE `auth_refresh_tokens`
  ADD COLUMN `session_id` BINARY(16) NULL COMMENT 'Dung chung cho moi token xoay vong tu cung 1 lan dang nhap' AFTER `account_id`,
  ADD COLUMN `session_started_at` DATETIME(3) NULL COMMENT 'Thoi diem dang nhap goc cua phien' AFTER `session_id`,
  ADD COLUMN `client_app` VARCHAR(16) NULL COMMENT 'client | admin | mobile - lay tu header X-App' AFTER `session_started_at`,
  ADD COLUMN `device_name` VARCHAR(120) NULL COMMENT 'Ten thiet bi app mobile tu gui (header X-Device-Name)' AFTER `client_app`,
  ADD COLUMN `user_agent` VARCHAR(512) NULL AFTER `device_name`,
  ADD COLUMN `ip_address` VARCHAR(64) NULL COMMENT 'IP lan cap token gan nhat' AFTER `user_agent`,
  ADD COLUMN `revoked_reason` VARCHAR(16) NULL COMMENT 'ROTATED | LOGOUT | REMOTE | PASSWORD | REUSE' AFTER `revoked_at`;

UPDATE `auth_refresh_tokens` SET `session_id` = `id`, `session_started_at` = `created_at`;

ALTER TABLE `auth_refresh_tokens`
  MODIFY COLUMN `session_id` BINARY(16) NOT NULL COMMENT 'Dung chung cho moi token xoay vong tu cung 1 lan dang nhap',
  MODIFY COLUMN `session_started_at` DATETIME(3) NOT NULL COMMENT 'Thoi diem dang nhap goc cua phien',
  ADD CONSTRAINT `ck_auth_refresh_tokens_revoked_reason`
    CHECK (`revoked_reason` IS NULL OR `revoked_reason` IN ('ROTATED', 'LOGOUT', 'REMOTE', 'PASSWORD', 'REUSE')),
  -- Liet ke phien con hieu luc cua 1 tai khoan / thu hoi theo phien.
  ADD KEY `idx_auth_refresh_tokens_account_session` (`account_id`, `session_id`, `revoked_at`);

-- 2) Bat/tat xac thuc hai lop qua email - chi ap dung cho dang nhap bang mat khau (Google da tu xac thuc email).
ALTER TABLE `auth_accounts`
  ADD COLUMN `two_factor_enabled` TINYINT(1) NOT NULL DEFAULT 0
    COMMENT 'Bat xac thuc hai lop: dang nhap mat khau phai nhap them ma OTP gui qua email';

-- 3) Thu thach dang nhap buoc 2: dang nhap dung mat khau tren tai khoan bat 2FA chua cap token ngay ma tao 1 dong o
--    day + gui OTP qua email. challenge_hash la SHA-256 cua chuoi ngau nhien tra ve FE (khong phai id dong) - giong
--    cach luu refresh token, lo bang cung khong dung lai duoc. otp_hash la BCrypt nhu moi OTP khac cua module Auth.
CREATE TABLE `auth_login_challenges` (
  `id` BINARY(16) NOT NULL,
  `account_id` BINARY(16) NOT NULL,
  `challenge_hash` VARCHAR(255) NOT NULL,
  `otp_hash` VARCHAR(255) NOT NULL,
  `otp_sent_at` DATETIME(3) NOT NULL,
  `expires_at` DATETIME(3) NOT NULL,
  `attempt_count` INT NOT NULL DEFAULT 0,
  `used_at` DATETIME(3) NULL,
  `created_at` DATETIME(3) NOT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uq_auth_login_challenges_challenge_hash` (`challenge_hash`),
  KEY `idx_auth_login_challenges_account` (`account_id`),
  CONSTRAINT `fk_auth_login_challenges_account`
    FOREIGN KEY (`account_id`) REFERENCES `auth_accounts` (`id`) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci
  COMMENT='Buoc 2 dang nhap (OTP email) cho tai khoan bat xac thuc hai lop';
