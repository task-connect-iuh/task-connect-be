package vn.taskconnect.complaint.repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import vn.taskconnect.complaint.api.ComplaintMessageType;
import vn.taskconnect.complaint.api.ProposalStatus;
import vn.taskconnect.complaint.entity.ComplaintMessage;

public interface ComplaintMessageRepository extends JpaRepository<ComplaintMessage, UUID> {

    List<ComplaintMessage> findByComplaintIdOrderByCreatedAtAsc(UUID complaintId);

    Optional<ComplaintMessage> findTopByComplaintIdAndMessageTypeAndProposalStatusOrderByCreatedAtDesc(
            UUID complaintId, ComplaintMessageType messageType, ProposalStatus proposalStatus);
}
