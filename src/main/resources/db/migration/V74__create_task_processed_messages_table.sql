-- Bang dedupe cho consumer PaymentHeldEvent/PaymentFailedEvent (phan phoi at-least-once, thong
-- diep co the toi nhieu lan - .claude/rules/13-async-messaging.md). Insert message_id vao day
-- TRUOC khi xu ly; trung UNIQUE thi bo qua im lang, khong nem loi. Dat o module Task vi
-- PaymentEscrowEventConsumer song o day (TaskApplicationService la noi duy nhat co san toan bo
-- logic cascade "Chon nguoi nay" can tai su dung khi escrow duoc xac nhan bat dong bo - xem
-- docs/PROGRESS-PAYMENT-MODULE.md ve ly do dot nay chon Task thay vi Booking lam noi dat
-- consumer).
CREATE TABLE `task_processed_messages` (
  `message_id` BINARY(16) NOT NULL,
  `processed_at` DATETIME(3) NOT NULL,
  PRIMARY KEY (`message_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci
  COMMENT='Dedupe consumer RabbitMQ cua module Task - xem PaymentEscrowEventConsumer.';
