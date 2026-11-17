-- V122 da them min_amount/max_amount/actual_amount thay the amount "gia chinh xac" cu, nhung
-- quen sua amount (NOT NULL tu V52, khong default) -> moi INSERT tu batch MOI deu loi
-- "Field 'amount' doesn't have a default value" vi entity khong con map cot nay.
-- Giu cot lai (khong xoa, tranh mat du lieu lich su) nhung cho nullable, khong ghi nua.
ALTER TABLE `task_extra_cost_items`
  MODIFY COLUMN `amount` BIGINT UNSIGNED NULL;
