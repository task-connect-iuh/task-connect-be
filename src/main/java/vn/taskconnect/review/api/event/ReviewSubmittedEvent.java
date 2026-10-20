package vn.taskconnect.review.api.event;

import java.util.UUID;

/**
 * Mot ben vua gui danh gia cho application nay (du da cong khai ngay hay con cho ben kia). Su
 * kien Spring noi bo trong cung tien trinh, khong qua RabbitMQ (xem ADR-005) - Review publish
 * (ReviewFacadeImpl.submit()), module Notification lang nghe de bao revieweeId biet - KHONG lo
 * diem so/noi dung (xem Javadoc ReviewReceivedNotice), dung ca khi danh gia con HIDDEN.
 */
public record ReviewSubmittedEvent(UUID applicationId, UUID reviewerId, UUID revieweeId) {
}
