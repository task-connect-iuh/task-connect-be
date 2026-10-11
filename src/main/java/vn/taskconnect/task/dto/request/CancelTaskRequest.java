package vn.taskconnect.task.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Ly do Poster huy cong viec, dung cho PATCH /tasks/{taskId}/cancel - bat buoc phai co, cung mau RejectTaskRequest. */
public record CancelTaskRequest(@NotBlank @Size(max = 500) String cancelReason) {
}
