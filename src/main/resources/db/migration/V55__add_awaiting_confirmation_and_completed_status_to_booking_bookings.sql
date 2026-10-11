-- Fix-forward dung nhu Javadoc BookingStatus/V51 da du bao tu truoc: mo rong CHECK status them
-- AWAITING_CONFIRMATION/COMPLETED (quyet dinh nguoi dung 2026-10-05) cho vong doi hoan tat
-- CONFIRMED -> AWAITING_CONFIRMATION -> COMPLETED (2 buoc, khong timeout). VAN KHONG them
-- CANCELLED - huy mot booking da CONFIRMED van ngoai pham vi dot nay (Payment chua co
-- release()/refund() nao de quyet dinh tien giu dang di dau).
ALTER TABLE `booking_bookings`
  DROP CONSTRAINT `ck_booking_bookings_status`;
ALTER TABLE `booking_bookings`
  ADD CONSTRAINT `ck_booking_bookings_status`
    CHECK (`status` IN ('PENDING_ESCROW', 'CONFIRMED', 'AWAITING_CONFIRMATION', 'COMPLETED'));
