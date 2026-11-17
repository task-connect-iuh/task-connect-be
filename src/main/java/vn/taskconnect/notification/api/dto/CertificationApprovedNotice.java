package vn.taskconnect.notification.api.dto;

import java.util.UUID;

/** Du lieu de bao Tasker biet chung chi cua minh vua duoc Admin duyet cho mot nhom dich vu. */
public record CertificationApprovedNotice(UUID accountId, String categoryName) {
}
