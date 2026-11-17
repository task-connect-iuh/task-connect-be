package vn.taskconnect.chat.controller;

import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import vn.taskconnect.chat.api.InboxTab;
import vn.taskconnect.chat.dto.request.AddReactionRequest;
import vn.taskconnect.chat.dto.request.ChatAttachmentUploadUrlRequest;
import vn.taskconnect.chat.dto.request.CreatePriceProposalRequest;
import vn.taskconnect.chat.dto.request.CreateRescheduleProposalRequest;
import vn.taskconnect.chat.dto.request.SendAttachmentMessageRequest;
import vn.taskconnect.chat.dto.request.SavePrivateNoteRequest;
import vn.taskconnect.chat.dto.request.SendTextMessageRequest;
import vn.taskconnect.chat.dto.response.ChatApplicationStatusResponse;
import vn.taskconnect.chat.dto.response.ChatPrivateNoteResponse;
import vn.taskconnect.chat.dto.response.ChatAttachmentUploadUrlResponse;
import vn.taskconnect.chat.dto.response.ChatInboxItemResponse;
import vn.taskconnect.chat.dto.response.ChatMessageResponse;
import vn.taskconnect.chat.dto.response.TaskEditDiffResponse;
import vn.taskconnect.chat.service.ChatPrivateNoteService;
import vn.taskconnect.chat.service.ChatService;
import vn.taskconnect.common.response.ApiResponse;
import vn.taskconnect.security.jwt.AuthenticatedPrincipal;

/**
 * Endpoint chat (UC16) - khong gioi han theo role qua @PreAuthorize vi ca Poster va Tasker
 * deu dung chung, quyen xem/gui thuc te kiem tra o ChatService (phai la dung Poster/Tasker
 * cua application, xem dac ta muc 11).
 */
@RestController
@RequestMapping("/api/v1/chat")
public class ChatController {

    private final ChatService chatService;
    private final ChatPrivateNoteService privateNoteService;

    public ChatController(ChatService chatService, ChatPrivateNoteService privateNoteService) {
        this.chatService = chatService;
        this.privateNoteService = privateNoteService;
    }

    /** Gui 1 tin nhan TEXT trong kenh cua 1 application - lazy-create kenh neu day la lan gui dau tien. */
    @PostMapping("/applications/{applicationId}/messages")
    public ApiResponse<ChatMessageResponse> sendTextMessage(@AuthenticationPrincipal AuthenticatedPrincipal principal,
            @PathVariable UUID applicationId, @Valid @RequestBody SendTextMessageRequest request) {
        return ApiResponse.ok(chatService.sendTextMessage(applicationId, principal.accountId(), request.text(),
                request.replyToMessageId()));
    }

    /** Xin 1 presigned PUT URL de tu tai 1 anh/video/file dinh kem len S3 (them 2026-09-26). */
    @PostMapping("/applications/{applicationId}/attachment-upload-url")
    public ApiResponse<ChatAttachmentUploadUrlResponse> createAttachmentUploadUrl(
            @AuthenticationPrincipal AuthenticatedPrincipal principal, @PathVariable UUID applicationId,
            @Valid @RequestBody ChatAttachmentUploadUrlRequest request) {
        return ApiResponse.ok(chatService.createAttachmentUploadUrl(applicationId, principal.accountId(), request));
    }

    /** Tao 1 tin nhan IMAGE/FILE/VIDEO sau khi client da PUT xong tung file len S3 (them 2026-09-26). */
    @PostMapping("/applications/{applicationId}/attachment-messages")
    public ApiResponse<ChatMessageResponse> sendAttachmentMessage(
            @AuthenticationPrincipal AuthenticatedPrincipal principal, @PathVariable UUID applicationId,
            @Valid @RequestBody SendAttachmentMessageRequest request) {
        return ApiResponse.ok(chatService.sendAttachmentMessage(applicationId, principal.accountId(), request));
    }

    /** Chinh nguoi gui Thu hoi 1 tin nhan TEXT/IMAGE/FILE/VIDEO cua minh, trong han thoi gian cho phep (them 2026-09-26). */
    @PostMapping("/applications/{applicationId}/messages/{messageId}/recall")
    public ApiResponse<ChatMessageResponse> recallMessage(@AuthenticationPrincipal AuthenticatedPrincipal principal,
            @PathVariable UUID applicationId, @PathVariable UUID messageId) {
        return ApiResponse.ok(chatService.recallMessage(applicationId, messageId, principal.accountId()),
                "Đã thu hồi tin nhắn.");
    }

    /** Tha/doi/bo (toggle) 1 emoji tren 1 tin nhan (them 2026-09-26). */
    @PostMapping("/applications/{applicationId}/messages/{messageId}/reactions")
    public ApiResponse<ChatMessageResponse> reactToMessage(@AuthenticationPrincipal AuthenticatedPrincipal principal,
            @PathVariable UUID applicationId, @PathVariable UUID messageId,
            @Valid @RequestBody AddReactionRequest request) {
        return ApiResponse.ok(
                chatService.reactToMessage(applicationId, messageId, principal.accountId(), request.emoji()));
    }

    /** Ghim 1 tin nhan vao kenh - ca hai ben deu ghim duoc, toi da N tin dong thoi (them 2026-09-26). */
    @PostMapping("/applications/{applicationId}/messages/{messageId}/pin")
    public ApiResponse<ChatMessageResponse> pinMessage(@AuthenticationPrincipal AuthenticatedPrincipal principal,
            @PathVariable UUID applicationId, @PathVariable UUID messageId) {
        return ApiResponse.ok(chatService.pinMessage(applicationId, messageId, principal.accountId()),
                "Đã ghim tin nhắn.");
    }

    /** Bo ghim 1 tin nhan - ca hai ben deu bo ghim duoc (them 2026-09-26). */
    @DeleteMapping("/applications/{applicationId}/messages/{messageId}/pin")
    public ApiResponse<ChatMessageResponse> unpinMessage(@AuthenticationPrincipal AuthenticatedPrincipal principal,
            @PathVariable UUID applicationId, @PathVariable UUID messageId) {
        return ApiResponse.ok(chatService.unpinMessage(applicationId, messageId, principal.accountId()),
                "Đã bỏ ghim tin nhắn.");
    }

    /** Toan bo lich su tin nhan cua kenh thuoc 1 application - rong neu kenh chua ton tai. */
    @GetMapping("/applications/{applicationId}/messages")
    public ApiResponse<List<ChatMessageResponse>> listMessages(
            @AuthenticationPrincipal AuthenticatedPrincipal principal, @PathVariable UUID applicationId) {
        return ApiResponse.ok(chatService.listMessages(applicationId, principal.accountId()));
    }

    /** Danh dau kenh cua 1 application da duoc doc toi hien tai - FE goi khi mo khung chat (them 2026-10-04). */
    @PostMapping("/applications/{applicationId}/read")
    public ApiResponse<Void> markChannelRead(@AuthenticationPrincipal AuthenticatedPrincipal principal,
            @PathVariable UUID applicationId) {
        chatService.markChannelRead(applicationId, principal.accountId());
        return ApiResponse.ok(null);
    }

    /** Ghi chu rieng cua nguoi dang goi cho hoi thoai nay (2026-11-09) - doi phuong khong bao gio doc duoc. */
    @GetMapping("/applications/{applicationId}/private-note")
    public ApiResponse<ChatPrivateNoteResponse> getPrivateNote(@AuthenticationPrincipal AuthenticatedPrincipal principal,
            @PathVariable UUID applicationId) {
        return ApiResponse.ok(privateNoteService.getNote(applicationId, principal.accountId()));
    }

    /** Luu/ghi de ghi chu rieng cua nguoi dang goi (2026-11-09) - noi dung rong thi xoa ghi chu. */
    @PutMapping("/applications/{applicationId}/private-note")
    public ApiResponse<ChatPrivateNoteResponse> savePrivateNote(@AuthenticationPrincipal AuthenticatedPrincipal principal,
            @PathVariable UUID applicationId, @Valid @RequestBody SavePrivateNoteRequest request) {
        return ApiResponse.ok(privateNoteService.saveNote(applicationId, principal.accountId(), request.content()));
    }

    /** Chi tiet thay doi cua 1 SYSTEM message bao "Poster vừa cập nhật thông tin công việc" (UC07). */
    @GetMapping("/applications/{applicationId}/messages/{messageId}/task-edit")
    public ApiResponse<TaskEditDiffResponse> getTaskEditOfMessage(
            @AuthenticationPrincipal AuthenticatedPrincipal principal, @PathVariable UUID applicationId,
            @PathVariable UUID messageId) {
        return ApiResponse.ok(chatService.getTaskEditOfMessage(applicationId, messageId, principal.accountId()));
    }

    /**
     * Trang thai application + task cha cho 1 applicationId, KHONG doi hoi kenh chat da ton tai -
     * FE goi khi mo mot cuoc tro chuyen chua tung co kenh (khong nam trong Inbox) de biet truoc
     * co nen chan gui/hien thong bao "khong the bat dau hoi thoai" hay khong (xem Javadoc
     * ChatService.getApplicationChatStatus).
     */
    @GetMapping("/applications/{applicationId}/status")
    public ApiResponse<ChatApplicationStatusResponse> getApplicationChatStatus(
            @AuthenticationPrincipal AuthenticatedPrincipal principal, @PathVariable UUID applicationId) {
        return ApiResponse.ok(chatService.getApplicationChatStatus(applicationId, principal.accountId()));
    }

    /** Danh sach Inbox cua tai khoan dang goi, loc theo 1 trong 4 tab (dac ta muc 10). */
    @GetMapping("/inbox")
    public ApiResponse<List<ChatInboxItemResponse>> listInbox(
            @AuthenticationPrincipal AuthenticatedPrincipal principal,
            @RequestParam(defaultValue = "ALL") InboxTab tab) {
        return ApiResponse.ok(chatService.listInbox(principal.accountId(), tab));
    }

    /** Tao 1 de xuat gia moi trong kenh cua 1 application (UC16 muc 3) - chi gui duoc tu trong khung chat. */
    @PostMapping("/applications/{applicationId}/price-proposals")
    public ApiResponse<ChatMessageResponse> createPriceProposal(
            @AuthenticationPrincipal AuthenticatedPrincipal principal, @PathVariable UUID applicationId,
            @Valid @RequestBody CreatePriceProposalRequest request) {
        return ApiResponse.ok(chatService.createPriceProposal(applicationId, principal.accountId(),
                request.amount(), request.note()), "Đã gửi đề xuất giá.");
    }

    /** Ben khong phai nguoi tao Dong y 1 de xuat gia con PROPOSED. */
    @PostMapping("/applications/{applicationId}/price-proposals/{messageId}/accept")
    public ApiResponse<ChatMessageResponse> acceptPriceProposal(
            @AuthenticationPrincipal AuthenticatedPrincipal principal, @PathVariable UUID applicationId,
            @PathVariable UUID messageId) {
        return ApiResponse.ok(chatService.acceptPriceProposal(applicationId, messageId, principal.accountId()),
                "Đã đồng ý mức giá.");
    }

    /** Ben khong phai nguoi tao Tu choi 1 de xuat gia con PROPOSED. */
    @PostMapping("/applications/{applicationId}/price-proposals/{messageId}/reject")
    public ApiResponse<ChatMessageResponse> rejectPriceProposal(
            @AuthenticationPrincipal AuthenticatedPrincipal principal, @PathVariable UUID applicationId,
            @PathVariable UUID messageId) {
        return ApiResponse.ok(chatService.rejectPriceProposal(applicationId, messageId, principal.accountId()),
                "Đã từ chối đề xuất giá.");
    }

    /** Chinh nguoi tao Thu hoi 1 de xuat gia con PROPOSED. */
    @PostMapping("/applications/{applicationId}/price-proposals/{messageId}/withdraw")
    public ApiResponse<ChatMessageResponse> withdrawPriceProposal(
            @AuthenticationPrincipal AuthenticatedPrincipal principal, @PathVariable UUID applicationId,
            @PathVariable UUID messageId) {
        return ApiResponse.ok(chatService.withdrawPriceProposal(applicationId, messageId, principal.accountId()),
                "Đã thu hồi đề xuất giá.");
    }

    /** Tao 1 de xuat doi lich lam viec moi (UC16 muc 9, Round B6) - chi hop le khi task dang ASSIGNED. */
    @PostMapping("/applications/{applicationId}/reschedule-proposals")
    public ApiResponse<ChatMessageResponse> createRescheduleProposal(
            @AuthenticationPrincipal AuthenticatedPrincipal principal, @PathVariable UUID applicationId,
            @Valid @RequestBody CreateRescheduleProposalRequest request) {
        return ApiResponse.ok(chatService.createRescheduleProposal(applicationId, principal.accountId(),
                request.proposedTime(), request.note()), "Đã gửi đề xuất đổi lịch.");
    }

    /** Ben khong phai nguoi tao Dong y 1 de xuat doi lich con PROPOSED. */
    @PostMapping("/applications/{applicationId}/reschedule-proposals/{messageId}/accept")
    public ApiResponse<ChatMessageResponse> acceptRescheduleProposal(
            @AuthenticationPrincipal AuthenticatedPrincipal principal, @PathVariable UUID applicationId,
            @PathVariable UUID messageId) {
        return ApiResponse.ok(chatService.acceptRescheduleProposal(applicationId, messageId, principal.accountId()),
                "Đã đồng ý đổi lịch.");
    }

    /** Ben khong phai nguoi tao Tu choi 1 de xuat doi lich con PROPOSED. */
    @PostMapping("/applications/{applicationId}/reschedule-proposals/{messageId}/reject")
    public ApiResponse<ChatMessageResponse> rejectRescheduleProposal(
            @AuthenticationPrincipal AuthenticatedPrincipal principal, @PathVariable UUID applicationId,
            @PathVariable UUID messageId) {
        return ApiResponse.ok(chatService.rejectRescheduleProposal(applicationId, messageId, principal.accountId()),
                "Đã từ chối đề xuất đổi lịch.");
    }

    /** Chinh nguoi tao Thu hoi 1 de xuat doi lich con PROPOSED. */
    @PostMapping("/applications/{applicationId}/reschedule-proposals/{messageId}/withdraw")
    public ApiResponse<ChatMessageResponse> withdrawRescheduleProposal(
            @AuthenticationPrincipal AuthenticatedPrincipal principal, @PathVariable UUID applicationId,
            @PathVariable UUID messageId) {
        return ApiResponse.ok(chatService.withdrawRescheduleProposal(applicationId, messageId, principal.accountId()),
                "Đã thu hồi đề xuất đổi lịch.");
    }

    /**
     * De xuat doi lich dang PROPOSED cua 1 application (null neu khong co) - FE (PostAssignmentFlow.tsx)
     * goi khi vao man chi tiet viec de khoi tao card thong bao, truoc khi co cap nhat realtime qua
     * WebSocket "/topic/booking/{applicationId}/reschedule-proposal".
     */
    @GetMapping("/applications/{applicationId}/reschedule-proposals/pending")
    public ApiResponse<ChatMessageResponse> getPendingRescheduleProposal(
            @AuthenticationPrincipal AuthenticatedPrincipal principal, @PathVariable UUID applicationId) {
        return ApiResponse.ok(
                chatService.findPendingRescheduleProposal(applicationId, principal.accountId()).orElse(null));
    }
}
