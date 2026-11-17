-- Them 2 loai thong bao vao notification_items. Cung cach V67/V69/V70/V71/V95 (DROP roi ADD lai
-- CHECK constraint voi danh sach day du - MariaDB khong co ALTER CONSTRAINT).
--
-- 1) ESCROW_PAYMENT_EXPIRED (moi, 2026-11-14): het han chuyen khoan giu tien sau khi Poster bam
--    "Chon nguoi nay", booking PENDING_ESCROW bi huy - bao cho POSTER. Truoc day luong nay hoan
--    toan im lang, Poster dong tab thanh toan la khong con duong nao biet lich hen da bi huy.
--
-- 2) BOOKING_CANCELLED_BY_POSTER (SUA LOI CU): gia tri nay da co trong enum NotificationType va da
--    co NotificationFacadeImpl.notifyBookingCancelledByPoster() goi tu
--    BookingCancelledByPosterListener, nhung CHUA TUNG duoc them vao CHECK constraint nay (V95 la
--    migration cuoi cung sua ck_notification_items_type va khong co no). Hau qua: moi lan Poster
--    huy lich hen 1 booking CONFIRMED, cau INSERT notification_items vi pham CHECK va nem loi -
--    nhung listener chay @Async nen exception bi nuot, thong bao mat im lang tren production,
--    khong ai thay log loi o duong request. Them vao day la het.
ALTER TABLE `notification_items`
  DROP CONSTRAINT `ck_notification_items_type`;
ALTER TABLE `notification_items`
  ADD CONSTRAINT `ck_notification_items_type`
    CHECK (`type` IN ('TASK_APPLICATION_CREATED', 'TASK_ASSIGNED', 'EXTRA_COST_APPROVED',
      'BOOKING_REPORTED_COMPLETED', 'BOOKING_COMPLETED', 'PAYMENT_RELEASED', 'REVIEW_INVITED',
      'REVIEW_RECEIVED', 'TASK_CLOSED', 'TASK_CANCELLED', 'PRICE_PROPOSAL_CREATED',
      'PRICE_PROPOSAL_ACCEPTED', 'PRICE_PROPOSAL_REJECTED', 'TASK_APPLICATION_WITHDRAWN',
      'TASK_TIME_CHANGED_NEEDS_RECONFIRM', 'TASK_TIME_RECONFIRMED', 'TASK_APPLICATION_REJECTED',
      'TASK_APPLICATION_REJECTED_AUTO', 'TASK_REJECTED_BY_ADMIN', 'TASK_APPLICATION_REJECTED_BY_ADMIN',
      'RESCHEDULE_PROPOSAL_CREATED', 'RESCHEDULE_PROPOSAL_ACCEPTED', 'RESCHEDULE_PROPOSAL_REJECTED',
      'BOOKING_CANCELLED_BY_POSTER', 'ESCROW_PAYMENT_EXPIRED'));
