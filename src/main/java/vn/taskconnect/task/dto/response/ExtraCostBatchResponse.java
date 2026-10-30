package vn.taskconnect.task.dto.response;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import vn.taskconnect.task.api.ExtraCostBatchStatus;
import vn.taskconnect.task.api.ExtraCostWithdrawReason;

/**
 * 1 lan Tasker dang chi phi phat sinh, kem danh sach khoan va ai dang/ai duyet - dung trong
 * ExtraCostMoneySummaryResponse. totalAmount chi co gia tri khi status = CONFIRMED (gia thuc te),
 * totalMinAmount/totalMaxAmount la khoang uoc luong luon co tu luc PENDING. confirmDeadlineAt
 * khac null tu luc APPROVED (han 6h de confirmPrice()). withdrawReasonCode/withdrawReasonNote
 * chi co gia tri khi status = WITHDRAWN.
 */
public record ExtraCostBatchResponse(
        UUID id,
        int batchNo,
        ExtraCostBatchStatus status,
        String note,
        List<ExtraCostItemResponse> items,
        Long totalAmount,
        long totalMinAmount,
        long totalMaxAmount,
        UUID submittedByAccountId,
        String submittedByName,
        Instant submittedAt,
        UUID reviewedByAccountId,
        String reviewedByName,
        Instant reviewedAt,
        Instant confirmDeadlineAt,
        Instant confirmedAt,
        ExtraCostWithdrawReason withdrawReasonCode,
        String withdrawReasonNote
) {
}
