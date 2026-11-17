package vn.taskconnect.chat.controller;

import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import vn.taskconnect.chat.dto.request.CallSignalRequest;
import vn.taskconnect.chat.dto.response.IceServersResponse;
import vn.taskconnect.chat.service.ChatCallService;
import vn.taskconnect.common.response.ApiResponse;
import vn.taskconnect.security.jwt.AuthenticatedPrincipal;

/**
 * Endpoint cua cuoc goi thoai trong app (2026-11-16): gui tin bao hieu cuoc goi va lay may chu ICE. Moi logic (quyen, cua so
 * goi, trang thai cuoc goi) nam o ChatCallService; controller chi lay accountId tu JWT va chuyen tiep.
 */
@RestController
@RequestMapping("/api/v1/chat/applications/{applicationId}/call")
public class ChatCallController {

    private final ChatCallService callService;

    public ChatCallController(ChatCallService callService) {
        this.callService = callService;
    }

    /** Gui 1 tin bao hieu cuoc goi (INVITE/ACCEPT/REJECT/CANCEL/END/OFFER/ANSWER/CANDIDATE) - server chuyen tiep cho ben con lai qua WebSocket. */
    @PostMapping("/signal")
    public ApiResponse<Void> signal(@AuthenticationPrincipal AuthenticatedPrincipal principal,
            @PathVariable UUID applicationId, @Valid @RequestBody CallSignalRequest request) {
        callService.signal(applicationId, principal.accountId(), request);
        return ApiResponse.ok(null);
    }

    /** Lay danh sach may chu ICE (STUN, kem TURN neu da cau hinh) de client dung ket noi WebRTC. */
    @GetMapping("/ice-servers")
    public ApiResponse<IceServersResponse> iceServers(@AuthenticationPrincipal AuthenticatedPrincipal principal,
            @PathVariable UUID applicationId) {
        return ApiResponse.ok(callService.iceServers(applicationId, principal.accountId()));
    }
}
