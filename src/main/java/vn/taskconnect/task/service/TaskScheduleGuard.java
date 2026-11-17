package vn.taskconnect.task.service;

import java.time.Duration;
import java.time.Instant;
import org.springframework.stereotype.Component;
import vn.taskconnect.admin.api.AdminFacade;
import vn.taskconnect.common.exception.BusinessException;
import vn.taskconnect.common.exception.ErrorCode;

/**
 * Rang buoc gio hen cua viec con OPEN (quyet dinh nguoi dung 2026-11-13): gio hen phai cach thoi diem
 * thuc hien hanh dong (dang viec, sua gio, chon Tasker) it nhat admin.system_parameters.task_min_lead_minutes
 * (mac dinh 180 phut) de Tasker kip thanh toan/chuan bi/di chuyen; viec da qua gio hen thi khong nhan them
 * ung tuyen. CHI ap dung cho viec OPEN - viec da ASSIGNED giu nguyen (khong rang buoc, khong het han), nen
 * cac noi goi chi goi guard nay o nhanh OPEN. Gom 1 cho de TaskService/TaskApplicationService/TaskFacadeImpl
 * dung chung mot dinh nghia, khong lech nguong giua cac luong.
 */
@Component
class TaskScheduleGuard {

    private final AdminFacade adminFacade;

    TaskScheduleGuard(AdminFacade adminFacade) {
        this.adminFacade = adminFacade;
    }

    /**
     * 409 SCHEDULED_AT_TOO_SOON neu scheduledAt (khac null) som hon now + task_min_lead_minutes. scheduledAt
     * null (thoa thuan gio) khong bi rang buoc o day - viec chon Tasker da chan rieng bang MISSING_SCHEDULED_AT.
     */
    void requireLeadTime(Instant scheduledAt, Instant now) {
        if (scheduledAt == null) {
            return;
        }
        long leadMinutes = adminFacade.getTaskMinLeadMinutes();
        if (scheduledAt.isBefore(now.plus(Duration.ofMinutes(leadMinutes)))) {
            throw new BusinessException(ErrorCode.SCHEDULED_AT_TOO_SOON,
                    "Giờ hẹn phải cách hiện tại ít nhất " + formatLead(leadMinutes) + ". Hãy chọn giờ hẹn muộn hơn.");
        }
    }

    /** 409 TASK_OVERDUE neu scheduledAt (khac null) da toi/qua - viec qua gio hen khong nhan them ung tuyen/loi moi. */
    void requireNotOverdue(Instant scheduledAt, Instant now) {
        if (scheduledAt != null && !scheduledAt.isAfter(now)) {
            throw new BusinessException(ErrorCode.TASK_OVERDUE);
        }
    }

    /** "3 giờ" khi chan gio tron, nguoc lai "N phút" - de thong bao loi doc tu nhien theo gia tri tham so. */
    private static String formatLead(long minutes) {
        return minutes >= 60 && minutes % 60 == 0 ? (minutes / 60) + " giờ" : minutes + " phút";
    }
}
