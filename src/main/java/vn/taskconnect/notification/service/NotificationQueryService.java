package vn.taskconnect.notification.service;

import java.time.Clock;
import java.time.Instant;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.taskconnect.common.exception.BusinessException;
import vn.taskconnect.common.exception.ErrorCode;
import vn.taskconnect.notification.api.NotificationRecipientRole;
import vn.taskconnect.notification.dto.response.NotificationItemResponse;
import vn.taskconnect.notification.entity.NotificationItem;
import vn.taskconnect.notification.repository.NotificationItemRepository;

/**
 * Nghiep vu doc trang "Thong bao" (UC17) - CHI noi bo module Notification goi (controller trong
 * chinh module nay), khac NotificationFacade (be mat cong khai cho module khac GHI thong bao
 * moi). Khong module nao khac can doc thong bao thay nguoi dung, nen khong dua logic nay vao
 * Facade.
 */
@Service
public class NotificationQueryService {

    private final NotificationItemRepository itemRepository;
    private final Clock clock;

    public NotificationQueryService(NotificationItemRepository itemRepository, Clock clock) {
        this.itemRepository = itemRepository;
        this.clock = clock;
    }

    /**
     * Trang "Tat ca" hoac "Chua doc" cua chinh tai khoan dang goi, moi nhat truoc. role khac null thi
     * chi lay thong bao gui cho tai khoan o dung vai tro do (chip "Dang viec"/"Nhan viec"); dong cu
     * khong xac dinh duoc vai tro (recipient_role NULL) chi hien khi khong loc.
     */
    @Transactional(readOnly = true)
    public Page<NotificationItemResponse> list(UUID accountId, boolean unreadOnly, NotificationRecipientRole role,
            Pageable pageable) {
        Page<NotificationItem> page;
        if (role != null) {
            page = unreadOnly
                    ? itemRepository.findByRecipientAccountIdAndRecipientRoleAndReadAtIsNullOrderByCreatedAtDesc(
                            accountId, role, pageable)
                    : itemRepository.findByRecipientAccountIdAndRecipientRoleOrderByCreatedAtDesc(accountId, role,
                            pageable);
        } else {
            page = unreadOnly
                    ? itemRepository.findByRecipientAccountIdAndReadAtIsNullOrderByCreatedAtDesc(accountId, pageable)
                    : itemRepository.findByRecipientAccountIdOrderByCreatedAtDesc(accountId, pageable);
        }
        return page.map(this::toResponse);
    }

    /** So badge chuong hien tai cua chinh tai khoan dang goi. */
    @Transactional(readOnly = true)
    public long unreadCount(UUID accountId) {
        return itemRepository.countByRecipientAccountIdAndReadAtIsNull(accountId);
    }

    /** Danh dau 1 thong bao da doc - 404 NOTIFICATION_NOT_FOUND neu khong ton tai hoac khong thuoc ve accountId nay. */
    @Transactional
    public void markRead(UUID accountId, UUID notificationId) {
        NotificationItem item = itemRepository.findByIdAndRecipientAccountId(notificationId, accountId)
                .orElseThrow(() -> new BusinessException(ErrorCode.NOTIFICATION_NOT_FOUND));
        item.markRead(clock.instant());
    }

    /** Danh dau toan bo thong bao chua doc cua chinh tai khoan dang goi thanh da doc ("Danh dau da doc het" trong mockup). */
    @Transactional
    public void markAllRead(UUID accountId) {
        itemRepository.markAllReadForRecipient(accountId, clock.instant());
    }

    private NotificationItemResponse toResponse(NotificationItem item) {
        return new NotificationItemResponse(item.getId(), item.getType(), item.getRecipientRole(), item.getTitle(),
                item.getBody(), item.getTaskId(), item.getApplicationId(), item.getChatMessageId(),
                item.getComplaintId(), item.isMoneyRelated(), item.getReadAt() != null, item.getCreatedAt());
    }
}
