package vn.taskconnect.booking.api;

/**
 * Trang thai booking-lite. Tu truoc chi co dung 1 gia tri PENDING_ESCROW (module Payment/escrow
 * that chua ton tai) - tu 2026-10-02 (quyet dinh nguoi dung) module Payment da co ban ghi tam giu
 * that (gia lap, xem payment.api.EscrowHoldStatus), nen GUARDRAIL 2 CLAUDE.md ("khong booking nao
 * CONFIRMED neu chua giu tien thanh cong") thoa man duoc that su: BookingFacadeImpl.
 * createFromApplication() CHI set CONFIRMED SAU KHI PaymentFacade.holdInitial() tra ve thanh cong,
 * khong con nhanh nao tao booking CONFIRMED ma thieu buoc nay.
 *
 * <p>Addendum 2026-10-05 (quyet dinh nguoi dung): them AWAITING_CONFIRMATION/COMPLETED cho vong
 * doi hoan tat CONFIRMED -> AWAITING_CONFIRMATION -> COMPLETED (2 buoc, KHONG co timeout tu dong
 * xac nhan - neu Poster khong phan hoi, booking treo o AWAITING_CONFIRMATION vo thoi han, xu ly
 * thu cong/dot sau). Xem V55__add_awaiting_confirmation_and_completed_status_to_booking_bookings.sql,
 * BookingFacadeImpl.reportCompleted()/confirmCompletion(), docs/PROGRESS-BOOKING-MODULE.md.
 *
 * <p>Addendum 2026-10-07 (quyet dinh nguoi dung): them MOVING/ARRIVED/WORKING, chen giua CONFIRMED
 * va AWAITING_CONFIRMATION - Tasker bam "Bat dau di chuyen"/"Toi da den noi"/"Bat dau lam" that,
 * moi buoc that su chuyen trang thai va bao cho Poster qua Chat (xem BookingFacadeImpl.
 * startMoving()/markArrived()/startWorking(), V58). reportCompleted() ("Bao da xong") tu dot nay
 * CHI chap nhan tu WORKING, khong con nhay thang tu CONFIRMED nua. VAN KHONG them CANCELLED -
 * huy mot booking da CONFIRMED (tien dang giu di dau) van ngoai pham vi, cho den khi PaymentFacade
 * co release()/refund() that.
 */
public enum BookingStatus {
    /** Chua con duong nao tao duoc trang thai nay nua tu 2026-10-02 - giu lai gia tri cu de tuong thich cac booking da tao truoc do. */
    PENDING_ESCROW,
    /** Da giu tien thanh cong (xem V49) - trang thai BookingFacadeImpl.createFromApplication() tao ra, truoc khi Tasker bat dau di chuyen. */
    CONFIRMED,
    /** Tasker da bam "Bat dau di chuyen" (xem startMoving()) - Poster thay vi tri Tasker live qua WebSocket tu day. */
    MOVING,
    /** Tasker da bam "Toi da den noi" (xem markArrived()). */
    ARRIVED,
    /** Tasker da bam "Bat dau lam" (xem startWorking()) - chi tu day moi "Bao da xong" duoc. */
    WORKING,
    /** Tasker da bam "Bao da xong" (xem reportCompleted()) - cho Poster kiem tra va xac nhan, khong tu dong chuyen tiep. */
    AWAITING_CONFIRMATION,
    /** Poster da bam "Xac nhan hoan tat" (xem confirmCompletion()) - dong thoi Task chuyen COMPLETED qua TaskFacade.completeTask(). */
    COMPLETED,
    /** Escrow PENDING het han thanh toan (Poster khong tra qua PayOS kip trong thoi han) - chi den tu PENDING_ESCROW, xem Javadoc Booking.cancelFromPendingEscrow(). */
    CANCELLED,
    /** Dang lam lai (khong hoan tien) - chi den tu COMPLETED, toi da 1 lan/booking, xem Javadoc Booking.startRework(). */
    IN_REWORK,
    /** Tasker khong nop gi truoc han lam lai (xem Javadoc Booking.failRework()) - chi dung khi Complaint co requestedAmount > 0, tu dong tao RefundObligation. */
    REWORK_FAILED
}
