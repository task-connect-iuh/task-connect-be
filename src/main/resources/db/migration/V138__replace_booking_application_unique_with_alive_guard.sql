-- Cho phep NHIEU booking tren CUNG 1 task_application, nhung toi da 1 cai "con song" (quyet dinh
-- nguoi dung 2026-11-14, phuong an B). Van de dang sua: UNIQUE(application_id) cua V31 lam don
-- ung tuyen tro thanh "dung 1 lan" - Poster bam "Chon nguoi nay", khong chuyen khoan kip 15 phut,
-- PaymentEscrowExpiryJob chuyen booking sang CANCELLED, thi dong CANCELLED do choan vinh vien cho
-- cua application_id. Poster chon lai DUNG Tasker do se thua UNIQUE va an ra loi
-- BKG-409-ESCROW_PAYMENT_IN_PROGRESS ("dang cho mot ung vien khac thanh toan") - hoan toan sai
-- nguyen nhan, va khong co duong nao di tiep ke ca khi Tasker do la ung vien duy nhat.
--
-- Vi sao them dong moi (B) chu KHONG "hoi sinh" dong cu (reset CANCELLED -> PENDING_ESCROW, xoa
-- payos_order_code/checkout_url): hoi sinh lam MAT lich su va - nghiem trong hon - xoa order code
-- cu khien webhook cua link PayOS cu neu ve muon roi vao nhanh "khong khop ban ghi nao, bo qua im
-- lang" cua PaymentWebhookService, tao them 1 duong mat tien. Moi lan tra co 1 booking rieng, 1
-- payment_escrow_holds rieng (uq_payment_escrow_holds_booking theo booking_id), nen moi order code
-- luon tra cuu duoc ve dung lan tra cua no, du ve muon bao lau.
--
-- Ky thuat: cot sinh + UNIQUE de mo phong "partial unique index" tren MariaDB - Y NGUYEN cach da
-- dung cho pending_escrow_guard o V76, xem Javadoc o day de hieu vi sao NULL khong bao gio dung
-- voi NULL trong UNIQUE index cua InnoDB. "Con song" = moi trang thai TRU CANCELLED (PENDING_
-- ESCROW, CONFIRMED, MOVING, ARRIVED, WORKING, AWAITING_CONFIRMATION, IN_REWORK, REWORK_FAILED,
-- COMPLETED) - COMPLETED cung tinh la con song de khong ai tao duoc booking thu 2 tren 1 don da
-- lam xong.

-- Buoc 1: tao index thuong cho application_id TRUOC khi bo UNIQUE. Khoa ngoai
-- fk_booking_bookings_application dang dua vao uq_booking_bookings_application lam index ho tro;
-- bo UNIQUE khi chua co index khac se bi MariaDB tu choi (errno 1553, "cannot drop index needed in
-- a foreign key constraint").
ALTER TABLE `booking_bookings`
  ADD KEY `idx_booking_bookings_application` (`application_id`);

ALTER TABLE `booking_bookings`
  DROP INDEX `uq_booking_bookings_application`;

ALTER TABLE `booking_bookings`
  ADD COLUMN `alive_application_guard` BINARY(16)
    GENERATED ALWAYS AS (IF(`status` <> 'CANCELLED', `application_id`, NULL)) STORED;

ALTER TABLE `booking_bookings`
  ADD CONSTRAINT `uq_booking_bookings_alive_application` UNIQUE (`alive_application_guard`);
