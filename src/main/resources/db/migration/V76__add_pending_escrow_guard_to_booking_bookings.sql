-- Chan RACE CONDITION that su (khong chi kiem tra o tang Java) khi 2 request gan nhu dong thoi
-- cung xac nhan ung vien cho CUNG 1 task - vd Poster bam "Chon nguoi nay" 2 lan lien tiep cho 2
-- ung vien khac nhau truoc khi request dau kip commit. Kiem tra existsByTaskIdAndStatus() o tang
-- Java (BookingFacadeImpl) la TOCTOU (time-of-check-to-time-of-use), khong du - ca 2 transaction
-- co the deu doc "chua co PENDING_ESCROW nao" truoc khi ben nao commit.
--
-- Cot sinh (generated column) + UNIQUE la ky thuat chuan cho MariaDB/MySQL de mo phong "partial
-- unique index" (Postgres co san, MariaDB thi khong) - pending_escrow_guard CHI khac NULL khi
-- status = PENDING_ESCROW, nen UNIQUE tren cot nay chi thuc su chan trung khi co >= 2 dong CUNG
-- task_id CUNG dang PENDING_ESCROW (NULL khong bao gio dung voi NULL trong UNIQUE index cua
-- InnoDB). Vi pham se nem loi duplicate key THAT SU o tang DB, khong phu thuoc code Java co kiem
-- tra dung hay khong - xem BookingFacadeImpl.createFromApplication() bat DataIntegrityViolationException.
ALTER TABLE `booking_bookings`
  ADD COLUMN `pending_escrow_guard` BINARY(16)
    GENERATED ALWAYS AS (IF(`status` = 'PENDING_ESCROW', `task_id`, NULL)) STORED;

ALTER TABLE `booking_bookings`
  ADD CONSTRAINT `uq_booking_bookings_pending_escrow_task` UNIQUE (`pending_escrow_guard`);
