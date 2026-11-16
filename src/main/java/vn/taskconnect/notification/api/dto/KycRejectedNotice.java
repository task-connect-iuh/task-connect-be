package vn.taskconnect.notification.api.dto;

import java.util.UUID;

/** Du lieu de bao Tasker biet ho so KYC cua minh vua bi Admin tu choi, kem ly do. */
public record KycRejectedNotice(UUID accountId, String rejectionReason) {
}
