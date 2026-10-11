package vn.taskconnect.payment.api;

/**
 * Trang thai 1 ban ghi tam giu tien (payment_escrow_holds). Dot 2026-10-02 (quyet dinh nguoi
 * dung) nap tien la GIA LAP va luon thanh cong ngay trong 1 transaction, nen PENDING/FAILED
 * khong bao gio quan sat duoc - khong khai bao de tranh gia tri "chet" khong co code path nao
 * set toi (xem V50). PENDING/FAILED se mo rong bang 1 thay doi rieng khi Sepay that duoc tich
 * hop.
 *
 * <p>Addendum 2026-10-07 (quyet dinh nguoi dung): them RELEASED - PaymentFacade.release() goi
 * tu BookingFacadeImpl.confirmCompletion() (Poster bam "Xac nhan hoan tat"), cong tien thuc vao
 * vi Tasker (gia lap, van chua tich hop Sepay). VAN CHUA co REFUNDED (huy mot booking da
 * CONFIRMED van ngoai pham vi, xem Javadoc BookingStatus). Xem
 * V59__add_released_status_to_payment_escrow_holds.sql.
 */
public enum EscrowHoldStatus {
    HELD,
    RELEASED
}
