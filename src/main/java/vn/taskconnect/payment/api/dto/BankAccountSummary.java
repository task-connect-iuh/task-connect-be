package vn.taskconnect.payment.api.dto;

import java.time.Instant;
import java.util.UUID;
import vn.taskconnect.payment.api.BankAccountStatus;

/**
 * Thong tin 1 tai khoan ngan hang Tasker da lien ket, tra cho module khac/FE qua PaymentFacade.
 * maskedAccountNumber la so tai khoan da che bot (vd "******1234") - KHONG bao gio tra so day
 * du ra ngoai module, du da ma hoa trong DB (xem PaymentFacadeImpl.toBankAccountSummary()).
 */
public record BankAccountSummary(
        UUID id,
        String bankBin,
        String maskedAccountNumber,
        String accountHolderName,
        BankAccountStatus status,
        Instant createdAt
) {
}
