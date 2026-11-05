package vn.taskconnect.admin.controller;

import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import vn.taskconnect.common.response.ApiResponse;
import vn.taskconnect.common.response.PageResponse;
import vn.taskconnect.complaint.api.ComplaintFacade;
import vn.taskconnect.complaint.api.ComplaintStatus;
import vn.taskconnect.complaint.api.dto.ComplaintMessageSummary;
import vn.taskconnect.complaint.api.dto.ComplaintSummary;
import vn.taskconnect.complaint.dto.request.GiveVerdictRequest;
import vn.taskconnect.complaint.dto.request.RequestEvidenceRequest;
import vn.taskconnect.security.jwt.AuthenticatedPrincipal;

/**
 * Man quan ly/phan xu khieu nai cua Admin - CHI Admin dung ({@code hasRole('ADMIN')}). Thread
 * tin nhan/gui tin nhan chung dung lai ComplaintController (sendMessage dung chung endpoint cho
 * ca 3 vai tro, xem Javadoc ComplaintFacadeImpl.requireParticipantOrAdmin()).
 */
@RestController
@RequestMapping("/api/v1/admin/complaints")
@PreAuthorize("hasRole('ADMIN')")
public class AdminComplaintController {

    private final ComplaintFacade complaintFacade;

    public AdminComplaintController(ComplaintFacade complaintFacade) {
        this.complaintFacade = complaintFacade;
    }

    /** Danh sach khieu nai theo trang thai, co phan trang - mac dinh xem cac vu dang ARBITRATION. */
    @GetMapping
    public ApiResponse<PageResponse<ComplaintSummary>> list(
            @RequestParam(defaultValue = "ARBITRATION") ComplaintStatus status,
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
        return ApiResponse.ok(PageResponse.from(
                complaintFacade.listForAdmin(status, PageRequest.of(page, Math.min(size, 100)))));
    }

    /** Admin yeu cau 1 ben bo sung bang chung trong luc phan xu. */
    @PostMapping("/{id}/evidence-request")
    public ApiResponse<ComplaintMessageSummary> requestEvidence(@AuthenticationPrincipal AuthenticatedPrincipal principal,
            @PathVariable UUID id, @Valid @RequestBody RequestEvidenceRequest request) {
        ComplaintMessageSummary summary = complaintFacade.sendEvidenceRequest(id, principal.accountId(),
                request.targetUserId(), request.body(), request.dueAt());
        return ApiResponse.ok(summary);
    }

    /** Admin ket luan 1 khieu nai dang ARBITRATION. */
    @PostMapping("/{id}/verdict")
    public ApiResponse<ComplaintSummary> giveVerdict(@AuthenticationPrincipal AuthenticatedPrincipal principal,
            @PathVariable UUID id, @Valid @RequestBody GiveVerdictRequest request) {
        ComplaintSummary summary = complaintFacade.giveVerdict(id, principal.accountId(), request.verdictType(),
                request.refundAmount(), request.reason(), request.sanctionDays());
        return ApiResponse.ok(summary, "Đã ra kết luận.");
    }
}
