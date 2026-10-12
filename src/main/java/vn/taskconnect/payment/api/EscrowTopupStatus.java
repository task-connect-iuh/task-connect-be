package vn.taskconnect.payment.api;

/**
 * Trang thai 1 phien thanh toan chi phi phat sinh qua PayOS cho 1 escrow hold
 * (payment_escrow_topups, xem V68) - PENDING ngay luc tao (chua co checkoutUrl), PAID khi webhook
 * PayOS xac nhan (cong delta_amount vao held_amount cua escrow hold tuong ung, xem
 * PaymentWebhookService). Public (khac thiet ke ban dau "khong public" cua V68) vi
 * EscrowTopupSummary - DTO tra ra ngoai module qua PaymentFacade/BookingFacade - can khai bao
 * kieu nay, cung tien le voi EscrowHoldStatus.
 *
 * <p>Khong co FAILED tu dong (job het han) dot nay - chua co quyet dinh nguoi dung ve ngưỡng het
 * han cho chi phi phat sinh (khac han han thanh toan lan dau, da chot ro o
 * admin.system_parameters.escrow_payment_timeout_minutes). Phien PENDING o day duoc GIU VO THOI
 * HAN, Poster co the goi lai requestTopupCheckoutLink() bat cu luc nao de lay lai/tao lai link -
 * xem OPEN-QUESTIONS.md muc "Het han thanh toan chi phi phat sinh".
 */
public enum EscrowTopupStatus {
    PENDING,
    PAID,
    /** Khai bao san cho tuong lai (khop CHECK constraint V68) - CHUA co code path nao set toi dot nay, xem Javadoc class. */
    FAILED
}
