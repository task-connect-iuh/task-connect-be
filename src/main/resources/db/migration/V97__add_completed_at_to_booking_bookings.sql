-- Moc thoi gian GIAI NGAN THAT cua booking (2026-10-28, yeu cau nguoi dung: khoi "Thong ke" o
-- Tong quan phai tinh tien vao dung NGAY giai ngan, khong dung updated_at xap xi). Giai ngan xay ra
-- trong CUNG transaction voi Booking.confirmCompletion() (BookingFacadeImpl.confirmCompletion goi
-- PaymentFacade.release()), nen completed_at chinh la thoi diem tien duoc giai ngan. Null khi booking
-- chua COMPLETED. Booking cu da COMPLETED: backfill bang updated_at (lan cap nhat cuoi, khong co moc
-- chinh xac hon).
ALTER TABLE `booking_bookings`
  ADD COLUMN `completed_at` DATETIME(3) NULL AFTER `location_updated_at`;
UPDATE `booking_bookings` SET `completed_at` = `updated_at` WHERE `status` = 'COMPLETED';
