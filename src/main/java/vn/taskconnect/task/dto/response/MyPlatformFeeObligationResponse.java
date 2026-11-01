package vn.taskconnect.task.dto.response;

import java.time.Instant;
import java.util.UUID;
import vn.taskconnect.payment.api.PlatformFeeObligationStatus;

/**
 * Mot nghia vu nop phi nen tang CHUA tra cua chinh Tasker dang goi (luong "tra tien mat", quyet
 * dinh nguoi dung 2026-10-15) - ghep PlatformFeeObligationSummary tho tu
 * PaymentFacade.findUnpaidFeeObligations() voi taskId/taskTitle doc qua BookingFacade.findById() +
 * chinh taskRepository cua module nay, cung pattern voi EarningLedgerEntryResponse. Dung cho
 * banner nhac no o FE (TaskerOverview/TaskerJobsPage) - Tasker thay ngay khoan con no + viec nao
 * ma khong can tu mo dung trang chi tiet.
 */
public record MyPlatformFeeObligationResponse(
        UUID bookingId,
        UUID taskId,
        String taskTitle,
        long amount,
        PlatformFeeObligationStatus status,
        Instant dueAt
) {
}
