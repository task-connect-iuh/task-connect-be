package vn.taskconnect.notification.api.dto;

import java.util.UUID;

/** Du lieu de bao Tasker biet mot batch "Chi phi phat sinh" do ho dang vua duoc Poster duyet. */
public record ExtraCostApprovedNotice(UUID taskerId, UUID taskId, UUID applicationId, String taskTitle,
        long minAmount, long maxAmount) {
}
