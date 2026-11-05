package vn.taskconnect.complaint.dto.request;

import jakarta.validation.constraints.NotBlank;
import java.util.List;

/** Gui 1 tin nhan van ban tu do vao thread khieu nai - POST /complaints/{id}/messages. */
public record SendComplaintMessageRequest(
        @NotBlank String body,
        List<String> attachmentFileUrls
) {
}
