package vn.taskconnect.payment.api.dto;

import java.time.Instant;
import java.util.UUID;
import vn.taskconnect.payment.api.WithdrawRequestStatus;

/** Thong tin 1 yeu cau rut tien, tra cho module khac/FE qua PaymentFacade. */
public record WithdrawRequestSummary(
        UUID id,
        long amount,
        WithdrawRequestStatus status,
        String failureReason,
        Instant createdAt,
        Instant completedAt
) {
}
