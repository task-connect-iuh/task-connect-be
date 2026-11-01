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
 *
 * <p>Addendum (quyet dinh nguoi dung) - tich hop PayOS thuc: them PENDING, FAILED, REFUNDED -
 * khop dung 5 trang thai goc cua .claude/rules/01-domain-glossary.md. PaymentFacade.refund() (moi)
 * da noi REFUNDED (huy booking con CONFIRMED, hoan 100% held_amount ve vi Poster). PENDING/FAILED
 * VAN la gia tri "chet" (chua co code path nao set toi) - danh truoc cho dot sau khi
 * holdInitial()/topUpToTarget() doi tu "luon thanh cong ngay" sang cho PayOS webhook xac nhan,
 * cung tien le voi cach RELEASED tung duoc khai bao truoc o day roi moi noi logic sau (V59). Xem
 * V64__add_pending_failed_refunded_status_to_payment_escrow_holds.sql,
 * docs/PROGRESS-PAYMENT-MODULE.md.
 */
public enum EscrowHoldStatus {
    /** Chet dot nay - danh cho dot sau, khi giu tien lan dau phai cho PayOS webhook xac nhan thay vi luon thanh cong ngay. */
    PENDING,
    HELD,
    RELEASED,
    /** Huy booking con CONFIRMED (truoc khi Tasker bat dau di chuyen) - PaymentFacade.refund() hoan 100% held_amount ve vi Poster. */
    REFUNDED,
    /** Chet dot nay - danh cho dot sau, khi phien thanh toan PayOS het han/bi tu choi truoc khi giu tien lan dau thanh cong. */
    FAILED
}
