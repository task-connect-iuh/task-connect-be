package vn.taskconnect.notification.service;

import java.util.EnumSet;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Component;
import vn.taskconnect.notification.api.NotificationRecipientRole;
import vn.taskconnect.notification.api.NotificationType;
import vn.taskconnect.task.api.TaskFacade;

/**
 * Xac dinh vai tro (Poster/Tasker) cua nguoi nhan 1 thong bao luc ghi (cot recipient_role, V100).
 * Phan lon loai thong bao chi gui cho 1 phia nen suy thang tu NotificationType; nhom con lai
 * (de xuat gia, de xuat doi gio, danh gia, viec da dong) gui cho CA 2 phia voi cung 1 type nen phai
 * so nguoi nhan voi Poster cua task qua TaskFacade. Khi khong tra cuu duoc (task/don khong con) thi
 * tra null - dong van duoc ghi, chi khong hien nhan/khong lot vao bo loc vai tro.
 */
@Component
class RecipientRoleResolver {

    /** Cac loai luon gui cho Poster chu task. */
    private static final Set<NotificationType> POSTER_TYPES = EnumSet.of(
            NotificationType.TASK_APPLICATION_CREATED,
            NotificationType.BOOKING_REPORTED_COMPLETED,
            NotificationType.TASK_APPLICATION_WITHDRAWN,
            NotificationType.TASK_TIME_RECONFIRMED,
            NotificationType.TASK_REJECTED_BY_ADMIN,
            NotificationType.TASK_OVERDUE,
            NotificationType.BOOKING_TASKER_MOVING,
            NotificationType.BOOKING_TASKER_ARRIVED,
            NotificationType.EXTRA_COST_SUBMITTED,
            NotificationType.BOOKING_CANCELLED_NO_SHOW,
            NotificationType.BOOKING_CANCELLED_MID_JOB);

    /** Cac loai luon gui cho Tasker (gom ca KYC/chung chi - chi Tasker moi nop). */
    private static final Set<NotificationType> TASKER_TYPES = EnumSet.of(
            NotificationType.TASK_ASSIGNED,
            NotificationType.EXTRA_COST_APPROVED,
            NotificationType.BOOKING_COMPLETED,
            NotificationType.PAYMENT_RELEASED,
            NotificationType.TASK_CANCELLED,
            NotificationType.TASK_OVERDUE_APPLICANT,
            NotificationType.TASK_URGENT_NEW,
            NotificationType.TASK_TIME_CHANGED_NEEDS_RECONFIRM,
            NotificationType.TASK_APPLICATION_REJECTED,
            NotificationType.TASK_APPLICATION_REJECTED_AUTO,
            NotificationType.TASK_APPLICATION_REJECTED_BY_ADMIN,
            NotificationType.KYC_APPROVED,
            NotificationType.KYC_REJECTED,
            NotificationType.CERTIFICATION_APPROVED,
            NotificationType.CERTIFICATION_REJECTED,
            NotificationType.EXTRA_COST_REJECTED,
            NotificationType.BOOKING_NO_SHOW_WARNING,
            NotificationType.TASKER_VIOLATION_RECORDED);

    private final TaskFacade taskFacade;

    RecipientRoleResolver(TaskFacade taskFacade) {
        this.taskFacade = taskFacade;
    }

    /**
     * Vai tro cua recipientAccountId trong giao dich cua thong bao nay. Loai co dinh tra ngay; loai gui
     * 2 phia thi tim posterId (uu tien qua taskId, khong co thi qua applicationId - REVIEW_RECEIVED khong
     * kem taskId) roi so voi nguoi nhan. Tra null neu khong tra cuu duoc.
     */
    NotificationRecipientRole resolve(NotificationType type, UUID recipientAccountId, UUID taskId,
            UUID applicationId) {
        if (POSTER_TYPES.contains(type)) {
            return NotificationRecipientRole.POSTER;
        }
        if (TASKER_TYPES.contains(type)) {
            return NotificationRecipientRole.TASKER;
        }
        UUID posterId = null;
        if (taskId != null) {
            posterId = taskFacade.findTask(taskId).map(t -> t.posterId()).orElse(null);
        }
        if (posterId == null && applicationId != null) {
            posterId = taskFacade.getApplicationParties(applicationId).map(p -> p.posterId()).orElse(null);
        }
        if (posterId == null) {
            return null;
        }
        return posterId.equals(recipientAccountId) ? NotificationRecipientRole.POSTER
                : NotificationRecipientRole.TASKER;
    }
}
