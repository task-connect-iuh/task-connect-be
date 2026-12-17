-- Feature "Tasker khong den dung gio hen" + "Tasker tu huy giua chung" (V152, 2026-12-17,
-- quyet dinh nguoi dung). Xem Javadoc CancellationReason, Booking.cancellationReason/noShowWarnedAt,
-- UserProfile.violationCount/lastViolationAt, BookingFacadeImpl.cancelNoShowAutomatically()/
-- cancelForNoShowByPoster()/cancelMidJobByTasker(), TaskApplicationService.autoCancelBookingForNoShow()/
-- cancelBookingForNoShow()/cancelBookingMidJob(), BookingNoShowAutoCancelJob, BookingNoShowWarningJob.

-- 1) booking_bookings: ly do huy + moc da canh bao "chua den gio hen".
ALTER TABLE `booking_bookings`
  ADD COLUMN `cancellation_reason` VARCHAR(30) NULL AFTER `rework_count`,
  ADD COLUMN `no_show_warned_at` DATETIME(3) NULL AFTER `cancellation_reason`;

ALTER TABLE `booking_bookings`
  ADD CONSTRAINT `ck_booking_bookings_cancellation_reason`
    CHECK (`cancellation_reason` IN ('ESCROW_PAYMENT_EXPIRED', 'POSTER_CANCELLED',
      'TASKER_NO_SHOW', 'TASKER_CANCELLED_MID_JOB'));

-- Backfill cac dong CANCELLED tao truoc V152 (cot nay truoc day khong ton tai, khong phan biet
-- duoc ly do huy). FEE_ONLY_ESCROW khong co escrow_hold that su giu tien (chi giu phi nen tang)
-- nen luon la Poster tu huy; FULL_ESCROW join trang thai escrow_hold: FAILED (het han thanh toan
-- PayOS) -> ESCROW_PAYMENT_EXPIRED, REFUNDED (da hoan tien that su, tuc la Poster tu huy luc con
-- du gio truoc scheduledAt, xem Booking.cancelByPoster()) -> POSTER_CANCELLED. Khong backfill
-- TASKER_NO_SHOW/TASKER_CANCELLED_MID_JOB vi 2 duong huy nay moi co tu V152, chua ton tai dong nao
-- truoc do.
UPDATE `booking_bookings`
  SET `cancellation_reason` = 'POSTER_CANCELLED'
  WHERE `status` = 'CANCELLED' AND `payment_method` = 'FEE_ONLY_ESCROW';

UPDATE `booking_bookings` b
  JOIN `payment_escrow_holds` h ON h.`booking_id` = b.`id`
  SET b.`cancellation_reason` = 'ESCROW_PAYMENT_EXPIRED'
  WHERE b.`status` = 'CANCELLED' AND b.`payment_method` = 'FULL_ESCROW' AND h.`status` = 'FAILED';

UPDATE `booking_bookings` b
  JOIN `payment_escrow_holds` h ON h.`booking_id` = b.`id`
  SET b.`cancellation_reason` = 'POSTER_CANCELLED'
  WHERE b.`status` = 'CANCELLED' AND b.`payment_method` = 'FULL_ESCROW' AND h.`status` = 'REFUNDED';

-- 2) user_profiles: dem vi pham + moc vi pham gan nhat, dung chung cho no-show va tu huy giua chung
-- (xem UserProfile.recordViolation()). sanctioned_until da co tu V127, khong thay doi o day.
ALTER TABLE `user_profiles`
  ADD COLUMN `violation_count` INT NOT NULL DEFAULT 0 AFTER `sanctioned_until`,
  ADD COLUMN `last_violation_at` DATETIME(3) NULL AFTER `violation_count`;

-- 3) Tham so he thong moi: phut canh bao sau scheduledAt (BookingNoShowWarningJob) va gio tu dong
-- huy sau scheduledAt (BookingNoShowAutoCancelJob) - xem AdminFacade.getBookingNoShowWarningMinutes()/
-- getBookingNoShowCancelHours(). UUID tiep theo sau ...000027 (V150).
INSERT INTO `admin_system_parameters` (`id`, `param_key`, `param_value`, `description`, `created_at`, `updated_at`)
VALUES
  (UNHEX(REPLACE('00000000-0000-4000-b000-000000000028', '-', '')), 'booking_no_show_warning_minutes', '30',
    'So phut sau scheduledAt neu Tasker chua bam Toi da den noi thi gui canh bao cho Tasker.', UTC_TIMESTAMP(3), UTC_TIMESTAMP(3)),
  (UNHEX(REPLACE('00000000-0000-4000-b000-000000000029', '-', '')), 'booking_no_show_cancel_hours', '2',
    'So gio sau scheduledAt neu Tasker chua bam Toi da den noi thi he thong tu dong huy booking.', UTC_TIMESTAMP(3), UTC_TIMESTAMP(3));

-- 4) ck_notification_items_type: them 4 loai thong bao moi (BOOKING_NO_SHOW_WARNING,
-- BOOKING_CANCELLED_NO_SHOW, TASKER_VIOLATION_RECORDED, BOOKING_CANCELLED_MID_JOB) vao danh sach
-- day du nhat hien co (V144 - da xac nhan khong co migration nao sau V144 sua lai constraint nay).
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
      'RESCHEDULE_PROPOSAL_EXPIRED', 'BOOKING_CANCELLED_BY_POSTER', 'ESCROW_PAYMENT_EXPIRED',
      'TASK_INVITE_RECEIVED', 'TASK_INVITE_ACCEPTED', 'TASK_INVITE_DECLINED', 'TASK_INVITE_EXPIRED',
      'TASK_INVITE_REVOKED', 'BOOKING_TASKER_MOVING', 'BOOKING_TASKER_ARRIVED',
      'KYC_APPROVED', 'KYC_REJECTED', 'CERTIFICATION_APPROVED', 'CERTIFICATION_REJECTED',
      'EXTRA_COST_SUBMITTED', 'EXTRA_COST_REJECTED', 'BOOKING_SCHEDULE_REMINDER',
      'TASK_OVERDUE', 'TASK_OVERDUE_APPLICANT', 'TASK_EXPIRED', 'TASK_URGENT_NEW',
      'COMPLAINT_FILED', 'COMPLAINT_PROPOSAL_RECEIVED', 'COMPLAINT_PROPOSAL_REJECTED',
      'COMPLAINT_VERDICT_GIVEN', 'BOOKING_NO_SHOW_WARNING', 'BOOKING_CANCELLED_NO_SHOW',
      'TASKER_VIOLATION_RECORDED', 'BOOKING_CANCELLED_MID_JOB'));
