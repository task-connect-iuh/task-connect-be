-- Module Task. Xoa toan bo hau kiem dang viec cua Admin (tinh nang da bi go bo khoi
-- FE/BE theo quyet dinh cua nguoi dung) - drop FK, CHECK constraint, index va cac cot
-- lien quan tung them o V38/V39. AI van tiep tuc goi de goi y danh muc/mo ta, chi rieng
-- hang doi hau kiem bi go.
ALTER TABLE `task_tasks`
  DROP FOREIGN KEY `fk_task_tasks_reviewed_by_admin`;

DROP INDEX `idx_task_tasks_needs_admin_review` ON `task_tasks`;

ALTER TABLE `task_tasks`
  DROP CONSTRAINT `ck_task_tasks_ai_flag_reason`;

ALTER TABLE `task_tasks`
  DROP COLUMN `rejection_reason`,
  DROP COLUMN `reviewed_at`,
  DROP COLUMN `reviewed_by_admin_id`,
  DROP COLUMN `ai_flag_reason`,
  DROP COLUMN `needs_admin_review`;
