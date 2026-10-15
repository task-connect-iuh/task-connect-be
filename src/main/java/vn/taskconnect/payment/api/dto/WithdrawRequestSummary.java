package vn.taskconnect.payment.api.dto;

import java.time.Instant;
import java.util.UUID;
import vn.taskconnect.payment.api.WithdrawRequestStatus;

/**
 * Thong tin 1 yeu cau rut tien, tra cho module khac/FE qua PaymentFacade. retryCount/nextRetryAt
 * (Checkpoint 9) de FE hien "dang tu dong thu lai, du kien luc X" khi con PENDING sau lan dau loi.
 *
 * <p>bookingId/bankAccountId (them cho man hinh "Thu nhap cua toi") - bookingId suy ra tu
 * idempotencyKey cho cac yeu cau tu dong tao boi payoutReleasedEarnings() (dang "release:{uuid}"),
 * null cho yeu cau khong gan voi 1 booking cu the (khong nen xay ra trong luong hien tai, moi
 * yeu cau deu xuat phat tu release() mot booking). FE dung bookingId de tu goi them API cua module
 * Task/Booking lay ten viec/ma booking neu can - PaymentFacade KHONG tu ghep ten viec vao day
 * (vi pham chieu goi module, Payment khong duoc goi nguoc len Booking/Task).
 */
public record WithdrawRequestSummary(
        UUID id,
        UUID bookingId,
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
