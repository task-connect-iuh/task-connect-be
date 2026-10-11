-- Module Review, lan dau co bang (truoc day chi la dac ta o .claude/rules/01-domain-glossary.md,
-- khong co code nao ca) - dot toi gian (quyet dinh nguoi dung 2026-10-07): 1 bang duy nhat, danh
-- gia hai chieu, cong khai CUNG LUC khi CA HAI ben da gui (khong co quy trinh kiem duyet
-- HIDDEN -> PUBLISHED tu dong sau 14 ngay nhu dac ta goc, xem OQ trong docs/OPEN-QUESTIONS.md).
--
-- Khoa theo application_id (KHONG phai booking_id) de nhat quan voi toan bo phan con lai cua he
-- thong dang key theo applicationId (chat_channels, booking_bookings, payment_escrow_holds deu
-- quy ve booking roi tu booking quy ve application - rieng Review bo qua Booking, tro thang
-- application_id vi Review chi can biet "2 ben cua don ung tuyen nay", khong can gi khac tu
-- Booking).
CREATE TABLE `review_reviews` (
  `id` BINARY(16) NOT NULL,
  `application_id` BINARY(16) NOT NULL,
  `reviewer_id` BINARY(16) NOT NULL,
  `reviewee_id` BINARY(16) NOT NULL,
  `score` TINYINT UNSIGNED NOT NULL COMMENT '1-5 sao',
  `comment` TEXT NULL,
  `visibility_status` VARCHAR(20) NOT NULL DEFAULT 'HIDDEN',
  `created_at` DATETIME(3) NOT NULL,
  `updated_at` DATETIME(3) NOT NULL,
  PRIMARY KEY (`id`),
  CONSTRAINT `ck_review_reviews_score` CHECK (`score` BETWEEN 1 AND 5),
  CONSTRAINT `ck_review_reviews_visibility_status` CHECK (`visibility_status` IN ('HIDDEN', 'PUBLISHED')),
  CONSTRAINT `uq_review_reviews_application_reviewer` UNIQUE (`application_id`, `reviewer_id`),
  CONSTRAINT `fk_review_reviews_application` FOREIGN KEY (`application_id`) REFERENCES `task_applications` (`id`),
  CONSTRAINT `fk_review_reviews_reviewer` FOREIGN KEY (`reviewer_id`) REFERENCES `auth_accounts` (`id`),
  CONSTRAINT `fk_review_reviews_reviewee` FOREIGN KEY (`reviewee_id`) REFERENCES `auth_accounts` (`id`),
  KEY `idx_review_reviews_application` (`application_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci
  COMMENT='Danh gia hai chieu toi gian - cong khai CUNG LUC khi ca hai ben da gui, xem ReviewFacadeImpl.submit()';
