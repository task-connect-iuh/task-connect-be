package vn.taskconnect.notification.api.dto;

import java.util.UUID;

/** Du lieu de bao Tasker biet Poster vua mo khieu nai cho booking cua minh (ComplaintFacadeImpl.fileComplaint()). */
public record ComplaintFiledNotice(UUID taskerId, UUID complaintId) {
}
