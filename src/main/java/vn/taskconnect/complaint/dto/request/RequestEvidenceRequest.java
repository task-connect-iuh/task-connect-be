package vn.taskconnect.complaint.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.time.Instant;
import java.util.UUID;

/**
 * Admin yeu cau 1 ben bo sung bang chung trong luc ARBITRATION - POST /admin/complaints/{id}/evidence-request.
 * isPrivate=true thi chi targetUserId va Admin thay duoc tin nhan nay (ComplaintFacadeImpl.listMessages()
 * loc khoi danh sach tra ve cho ben con lai), mac dinh false (cong khai, giu hanh vi cu).
 */
public record RequestEvidenceRequest(
        @NotNull UUID targetUserId,
        @NotBlank String body,
        @NotNull Instant dueAt,
        boolean isPrivate
) {
}
