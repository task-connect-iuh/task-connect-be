package vn.taskconnect.task.dto.response;

import java.util.UUID;
import vn.taskconnect.booking.api.PaymentMethod;

/**
 * Ket qua UC11 "Chon nguoi nay" - dung cho POST .../confirm. platformFee/payoutEstimate van chi
 * la SO LIEU XEM TRUOC cho moc giai ngan. paymentMethod/escrowHeldAmount them 2026-10-02 de FE
 * hien so tien SE phai giu theo phuong thuc Poster vua chon.
 *
 * <p>Addendum (quyet dinh nguoi dung) - tich hop PayOS thuc: bookingId tu dot nay gan voi booking
 * o PENDING_ESCROW (CHUA giu tien thanh cong - escrowHeldAmount la MUC TIEU can giu, khong phai
 * da giu duoc), KHONG con CONFIRMED ngay trong response nay nua. checkoutUrl (moi) la link PayOS
 * de Poster thanh toan that - do controller gan vao SAU khi goi
 * BookingFacade.requestEscrowCheckoutLink() (2 buoc rieng, xem Javadoc TaskApplicationService.confirm()),
 * luon null tren ket qua truc tiep cua service.confirm().
 */
public record ConfirmApplicationResponse(
        TaskApplicationResponse application,
        UUID bookingId,
        long feeBaseAmount,
        PaymentMethod paymentMethod,
        long escrowHeldAmount,
        long platformFee,
        long payoutEstimate,
        String checkoutUrl
) {
    /** Tra ve 1 ban sao kem checkoutUrl - dung boi controller sau khi goi requestEscrowCheckoutLink(). */
    public ConfirmApplicationResponse withCheckoutUrl(String checkoutUrl) {
        return new ConfirmApplicationResponse(application, bookingId, feeBaseAmount, paymentMethod,
                escrowHeldAmount, platformFee, payoutEstimate, checkoutUrl);
    }
}
