package vn.taskconnect.complaint.repository;

import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import vn.taskconnect.complaint.entity.ComplaintMessageAttachment;

public interface ComplaintMessageAttachmentRepository extends JpaRepository<ComplaintMessageAttachment, UUID> {

    List<ComplaintMessageAttachment> findByComplaintMessageId(UUID complaintMessageId);

    long countByComplaintMessageIdIn(Collection<UUID> complaintMessageIds);
}
