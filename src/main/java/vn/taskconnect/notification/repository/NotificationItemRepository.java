package vn.taskconnect.notification.repository;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;
import vn.taskconnect.notification.api.NotificationRecipientRole;
import vn.taskconnect.notification.api.NotificationType;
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

    /** Chip "Dang viec"/"Nhan viec" - moi thong bao cua 1 tai khoan o dung 1 vai tro, moi nhat truoc. */
    Page<NotificationItem> findByRecipientAccountIdAndRecipientRoleOrderByCreatedAtDesc(UUID recipientAccountId,
            NotificationRecipientRole recipientRole, Pageable pageable);

    /** Chip vai tro ket hop "Chua doc" - loc them readAt IS NULL. */
    Page<NotificationItem> findByRecipientAccountIdAndRecipientRoleAndReadAtIsNullOrderByCreatedAtDesc(
            UUID recipientAccountId, NotificationRecipientRole recipientRole, Pageable pageable);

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

    /** Dong CHUA DOC moi nhat cung nguoi nhan + loai + task - ung vien de gop them su kien (nhom "A va N nguoi khac"). */
    Optional<NotificationItem> findFirstByRecipientAccountIdAndTypeAndTaskIdAndReadAtIsNullOrderByCreatedAtDesc(
            UUID recipientAccountId, NotificationType type, UUID taskId);

    /** Dong CHUA DOC moi nhat cung nguoi nhan + loai + don ung tuyen - ung vien de thay bang ban moi nhat. */
    Optional<NotificationItem> findFirstByRecipientAccountIdAndTypeAndApplicationIdAndReadAtIsNullOrderByCreatedAtDesc(
            UUID recipientAccountId, NotificationType type, UUID applicationId);

    /**
     * Ghi de 1 dong thanh noi dung da gop - nguyen tu (compare-and-set): chi thanh cong (tra 1) khi dong
     * van CHUA DOC va groupCount van la expectedCount luc doc, nen khong mat su kien neu 2 luong cung
     * gop 1 luc hoac nguoi dung vua doc xong. Tra 0 thi nguoi goi doc lai/tao dong moi. createdAt duoc
     * dat thanh now de dong noi len dau danh sach.
     */
    @Transactional
    @Modifying
    @Query("update NotificationItem n set n.title = :title, n.body = :body, n.applicationId = :applicationId, "
            + "n.chatMessageId = :chatMessageId, n.groupCount = :newCount, n.createdAt = :now "
            + "where n.id = :id and n.readAt is null and n.groupCount = :expectedCount")
    int mergeIfStillUnread(@Param("id") UUID id, @Param("expectedCount") int expectedCount,
            @Param("newCount") int newCount, @Param("title") String title, @Param("body") String body,
            @Param("applicationId") UUID applicationId, @Param("chatMessageId") UUID chatMessageId,
            @Param("now") Instant now);

    /** Danh dau da doc moi thong bao chua doc cung nguoi nhan + loai + don - dung khi 1 su kien moi lam thong bao cu het y nghia. */
    @Transactional
    @Modifying
    @Query("update NotificationItem n set n.readAt = :now where n.recipientAccountId = :recipientAccountId "
            + "and n.type = :type and n.applicationId = :applicationId and n.readAt is null")
    int markReadByApplication(@Param("recipientAccountId") UUID recipientAccountId,
            @Param("type") NotificationType type, @Param("applicationId") UUID applicationId,
            @Param("now") Instant now);
}
