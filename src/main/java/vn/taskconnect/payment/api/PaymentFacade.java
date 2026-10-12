package vn.taskconnect.payment.api;

import java.util.Optional;
import java.util.UUID;
import vn.taskconnect.payment.api.dto.EscrowHoldSummary;

/**
 * Be mat cong khai duy nhat cua module Payment. Module khac chi duoc goi qua day, cam import
 * entity trong {@code payment.entity} hoac inject repository cua module Payment. Dot nay
 * ("escrow-lite", quyet dinh nguoi dung 2026-10-02) chi du de UC11 giu tien that (gia lap, chua
 * Sepay) - khong co giai ngan/hoan tien, xem Javadoc EscrowHoldStatus. Chi duoc goi tu module
 * Booking (Booking -> Payment, dong bo, da cho phep san trong 10-module-boundary.md) - khong
 * module nao khac duoc inject truc tiep PaymentFacade.
 */
public interface PaymentFacade {

    /**
     * Giu tien lan dau cho 1 booking vua tao - gia lap nap du holdAmount vao vi cua posterId
     * roi chuyen thang vao tam giu (2 dong so giao dich trong CUNG 1 transaction, xem
     * PaymentFacadeImpl). Vi duoc tao lazy neu posterId chua tung co vi. Chi duoc goi dung 1 lan
     * cho moi bookingId (UNIQUE(booking_id), xem V48) - goi lai se vi pham constraint.
     */
    EscrowHoldSummary holdInitial(UUID bookingId, UUID posterId, UUID taskerId, long holdAmount);

    /**
     * Buoc 2 (moi) cua giu tien lan dau - goi PayOS tao payment link that cho ban ghi PENDING da
     * co, gan checkoutUrl. An toan goi lai nhieu lan (idempotent) - da co checkoutUrl thi tra ve
     * nguyen, khong tao link moi. Nem BusinessException(PAY-404-ESCROW_NOT_FOUND) neu bookingId
     * khong ton tai, BusinessException(PAY-409-ESCROW_NOT_HELD) neu hold khong con PENDING,
     * BusinessException(PAY-503-PAYOS_UNAVAILABLE) neu goi PayOS that bai (ban ghi PENDING van
     * giu nguyen, goi lai duoc).
     */
    EscrowHoldSummary requestCheckoutLink(UUID bookingId);

    /** Doc ban ghi tam giu theo bookingId, rong neu booking do chua tung duoc giu tien. */
    Optional<EscrowHoldSummary> findEscrowSummary(UUID bookingId);

    /**
     * Nap them (gia lap) de tam giu dat dung targetHeldAmount - dung khi Poster bam "Nap" sau
     * khi mot batch chi phi phat sinh duoc duyet (so tien phai tra tang len). Khong lam gi (tra
     * ve nguyen trang) neu targetHeldAmount <= so dang giu hien tai - tranh nap am/nap trung khi
     * goi lai.
     */
    EscrowHoldSummary topUpToTarget(UUID bookingId, long targetHeldAmount);

    /**
     * Giai ngan (2026-10-07, quyet dinh nguoi dung) - cong taskerNetAmount (gia lap) vao vi
     * Tasker cua booking nay, roi chuyen ban ghi tam giu sang RELEASED. taskerNetAmount da duoc
     * tinh san boi phia goi (BookingFacadeImpl, tru phi nen tang theo system_parameters) - method
     * nay KHONG tu tinh phi, chi thuc hien buoc tien. Nem BusinessException(PAY-404-ESCROW_NOT_FOUND)
     * neu booking chua tung duoc giu tien, BusinessException(PAY-409-ESCROW_NOT_HELD) neu da
     * giai ngan roi (goi lai lan 2).
     */
    EscrowHoldSummary release(UUID bookingId, long taskerNetAmount);

    /**
     * Hoan tien (moi) - dung khi huy 1 booking con dang CONFIRMED (truoc khi Tasker bam "Bat dau
     * di chuyen" - quy tac huy ngoai pham vi module Payment, Booking tu quyet dinh khi nao duoc
     * goi method nay). Cong lai TOAN BO heldAmount hien tai vao vi Poster (khong tru phi - khac
     * release(), huy truoc khi lam viec thi hoan du 100%), ghi 1 dong payment_wallet_transactions
     * loai ESCROW_REFUND, chuyen payment_escrow_holds.status sang REFUNDED. Nem
     * BusinessException(PAY-404-ESCROW_NOT_FOUND) neu booking chua tung duoc giu tien,
     * BusinessException(PAY-409-ESCROW_NOT_HELD) neu da giai ngan hoac hoan tien roi (goi lai lan 2).
     */
    EscrowHoldSummary refund(UUID bookingId);
}
