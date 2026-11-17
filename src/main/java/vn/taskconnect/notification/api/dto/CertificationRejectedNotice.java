package vn.taskconnect.notification.api.dto;

import java.util.UUID;

/** Du lieu de bao Tasker biet chung chi cua minh vua bi Admin tu choi cho mot nhom dich vu, kem ly do. */
public record CertificationRejectedNotice(UUID accountId, String categoryName, String rejectionReason) {
}
