package vn.taskconnect.task.api.event;

import java.util.UUID;

/**
 * Mot loi moi truc tiep vua tu dong het han vi Tasker im lang (tien trinh nen
 * TaskApplicationService.sweepExpiredInvites()). Module Notification lang nghe de bao POSTER
 * biet (UC17, xem ADR-005) - cung ly do voi EscrowPaymentExpiredEvent: luong "het han" khong
 * co ai bam gi ca, neu khong bao thi Poster cu tuong van con nguoi dang can nhac loi moi.
 *
 * <p>CHI bao Poster: Tasker khong lam gi (va co the chu dong khong muon nhan viec do) nen mot
 * thong bao "loi moi cua ban da het han" khong mang lai hanh dong nao cho ho.
 */
public record TaskInviteExpiredEvent(UUID applicationId, UUID taskId, UUID posterId, UUID taskerId) {
}
