package vn.taskconnect.complaint.dto.request;

import jakarta.validation.constraints.NotNull;
import java.util.UUID;

/** Poster thay doi tai khoan ngan hang nhan hoan tien - PATCH /complaints/{id}/refund-bank-account. */
public record UpdateRefundBankAccountRequest(
        @NotNull UUID bankAccountId
) {
}
