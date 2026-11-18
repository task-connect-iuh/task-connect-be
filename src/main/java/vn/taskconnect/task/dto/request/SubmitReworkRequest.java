package vn.taskconnect.task.dto.request;

import java.util.List;

/** Tasker nop ket qua lam lai (2026-11-09) - POST /applications/{applicationId}/booking/rework/submit. */
public record SubmitReworkRequest(List<String> checkedItems, String note, List<String> attachmentFileUrls) {
}
