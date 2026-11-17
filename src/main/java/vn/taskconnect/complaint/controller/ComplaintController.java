package vn.taskconnect.complaint.controller;

import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import vn.taskconnect.common.response.ApiResponse;
import vn.taskconnect.complaint.api.ComplaintFacade;
import vn.taskconnect.complaint.api.dto.ComplaintMessageSummary;
import vn.taskconnect.complaint.api.dto.ComplaintSummary;
import vn.taskconnect.complaint.api.dto.RefundObligationSummary;
import vn.taskconnect.complaint.dto.request.ComplaintAttachmentUploadUrlRequest;
import vn.taskconnect.complaint.dto.request.SendComplaintMessageRequest;
import vn.taskconnect.complaint.dto.request.SendProposalRequest;
import vn.taskconnect.complaint.dto.request.FileComplaintRequest;
import vn.taskconnect.complaint.dto.request.UpdateRefundBankAccountRequest;
import vn.taskconnect.complaint.dto.response.ComplaintAttachmentUploadUrlResponse;
import vn.taskconnect.complaint.service.ComplaintAttachmentUploadService;
import vn.taskconnect.security.jwt.AuthenticatedPrincipal;

/**
 * UC khieu nai phia Poster/Tasker. Luong 3 ben (Poster/Tasker/Admin) dung chung topic WebSocket -
 * xem ComplaintWebSocketPublisher. Endpoint phan xu (evidence-request/verdict) nam o
 * AdminComplaintController, khong o day.
 */
@RestController
@RequestMapping("/api/v1/complaints")
public class ComplaintController {

    private final ComplaintFacade complaintFacade;
    private final ComplaintAttachmentUploadService attachmentUploadService;

    public ComplaintController(ComplaintFacade complaintFacade,
            ComplaintAttachmentUploadService attachmentUploadService) {
        this.complaintFacade = complaintFacade;
        this.attachmentUploadService = attachmentUploadService;
    }

    /** Poster mo 1 khieu nai moi cho 1 booking da COMPLETED. */
    @PostMapping
    @PreAuthorize("hasRole('TASK_POSTER')")
    public ApiResponse<ComplaintSummary> fileComplaint(@AuthenticationPrincipal AuthenticatedPrincipal principal,
            @Valid @RequestBody FileComplaintRequest request) {
        ComplaintSummary summary = complaintFacade.fileComplaint(principal.accountId(), request.bookingId(),
                request.reason(), request.description(), request.requestedOutcome(), request.requestedAmount(),
                request.refundBankAccountId());
        return ApiResponse.ok(summary, "Đã gửi khiếu nại.");
    }

    /** Khieu nai cua 1 booking - dung cho Poster/Tasker kiem tra booking da co khieu nai chua. */
    @GetMapping("/booking/{bookingId}")
    public ApiResponse<ComplaintSummary> findByBooking(@PathVariable UUID bookingId) {
        return ApiResponse.ok(complaintFacade.findComplaintByBooking(bookingId).orElse(null));
    }

    /** Danh sach khieu nai cua chinh Poster dang goi. */
    @GetMapping("/me/as-poster")
    @PreAuthorize("hasRole('TASK_POSTER')")
    public ApiResponse<List<ComplaintSummary>> listAsPoster(@AuthenticationPrincipal AuthenticatedPrincipal principal) {
        return ApiResponse.ok(complaintFacade.listForPoster(principal.accountId()));
    }

    /** Danh sach khieu nai lien quan den chinh Tasker dang goi. */
    @GetMapping("/me/as-tasker")
    @PreAuthorize("hasRole('TASKER')")
    public ApiResponse<List<ComplaintSummary>> listAsTasker(@AuthenticationPrincipal AuthenticatedPrincipal principal) {
        return ApiResponse.ok(complaintFacade.listForTasker(principal.accountId()));
    }

    /** Poster rut khieu nai. */
    @PostMapping("/{id}/withdraw")
    @PreAuthorize("hasRole('TASK_POSTER')")
    public ApiResponse<Void> withdraw(@AuthenticationPrincipal AuthenticatedPrincipal principal, @PathVariable UUID id) {
        complaintFacade.withdraw(id, principal.accountId());
        return ApiResponse.ok(null, "Đã rút khiếu nại.");
    }

    /** Poster thay doi tai khoan ngan hang nhan hoan tien. */
    @PatchMapping("/{id}/refund-bank-account")
    @PreAuthorize("hasRole('TASK_POSTER')")
    public ApiResponse<ComplaintSummary> updateRefundBankAccount(@AuthenticationPrincipal AuthenticatedPrincipal principal,
            @PathVariable UUID id, @Valid @RequestBody UpdateRefundBankAccountRequest request) {
        ComplaintSummary summary = complaintFacade.updateRefundBankAccount(id, principal.accountId(), request.bankAccountId());
        return ApiResponse.ok(summary, "Đã đổi tài khoản nhận hoàn tiền.");
    }

    /** Gui 1 tin nhan van ban tu do - dung chung cho Poster/Tasker (Admin dung endpoint rieng ben AdminComplaintController). */
    @PostMapping("/{id}/messages")
    public ApiResponse<ComplaintMessageSummary> sendMessage(@AuthenticationPrincipal AuthenticatedPrincipal principal,
            @PathVariable UUID id, @Valid @RequestBody SendComplaintMessageRequest request) {
        ComplaintMessageSummary summary = complaintFacade.sendMessage(id, principal.accountId(), request.body(),
                request.attachmentFileUrls());
        return ApiResponse.ok(summary);
    }

    /**
     * Xin 1 presigned PUT URL de tu tai len 1 tep chung cu (anh/video) cho khieu nai nay,
     * dung truoc khi goi sendMessage()/fileComplaint() voi attachmentFileUrls. Them
     * 2026-11-01 - xem Javadoc ComplaintAttachmentUploadService.
     */
    @PostMapping("/{id}/attachments/upload-url")
    public ApiResponse<ComplaintAttachmentUploadUrlResponse> createAttachmentUploadUrl(@PathVariable UUID id,
            @Valid @RequestBody ComplaintAttachmentUploadUrlRequest request) {
        return ApiResponse.ok(attachmentUploadService.createUploadUrl(id, request));
    }

    /** Toan bo luong tin nhan cua 1 khieu nai. */
    @GetMapping("/{id}/messages")
    public ApiResponse<List<ComplaintMessageSummary>> listMessages(@AuthenticationPrincipal AuthenticatedPrincipal principal,
            @PathVariable UUID id) {
        return ApiResponse.ok(complaintFacade.listMessages(id, principal.accountId()));
    }

    /** Poster/Tasker gui de xuat so tien hoan. */
    @PostMapping("/{id}/proposals")
    public ApiResponse<ComplaintMessageSummary> sendProposal(@AuthenticationPrincipal AuthenticatedPrincipal principal,
            @PathVariable UUID id, @Valid @RequestBody SendProposalRequest request) {
        ComplaintMessageSummary summary = complaintFacade.sendProposal(id, principal.accountId(), request.amount(),
                request.note(), request.isRedoOffer(), request.reworkItems());
        return ApiResponse.ok(summary);
    }

    /** Ben kia chap nhan 1 de xuat. */
    @PostMapping("/{id}/proposals/{messageId}/accept")
    public ApiResponse<ComplaintSummary> acceptProposal(@AuthenticationPrincipal AuthenticatedPrincipal principal,
            @PathVariable UUID id, @PathVariable UUID messageId) {
        ComplaintSummary summary = complaintFacade.acceptProposal(id, messageId, principal.accountId());
        return ApiResponse.ok(summary, "Đã chấp nhận đề xuất.");
    }

    /** Ben kia tu choi 1 de xuat. */
    @PostMapping("/{id}/proposals/{messageId}/reject")
    public ApiResponse<Void> rejectProposal(@AuthenticationPrincipal AuthenticatedPrincipal principal,
            @PathVariable UUID id, @PathVariable UUID messageId) {
        complaintFacade.rejectProposal(id, messageId, principal.accountId());
        return ApiResponse.ok(null, "Đã từ chối đề xuất.");
    }

    /** Poster/Tasker chu dong "Moi Admin phan xu ngay". */
    @PostMapping("/{id}/request-arbitration")
    public ApiResponse<ComplaintSummary> requestArbitration(@AuthenticationPrincipal AuthenticatedPrincipal principal,
            @PathVariable UUID id) {
        ComplaintSummary summary = complaintFacade.requestArbitration(id, principal.accountId());
        return ApiResponse.ok(summary, "Đã yêu cầu Admin phân xử.");
    }

    /** Tasker lay/khoi tao link thanh toan 92% nghia vu hoan tien. */
    @PostMapping("/{id}/refund-checkout-link")
    @PreAuthorize("hasRole('TASKER')")
    public ApiResponse<RefundObligationSummary> requestRefundCheckoutLink(
            @AuthenticationPrincipal AuthenticatedPrincipal principal, @PathVariable UUID id) {
        return ApiResponse.ok(complaintFacade.requestRefundCheckoutLink(id, principal.accountId()));
    }

    /** Nghia vu hoan tien cua 1 khieu nai (neu co). */
    @GetMapping("/{id}/refund-obligation")
    public ApiResponse<RefundObligationSummary> findRefundObligation(@PathVariable UUID id) {
        return ApiResponse.ok(complaintFacade.findRefundObligation(id).orElse(null));
    }
}
