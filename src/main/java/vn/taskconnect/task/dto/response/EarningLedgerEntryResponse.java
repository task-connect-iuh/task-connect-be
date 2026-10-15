package vn.taskconnect.task.dto.response;

import java.time.Instant;
import java.util.UUID;
import vn.taskconnect.payment.api.WithdrawRequestStatus;

/**
 * Mot dong trong "so thu nhap" Tasker (Checkpoint 11, man ThuNhapPage.tsx phia FE) - ghep
 * WithdrawRequestSummary tho tu PaymentFacade.listWithdrawals() voi ten viec/taskId doc tu chinh
 * Task + Booking (qua BookingFacade.findById()), vi Payment khong duoc goi nguoc len 2 module nay
 * (xem Javadoc WithdrawRequestSummary.bookingId phia Payment). taskId/taskTitle null neu
 * bookingId cua khoan do khong suy ra duoc (khong nen xay ra trong luong hien tai, moi yeu cau
 * chi tra deu xuat phat tu release() dung 1 booking) hoac booking/task lien quan da bi xoa.
 */
public record EarningLedgerEntryResponse(
        UUID id,
        UUID bookingId,
        UUID taskId,
        String taskTitle,
        UUID bankAccountId,
        long amount,
        WithdrawRequestStatus status,
        String failureReason,
        int retryCount,
        Instant nextRetryAt,
        Instant createdAt,
        Instant completedAt
) {
}
