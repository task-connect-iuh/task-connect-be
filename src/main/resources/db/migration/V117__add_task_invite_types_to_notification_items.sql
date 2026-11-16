-- Them 5 loai thong bao cho luong "Poster moi Tasker nhan viec" (UC09, 2026-11-16) vao
-- notification_items. Cung cach V67/V69/V70/V71/V95/V114 (DROP roi ADD lai CHECK constraint voi
-- danh sach day du - MariaDB khong co ALTER CONSTRAINT), tach thanh 2 cau ALTER TABLE rieng.
--
-- Truoc dot nay loi moi CHI co email (NotificationFacadeImpl.notifyTaskerInvited) va cac buoc
-- sau do hoan toan im lang: Tasker chap nhan/tu choi, loi moi het han, Poster thu hoi - khong ai
-- duoc bao gi. Nam gia tri moi:
--   TASK_INVITE_RECEIVED - bao Tasker: Poster vua moi ban nhan viec (kem email nhu truoc).
--   TASK_INVITE_ACCEPTED - bao Poster: Tasker da nhan loi moi, con cho Poster "Chon nguoi nay"
--                          (ung vien PENDING, Poster van phai chon phuong thuc thanh toan - UC11).
--   TASK_INVITE_DECLINED - bao Poster: Tasker tu choi loi moi.
--   TASK_INVITE_EXPIRED  - bao Poster: loi moi het han sau invite_expiry_hours (tien trinh nen).
--   TASK_INVITE_REVOKED  - bao Tasker: Poster da thu hoi loi moi.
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
      'BOOKING_CANCELLED_BY_POSTER', 'ESCROW_PAYMENT_EXPIRED',
      'TASK_INVITE_RECEIVED', 'TASK_INVITE_ACCEPTED', 'TASK_INVITE_DECLINED',
      'TASK_INVITE_EXPIRED', 'TASK_INVITE_REVOKED'));
