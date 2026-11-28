package vn.taskconnect.complaint.repository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import vn.taskconnect.complaint.api.ComplaintReason;
import vn.taskconnect.complaint.api.ComplaintStatus;
import vn.taskconnect.complaint.entity.Complaint;

public interface ComplaintRepository extends JpaRepository<Complaint, UUID> {

    Optional<Complaint> findByBookingId(UUID bookingId);

    boolean existsByBookingId(UUID bookingId);

    List<Complaint> findByStatusAndNegotiationExpiresAtBefore(ComplaintStatus status, Instant negotiationExpiresAt);

    List<Complaint> findByPosterId(UUID posterId);

    List<Complaint> findByTaskerId(UUID taskerId);

    // 1 status hay nhieu status (vd tab "Ket luan" gop AGREED/RESOLVED/REJECTED/WITHDRAWN cua
    // Admin) deu goi qua day - truyen List.of(mot status) cho truong hop loc don.
    Page<Complaint> findByStatusIn(List<ComplaintStatus> statuses, Pageable pageable);

    Page<Complaint> findByStatusInAndReason(List<ComplaintStatus> statuses, ComplaintReason reason, Pageable pageable);

    long countByStatusIn(List<ComplaintStatus> statuses);

    // Dung cho "Khieu nai mo" cua PosterPerformance.openComplaintsCount (2026-11-28, UY TIN CHI TRA).
    long countByPosterIdAndStatusIn(UUID posterId, List<ComplaintStatus> statuses);

    // Dung cho TaskerPerformance.completionRatePercent (2026-11-28): dem khieu nai TUNG MO (bat ke trang thai/ket
    // luan) cho cac booking Tasker nay da lam - UNIQUE(booking_id) nen moi complaint ung dung 1 booking.
    long countByTaskerId(UUID taskerId);

    // Dung cho man chi tiet khieu nai cua Admin - dem lich su khieu nai truoc do cua 1 tai khoan,
    // bat ke tai khoan nay dong vai Poster hay Tasker trong tung khieu nai.
    long countByPosterIdOrTaskerId(UUID posterId, UUID taskerId);
}
