package vn.taskconnect.complaint.service;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import vn.taskconnect.complaint.api.ComplaintFacade;
import vn.taskconnect.complaint.api.ComplaintStatus;
import vn.taskconnect.complaint.entity.Complaint;
import vn.taskconnect.complaint.repository.ComplaintRepository;

/**
 * Quet dinh ky cac khieu nai dang NEGOTIATING da qua negotiationExpiresAt (48h, AdminFacade.
 * getComplaintNegotiationHours()) - tu dong chuyen sang ARBITRATION de Admin phan xu, khong can
 * doi soat gi them (khac PlatformFeeObligationExpiryJob - deadline nay khong gan voi thanh toan
 * PayOS nao). Goi qua ComplaintFacade (khong goi truc tiep entity) de tai su dung dung logic
 * escalateToArbitration() (system message + publish WebSocket) voi luong chu dong cua user.
 */
@Component
class ComplaintNegotiationExpiryJob {

    private final ComplaintRepository complaintRepository;
    private final ComplaintFacade complaintFacade;
    private final Clock clock;

    ComplaintNegotiationExpiryJob(ComplaintRepository complaintRepository, ComplaintFacade complaintFacade,
            Clock clock) {
        this.complaintRepository = complaintRepository;
        this.complaintFacade = complaintFacade;
        this.clock = clock;
    }

    /** Chay moi phut - danh sach id doc o truy van rieng, moi khieu nai xu ly doc lap. */
    @Scheduled(fixedDelay = 60_000)
    public void sweepExpiredNegotiations() {
        Instant now = clock.instant();
        List<Complaint> expired = complaintRepository
                .findByStatusAndNegotiationExpiresAtBefore(ComplaintStatus.NEGOTIATING, now);
        for (Complaint complaint : expired) {
            complaintFacade.escalateToArbitration(complaint.getId());
        }
    }
}
