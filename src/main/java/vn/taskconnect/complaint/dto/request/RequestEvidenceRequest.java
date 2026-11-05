package vn.taskconnect.complaint.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.time.Instant;
import java.util.UUID;

/** Admin yeu cau 1 ben bo sung bang chung trong luc ARBITRATION - POST /admin/complaints/{id}/evidence-request. */
public record RequestEvidenceRequest(
        @NotNull UUID targetUserId,
        @NotBlank String body,
        @NotNull Instant dueAt
) {
}
