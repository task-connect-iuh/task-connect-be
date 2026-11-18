package vn.taskconnect.matching.controller;

import java.util.List;
import java.util.UUID;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import vn.taskconnect.common.response.ApiResponse;
import vn.taskconnect.matching.dto.response.SuggestedTaskerResponse;
import vn.taskconnect.matching.dto.response.TaskerFitResponse;
import vn.taskconnect.matching.service.AiSuggestionService;
import vn.taskconnect.security.jwt.AuthenticatedPrincipal;

/**
 * Endpoint goi y Tasker bang AI (UC09) - xem plan da duyet "AI Tasker Suggestion".
 *
 * <p>Addendum 2026-11-16 (quyet dinh nguoi dung): 4 endpoint moi truc tiep cua module nay
 * (POST {taskId}/invites, .../accept, .../decline, GET invites/mine) DA BI XOA. Luong "Poster
 * moi Tasker" ton tai hai ban song song - ban nay (bang matching_tasker_invites) va ban dung
 * dac ta o module Task (task_applications status INVITED, POST {taskId}/invitations) - trong
 * do ban nay thieu gate task con OPEN luc Tasker chap nhan, thieu cascade khi viec duoc
 * giao/huy, khong co han phan hoi, khong co kenh chat, va tao dong task_applications bi loc
 * khoi moi danh sach huong toi nguoi dung nen Poster khong thay gi sau khi moi. Tu nay chi con
 * TaskApplicationController lo luong moi; bang cu giu lai read-only cho lich su (xem
 * V118__close_pending_matching_tasker_invites.sql).
 */
@RestController
@RequestMapping("/api/v1/tasks")
public class MatchingController {

    private final AiSuggestionService aiSuggestionService;

    public MatchingController(AiSuggestionService aiSuggestionService) {
        this.aiSuggestionService = aiSuggestionService;
    }

    /**
     * Poster xem danh sach Tasker duoc AI goi y cho mot cong viec cua chinh minh, toi da 10 (hoac
     * 20 neu expand=true - "Xem them" tren FE, mo rong pham vi bo qua preferredRadiusKm tu khai
     * cua Tasker), sap giam dan do phu hop.
     */
    @GetMapping("/{taskId}/suggested-taskers")
    @PreAuthorize("hasRole('TASK_POSTER')")
    public ApiResponse<List<SuggestedTaskerResponse>> getSuggestedTaskers(
            @AuthenticationPrincipal AuthenticatedPrincipal principal, @PathVariable UUID taskId,
            @RequestParam(defaultValue = "false") boolean expand) {
        return ApiResponse.ok(aiSuggestionService.getSuggestions(taskId, principal.accountId(), expand));
    }

    /**
     * Do khop cua MOT SO Tasker voi cong viec cua Poster (thanh "N% khop ky nang" tren the ung vien, 2026-11-11) - mot lan goi cho
     * ca danh sach ung vien (toi da 100 id), tinh theo luat, khong dung AI, xem AiSuggestionService.getTaskerFits().
     */
    @GetMapping("/{taskId}/taskers/fit")
    @PreAuthorize("hasRole('TASK_POSTER')")
    public ApiResponse<List<TaskerFitResponse>> getTaskerFits(@AuthenticationPrincipal AuthenticatedPrincipal principal,
            @PathVariable UUID taskId, @RequestParam List<UUID> taskerIds) {
        return ApiResponse.ok(aiSuggestionService.getTaskerFits(taskId, principal.accountId(),
                taskerIds.stream().distinct().limit(100).toList()));
    }
}
