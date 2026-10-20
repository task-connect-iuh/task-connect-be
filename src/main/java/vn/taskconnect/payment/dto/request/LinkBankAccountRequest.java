package vn.taskconnect.payment.dto.request;

import jakarta.validation.constraints.NotBlank;

/**
 * Du lieu lien ket 1 tai khoan ngan hang moi de rut tien, dung cho POST /payment/bank-accounts
 * (chi Tasker). accountHolderName PHAI khop (da chuan hoa, xem PaymentFacadeImpl.normalizeName())
 * voi ten tren CCCD da KYC VERIFIED - xem PaymentFacade.linkBankAccount().
 */
public record LinkBankAccountRequest(
        @NotBlank String bankBin,
        @NotBlank String bankAccountNumber,
        @NotBlank String accountHolderName
) {
}
