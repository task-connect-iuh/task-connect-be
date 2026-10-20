package vn.taskconnect.booking.api.dto;

import java.time.Instant;
import java.util.UUID;
import vn.taskconnect.booking.api.PaymentMethod;
import vn.taskconnect.payment.api.EscrowHoldStatus;

/**
 * Ghep feeBaseAmount/paymentMethod cua Booking voi heldAmount/status tam giu that cua Payment
 * thanh 1 lat cat du de Task tinh "chi phi phat sinh" (TaskExtraCostService) - tra ve qua
 * BookingFacade.getEscrowBreakdown(), dung cho ca GET tong hop lan cac gate submit/topUp.
 * pendingTopupCheckoutUrl (tich hop PayOS thuc) la link thanh toan cua phien topup dang PENDING
 * gan nhat (null neu khong co phien nao dang cho) - FE hien QR lai duoc ca sau khi load lai trang.
 */
public record BookingEscrowSummary(
        UUID bookingId,
        long feeBaseAmount,
        PaymentMethod paymentMethod,
        long heldAmount,
        EscrowHoldStatus status,
        String pendingTopupCheckoutUrl,
        // Them 2026-10-14 - phien "Nap" moi nhat da het han ma Poster chua thanh toan, dung de
        // TaskExtraCostService.buildSummary() tu revert lazy batch APPROVED lien quan ve EXPIRED
        // (xem Javadoc PaymentFacade.latestTopupExpired(), dong OPEN-QUESTIONS.md "Het han thanh
        // toan chi phi phat sinh").
        boolean latestTopupExpired,
        // Han chot phien topup PENDING gan nhat (bao cao nguoi dung - dem nguoc FE cho man "Nap
        // them" khong bao gio hien) - null cung dieu kien voi pendingTopupCheckoutUrl.
        Instant pendingTopupExpiresAt
) {
}
