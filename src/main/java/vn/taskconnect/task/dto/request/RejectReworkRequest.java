package vn.taskconnect.task.dto.request;

import jakarta.validation.constraints.NotBlank;

/** Poster tu choi ket qua lam lai, mo lai khieu nai (2026-11-09) - POST /applications/{applicationId}/booking/rework/reject. */
public record RejectReworkRequest(@NotBlank String reason) {
}
