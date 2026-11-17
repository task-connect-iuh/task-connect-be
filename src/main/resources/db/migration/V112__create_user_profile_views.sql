-- Luot xem ho so cong khai (yeu cau nguoi dung 2026-11-11): moi lan MOT TAI KHOAN KHAC mo ho so cong khai cua ban tinh 1
-- luot (khong loai trung theo nguoi xem, khong dem luot tu xem ho so cua chinh minh). Man "Hieu qua ho so" hien so luot
-- trong 30 ngay qua. Bang append-only: chua co job don dep luot cu (chi can du 30 ngay gan nhat), xem UserProfileView.
CREATE TABLE `user_profile_views` (
  `id` BINARY(16) NOT NULL,
  `profile_account_id` BINARY(16) NOT NULL COMMENT 'Chu ho so duoc xem',
  `viewer_account_id` BINARY(16) NOT NULL COMMENT 'Tai khoan mo ho so (luon khac chu ho so)',
  `viewed_at` DATETIME(3) NOT NULL,
  PRIMARY KEY (`id`),
  KEY `idx_user_profile_views_profile_time` (`profile_account_id`, `viewed_at`),
  CONSTRAINT `fk_user_profile_views_profile` FOREIGN KEY (`profile_account_id`) REFERENCES `auth_accounts` (`id`) ON DELETE CASCADE,
  CONSTRAINT `fk_user_profile_views_viewer` FOREIGN KEY (`viewer_account_id`) REFERENCES `auth_accounts` (`id`) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci
  COMMENT='Luot xem ho so cong khai, moi dong = 1 luot';
