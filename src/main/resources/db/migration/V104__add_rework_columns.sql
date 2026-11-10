ALTER TABLE `booking_bookings`
  ADD COLUMN `rework_due_at` DATETIME(3) NULL AFTER `completed_at`,
  ADD COLUMN `rework_submitted_at` DATETIME(3) NULL AFTER `rework_due_at`,
  ADD COLUMN `rework_review_due_at` DATETIME(3) NULL AFTER `rework_submitted_at`,
  ADD COLUMN `rework_count` INT NOT NULL DEFAULT 0 AFTER `rework_review_due_at`;

-- MariaDB: DROP va ADD cung ten CHECK constraint PHAI o 2 cau lenh ALTER TABLE rieng, khong duoc
-- gop 1 cau (xem luu y da co trong V61) - gop lai se bi am tham bo qua phan ADD.
ALTER TABLE `booking_bookings`
  DROP CONSTRAINT `ck_booking_bookings_status`;
ALTER TABLE `booking_bookings`
  ADD CONSTRAINT `ck_booking_bookings_status`
    CHECK (`status` IN ('PENDING_ESCROW', 'CONFIRMED', 'MOVING', 'ARRIVED', 'WORKING',
      'AWAITING_CONFIRMATION', 'COMPLETED', 'CANCELLED', 'IN_REWORK', 'REWORK_FAILED'));

ALTER TABLE `complaint_complaints`
  ADD COLUMN `is_reopened` TINYINT(1) NOT NULL DEFAULT 0 AFTER `resolved_at`,
  ADD COLUMN `reopened_at` DATETIME(3) NULL AFTER `is_reopened`,
  ADD COLUMN `rework_fail_reason` VARCHAR(500) NULL AFTER `reopened_at`,
  ADD COLUMN `rework_items` TEXT NULL AFTER `rework_fail_reason`;

ALTER TABLE `complaint_messages`
  ADD COLUMN `is_redo_offer` TINYINT(1) NOT NULL DEFAULT 0 AFTER `proposal_status`,
  ADD COLUMN `rework_items` TEXT NULL AFTER `is_redo_offer`;
