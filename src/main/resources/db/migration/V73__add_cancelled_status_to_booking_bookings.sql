-- Them CANCELLED (quyet dinh nguoi dung - tich hop PayOS that) - dung khi escrow het han thanh
-- toan/that bai luc con PENDING_ESCROW (PayOsClient.createPaymentLink() da goi nhung Poster
-- khong thanh toan kip trong admin.system_parameters.escrow_payment_timeout_minutes). Booking
-- chi co the CANCELLED tu PENDING_ESCROW - huy 1 booking da CONFIRMED (dang lam that) van ngoai
-- pham vi dot nay, xem docs/PROGRESS-PAYMENT-MODULE.md.
ALTER TABLE `booking_bookings`
  DROP CONSTRAINT `ck_booking_bookings_status`;
ALTER TABLE `booking_bookings`
  ADD CONSTRAINT `ck_booking_bookings_status`
    CHECK (`status` IN ('PENDING_ESCROW', 'CONFIRMED', 'MOVING', 'ARRIVED', 'WORKING',
      'AWAITING_CONFIRMATION', 'COMPLETED', 'CANCELLED'));
