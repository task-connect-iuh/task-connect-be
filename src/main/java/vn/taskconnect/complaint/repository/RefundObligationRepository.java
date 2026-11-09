package vn.taskconnect.complaint.repository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import vn.taskconnect.complaint.api.RefundObligationStatus;
import vn.taskconnect.complaint.entity.RefundObligation;

public interface RefundObligationRepository extends JpaRepository<RefundObligation, UUID> {

    Optional<RefundObligation> findByComplaintId(UUID complaintId);

    Optional<RefundObligation> findByPayosOrderCode(String payosOrderCode);

    List<RefundObligation> findByStatusAndDueAtBefore(RefundObligationStatus status, Instant dueAt);

    boolean existsByTaskerIdAndStatus(UUID taskerId, RefundObligationStatus status);

    List<RefundObligation> findByTaskerIdAndStatus(UUID taskerId, RefundObligationStatus status);

    List<RefundObligation> findByStatusAndPayosPayoutIdIsNull(RefundObligationStatus status);

    // Tong phan Tasker con phai tra (chua tru paidAmount) cho cac nghia vu chua PAID - dung cho
    // o thong ke "khoan hoan cho Tasker tra" tren man hang doi khieu nai cua Admin. Chi tinh
    // PENDING_PAYMENT/OVERDUE vi PAID/REFUNDED_TO_POSTER da xong nghia vu.
    @Query("select coalesce(sum(r.taskerPaymentAmount - r.paidAmount), 0) from RefundObligation r "
            + "where r.status in (vn.taskconnect.complaint.api.RefundObligationStatus.PENDING_PAYMENT, "
            + "vn.taskconnect.complaint.api.RefundObligationStatus.OVERDUE)")
    long sumPendingTaskerAmount();
}
