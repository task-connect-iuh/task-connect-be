-- Chong 2 phien topup PENDING cung ton tai cho 1 escrow hold (vd Poster bam "Nap" 2 lan lien
-- tiep do mang cham/double-click) - cung ky thuat voi uq_booking_bookings_pending_escrow_task
-- (V76): cot sinh STORED chi mang gia tri escrow_hold_id khi status = 'PENDING', NULL thi khong
-- tham gia UNIQUE index (MariaDB khong co partial/filtered unique index nhu Postgres).
ALTER TABLE `payment_escrow_topups`
  ADD COLUMN `pending_topup_guard` BINARY(16)
    GENERATED ALWAYS AS (IF(`status` = 'PENDING', `escrow_hold_id`, NULL)) STORED;

ALTER TABLE `payment_escrow_topups`
  ADD CONSTRAINT `uq_payment_escrow_topups_pending` UNIQUE (`pending_topup_guard`);
