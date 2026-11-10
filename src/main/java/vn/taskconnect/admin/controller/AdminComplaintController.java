package vn.taskconnect.admin.controller;

import jakarta.validation.Valid;
import java.util.List;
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
import vn.taskconnect.admin.dto.response.AdminComplaintStatsResponse;
import vn.taskconnect.common.response.ApiResponse;
import vn.taskconnect.common.response.PageResponse;
import vn.taskconnect.complaint.api.ComplaintFacade;
import vn.taskconnect.complaint.api.ComplaintReason;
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

    // Tab "Ket luan" cua ComplaintQueuePage.tsx gop 4 trang thai cuoi vong doi - 2 ben tu thoa
    // thuan (AGREED), Admin phan quyet (RESOLVED/REJECTED), hoac rut don (WITHDRAWN).
    private static final List<ComplaintStatus> CONCLUDED_STATUSES = List.of(ComplaintStatus.AGREED,
            ComplaintStatus.RESOLVED, ComplaintStatus.REJECTED, ComplaintStatus.WITHDRAWN);

    private final ComplaintFacade complaintFacade;

    public AdminComplaintController(ComplaintFacade complaintFacade) {
        this.complaintFacade = complaintFacade;
    }

    /**
     * Danh sach khieu nai theo 1 hoac nhieu trang thai, co phan trang - mac dinh xem cac vu dang
     * ARBITRATION. Truyen nhieu tham so status (vd {@code status=AGREED&status=RESOLVED}) cho
     * tab gop "Ket luan". reason la bo loc tuy chon theo ly do khieu nai (bo trong = khong loc).
     */
    @GetMapping
    public ApiResponse<PageResponse<ComplaintSummary>> list(
            @RequestParam(required = false) List<ComplaintStatus> status,
            @RequestParam(required = false) ComplaintReason reason,
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
        List<ComplaintStatus> statuses = (status == null || status.isEmpty())
                ? List.of(ComplaintStatus.ARBITRATION) : status;
        return ApiResponse.ok(PageResponse.from(
                complaintFacade.listForAdmin(statuses, reason, PageRequest.of(page, Math.min(size, 100)))));
    }

    /**
     * So lieu tong hop cho 4 the stat tren dau hang doi: tong so khieu nai, dang thuong luong,
     * dang can Admin phan xu, va da ket luan (gop CONCLUDED_STATUSES) - cong them tong con lai
     * Tasker phai tra cho cac nghia vu hoan tien chua xong (PENDING_PAYMENT/OVERDUE).
     */
    @GetMapping("/stats")
    public ApiResponse<AdminComplaintStatsResponse> stats() {
        long total = complaintFacade.countAllComplaints();
        long negotiating = complaintFacade.countComplaintsByStatuses(List.of(ComplaintStatus.NEGOTIATING));
        long arbitration = complaintFacade.countComplaintsByStatuses(List.of(ComplaintStatus.ARBITRATION));
        long concluded = complaintFacade.countComplaintsByStatuses(CONCLUDED_STATUSES);
        return ApiResponse.ok(new AdminComplaintStatsResponse(total, negotiating, arbitration, concluded,
                complaintFacade.sumPendingRefundObligationAmount()));
    }

    /**
     * So khieu nai truoc do cua 1 tai khoan (Poster hoac Tasker) - dung de Admin tham khao khi
     * phan xu, hien trong man chi tiet 1 khieu nai dang ARBITRATION.
     */
    @GetMapping("/history-count/{accountId}")
    public ApiResponse<Long> historyCount(@PathVariable UUID accountId) {
        return ApiResponse.ok(complaintFacade.countComplaintsInvolving(accountId));
    }

    /** Admin yeu cau 1 ben bo sung bang chung trong luc phan xu. */
    @PostMapping("/{id}/evidence-request")
    public ApiResponse<ComplaintMessageSummary> requestEvidence(@AuthenticationPrincipal AuthenticatedPrincipal principal,
            @PathVariable UUID id, @Valid @RequestBody RequestEvidenceRequest request) {
        ComplaintMessageSummary summary = complaintFacade.sendEvidenceRequest(id, principal.accountId(),
                request.targetUserId(), request.body(), request.dueAt(), request.isPrivate());
        return ApiResponse.ok(summary);
    }

    /** Admin ket luan 1 khieu nai dang ARBITRATION. */
    @PostMapping("/{id}/verdict")
    public ApiResponse<ComplaintSummary> giveVerdict(@AuthenticationPrincipal AuthenticatedPrincipal principal,
            @PathVariable UUID id, @Valid @RequestBody GiveVerdictRequest request) {
        ComplaintSummary summary = complaintFacade.giveVerdict(id, principal.accountId(), request.verdictType(),
                request.refundAmount(), request.reason(), request.sanctionDays(), request.reworkDeadlineDays(),
                request.reworkItems());
        return ApiResponse.ok(summary, "Đã ra kết luận.");
    }
}
