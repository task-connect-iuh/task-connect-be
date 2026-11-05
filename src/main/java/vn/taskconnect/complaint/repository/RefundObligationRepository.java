package vn.taskconnect.complaint.repository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import vn.taskconnect.complaint.api.RefundObligationStatus;
import vn.taskconnect.complaint.entity.RefundObligation;

public interface RefundObligationRepository extends JpaRepository<RefundObligation, UUID> {

    Optional<RefundObligation> findByComplaintId(UUID complaintId);

    Optional<RefundObligation> findByPayosOrderCode(String payosOrderCode);

    List<RefundObligation> findByStatusAndDueAtBefore(RefundObligationStatus status, Instant dueAt);

    boolean existsByTaskerIdAndStatus(UUID taskerId, RefundObligationStatus status);

    List<RefundObligation> findByTaskerIdAndStatus(UUID taskerId, RefundObligationStatus status);

    List<RefundObligation> findByStatusAndPayosPayoutIdIsNull(RefundObligationStatus status);
}
