package vn.taskconnect.notification.api.dto;

import java.util.UUID;

/**
 * Du lieu de bao mot ben biet vua duoc ben kia gui danh gia - ban than diem/noi dung CHUA chac
 * da hien ngay (chi cong khai khi ca hai cung gui, xem ReviewVisibilityStatus), nen body chi
 * nhac "gui danh gia cua ban de xem noi dung", khong lo diem so.
 */
public record ReviewReceivedNotice(UUID revieweeId, UUID applicationId, String reviewerName) {
}
