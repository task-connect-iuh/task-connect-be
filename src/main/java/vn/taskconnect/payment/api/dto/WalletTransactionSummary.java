package vn.taskconnect.payment.api.dto;

import java.time.Instant;
import java.util.UUID;

/**
 * Mot dong lich su giao dich vi, tra cho module khac/FE qua PaymentFacade.listWalletTransactions().
 * type la ten enum noi bo dang chuoi (vd "ESCROW_RELEASE") - khong lo WalletTransactionType (noi
 * bo, khong public) ra ngoai module, xem PaymentWalletTransaction.getTypeName().
 */
public record WalletTransactionSummary(
        UUID id,
        String type,
        long amount,
        String note,
        Instant createdAt
) {
}
