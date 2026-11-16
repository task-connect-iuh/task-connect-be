package vn.taskconnect.notification.api.dto;

import java.util.UUID;

/** Du lieu de bao Tasker biet ho so KYC cua minh vua duoc Admin duyet. */
public record KycApprovedNotice(UUID accountId) {
}
