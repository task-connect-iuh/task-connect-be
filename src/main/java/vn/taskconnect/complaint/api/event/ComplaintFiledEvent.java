package vn.taskconnect.complaint.api.event;

import java.util.UUID;

/**
 * Poster vua mo 1 khieu nai moi cho booking da COMPLETED (ComplaintFacadeImpl.fileComplaint()).
 * Su kien Spring noi bo trong cung tien trinh, khong qua RabbitMQ (xem ADR-005) - module
 * Notification lang nghe de bao Tasker bi khieu nai biet.
 */
public record ComplaintFiledEvent(UUID complaintId, UUID taskerId) {
}
