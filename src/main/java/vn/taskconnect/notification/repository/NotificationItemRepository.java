package vn.taskconnect.notification.repository;

import java.time.Instant;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import vn.taskconnect.notification.entity.NotificationItem;

/**
 * Truy xuat du lieu bang notification_items. Chi module Notification duoc inject truc tiep
 * repository nay - module khac khong doc thong bao truc tiep (khong co nhu cau, UC17 chi co
 * controller/FE cua chinh nguoi nhan goi toi).
 */
public interface NotificationItemRepository extends JpaRepository<NotificationItem, UUID> {

    /** Trang "Tat ca" - moi thong bao cua 1 tai khoan, moi nhat truoc. */
    Page<NotificationItem> findByRecipientAccountIdOrderByCreatedAtDesc(UUID recipientAccountId, Pageable pageable);

    /** Trang "Chua doc" - loc them readAt IS NULL. */
    Page<NotificationItem> findByRecipientAccountIdAndReadAtIsNullOrderByCreatedAtDesc(UUID recipientAccountId,
            Pageable pageable);

    /** So badge chuong - dung rieng (khong doc ca Page) de nhe cho goi lai thuong xuyen tu FE. */
    long countByRecipientAccountIdAndReadAtIsNull(UUID recipientAccountId);

    /** 1 thong bao PHAI thuoc ve dung recipientAccountId nay - dung cho markRead() tranh doc nham cua nguoi khac. */
    java.util.Optional<NotificationItem> findByIdAndRecipientAccountId(UUID id, UUID recipientAccountId);

    /**
     * Danh dau toan bo thong bao chua doc cua 1 tai khoan thanh da doc trong 1 cau UPDATE - nut
     * "Danh dau da doc het" trong mockup khong can doc tung dong len roi luu lai tung dong.
     */
    @Modifying
    @Query("update NotificationItem n set n.readAt = :now where n.recipientAccountId = :recipientAccountId and n.readAt is null")
    void markAllReadForRecipient(@Param("recipientAccountId") UUID recipientAccountId, @Param("now") Instant now);
}
