-- Chot (snapshot) cua so huy lich hen NGAY LUC TAO booking - cung quyet dinh nguoi dung
-- 2026-11-13 da ap dung cho platform_fee_rate (xem V135): doi booking_cancellation_window_hours
-- sau khi booking da tao KHONG duoc anh huong booking da dat lich tu truoc, Poster da biet ro
-- con bao nhieu gio moi duoc huy luc dat lich. Dung o BookingFacadeImpl.cancelByPoster() thay
-- cho doc truc tiep AdminFacade.getBookingCancellationWindowHours() nhu truoc.
ALTER TABLE `booking_bookings`
  ADD COLUMN `booking_cancellation_window_hours` BIGINT NULL AFTER `platform_fee_rate`;

-- Backfill booking da ton tai truoc migration nay - cung ly do/han che voi V135 (khong co lich
-- su tham so truoc do nen dung gia tri hien hanh lam gia tri "tot nhat co the").
UPDATE `booking_bookings` b
SET b.booking_cancellation_window_hours = (
  SELECT sp.value_decimal FROM `system_parameters` sp WHERE sp.param_key = 'booking_cancellation_window_hours'
)
WHERE b.booking_cancellation_window_hours IS NULL;

ALTER TABLE `booking_bookings`
  MODIFY COLUMN `booking_cancellation_window_hours` BIGINT NOT NULL;
