package vn.taskconnect.payment.repository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import vn.taskconnect.payment.api.WithdrawRequestStatus;
import vn.taskconnect.payment.entity.PaymentWithdrawRequest;

/**
 * Truy xuat du lieu bang payment_withdraw_requests. Chi module Payment duoc inject truc tiep
 * repository nay - module khac phai goi qua PaymentFacade.
 */
public interface PaymentWithdrawRequestRepository extends JpaRepository<PaymentWithdrawRequest, UUID> {

    /** Danh sach yeu cau rut tien cua 1 tai khoan, moi nhat truoc. */
    List<PaymentWithdrawRequest> findByAccountIdOrderByCreatedAtDesc(UUID accountId);

    /** Doc lai ket qua lan goi truoc theo khoa idempotency - dung de tra ve cung ket qua khi client goi lai. */
    Optional<PaymentWithdrawRequest> findByAccountIdAndIdempotencyKey(UUID accountId, String idempotencyKey);

    /** Danh sach yeu cau dang PROCESSING - PaymentWithdrawReconciliationJob quet dinh ky de doi soat voi PayOS. */
    List<PaymentWithdrawRequest> findByStatus(WithdrawRequestStatus status);

    /** Danh sach yeu cau dang cho thu lai (PENDING, da den hoac qua moc nextRetryAt) - PaymentPayoutRetryJob quet dinh ky. */
    List<PaymentWithdrawRequest> findByStatusAndNextRetryAtLessThanEqual(WithdrawRequestStatus status, Instant now);

    /** Kiem tra so huu truoc khi cho Tasker tu kich hoat lai 1 yeu cau da FAILED - xem PaymentFacade.retryFailedPayout(). */
    Optional<PaymentWithdrawRequest> findByIdAndAccountId(UUID id, UUID accountId);

    /** Danh sach yeu cau chi tra da thanh cong (COMPLETED) cua 1 tai khoan - dung cho tong hop trang Overview Tasker. */
    List<PaymentWithdrawRequest> findByAccountIdAndStatus(UUID accountId, WithdrawRequestStatus status);
}
