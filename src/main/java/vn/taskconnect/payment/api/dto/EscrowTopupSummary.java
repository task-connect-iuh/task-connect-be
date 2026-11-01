package vn.taskconnect.payment.api.dto;

import java.util.UUID;
import vn.taskconnect.payment.api.EscrowTopupStatus;

/**
 * Thong tin toi thieu 1 phien thanh toan chi phi phat sinh qua PayOS, tra cho module khac
 * (Booking) qua PaymentFacade.topUpToTarget()/requestTopupCheckoutLink() - xem PaymentEscrowTopup.
 */
public record EscrowTopupSummary(
        UUID id,
        UUID escrowHoldId,
        long deltaAmount,
        EscrowTopupStatus status,
        String checkoutUrl
) {
}
