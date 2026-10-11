-- Fix-forward (tien le V51/V55): mo rong CHECK status them MOVING/ARRIVED/WORKING - 3 buoc
-- "di chuyen -> da den -> dang lam" that (quyet dinh nguoi dung), chen giua CONFIRMED va
-- AWAITING_CONFIRMATION. Tasker phai di qua du 3 buoc nay truoc khi "Bao da xong" duoc
-- (BookingFacadeImpl.reportCompleted() doi guard tu CONFIRMED sang WORKING).
ALTER TABLE `booking_bookings`
  DROP CONSTRAINT `ck_booking_bookings_status`;
ALTER TABLE `booking_bookings`
  ADD CONSTRAINT `ck_booking_bookings_status`
    CHECK (`status` IN ('PENDING_ESCROW', 'CONFIRMED', 'MOVING', 'ARRIVED', 'WORKING',
      'AWAITING_CONFIRMATION', 'COMPLETED'));

-- Vi tri hien tai cua Tasker, dung de Poster thay marker di chuyen theo thoi gian thuc qua
-- WebSocket (xem BookingLocationPublisher) - cung do chinh xac voi task_tasks.lat/lng. Null khi
-- chua tung gui vi tri lan nao (vd booking con CONFIRMED, chua bam "Bat dau di chuyen").
ALTER TABLE `booking_bookings`
  ADD COLUMN `tasker_lat` DECIMAL(10, 7) NULL AFTER `scheduled_at`;
ALTER TABLE `booking_bookings`
  ADD COLUMN `tasker_lng` DECIMAL(10, 7) NULL AFTER `tasker_lat`;
ALTER TABLE `booking_bookings`
  ADD COLUMN `location_updated_at` DATETIME(3) NULL AFTER `tasker_lng`;
