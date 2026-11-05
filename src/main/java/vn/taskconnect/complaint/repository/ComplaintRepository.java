package vn.taskconnect.complaint.repository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import vn.taskconnect.complaint.api.ComplaintStatus;
import vn.taskconnect.complaint.entity.Complaint;

public interface ComplaintRepository extends JpaRepository<Complaint, UUID> {

    Optional<Complaint> findByBookingId(UUID bookingId);

    boolean existsByBookingId(UUID bookingId);

    List<Complaint> findByStatusAndNegotiationExpiresAtBefore(ComplaintStatus status, Instant negotiationExpiresAt);

    List<Complaint> findByPosterId(UUID posterId);

    List<Complaint> findByTaskerId(UUID taskerId);

    Page<Complaint> findByStatus(ComplaintStatus status, Pageable pageable);
}
