package vn.taskconnect.notification.api.dto;

import java.util.UUID;

/**
 * Du lieu de bao Poster biet lan chon ung vien vua roi da bi huy vi khong chuyen khoan giu tien kip
 * han. applicationId van gui kem de FE deep-link ve dung the ung vien (sau V138 Poster co the chon
 * lai chinh ung vien do), taskTitle de tieu de thong bao doc duoc ma khong phai truy van them.
 */
public record EscrowPaymentExpiredNotice(UUID posterId, UUID taskId, UUID applicationId, String taskTitle) {
}
