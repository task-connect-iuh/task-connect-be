package vn.taskconnect.payment.repository;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import vn.taskconnect.payment.api.PlatformFeeObligationStatus;
import vn.taskconnect.payment.entity.PlatformFeeObligation;

public interface PlatformFeeObligationRepository extends JpaRepository<PlatformFeeObligation, UUID> {

    Optional<PlatformFeeObligation> findByBookingId(UUID bookingId);

    Optional<PlatformFeeObligation> findByPayosOrderCode(String payosOrderCode);

    boolean existsByTaskerIdAndStatus(UUID taskerId, PlatformFeeObligationStatus status);

    List<PlatformFeeObligation> findByStatusAndDueAtBefore(PlatformFeeObligationStatus status, Instant before);

    /** Danh sach nghia vu CHUA tra cua 1 Tasker (PENDING/OVERDUE), han gan nhat truoc - dung cho banner nhac no o FE. */
    List<PlatformFeeObligation> findByTaskerIdAndStatusInOrderByDueAtAsc(UUID taskerId,
            Collection<PlatformFeeObligationStatus> statuses);
}
