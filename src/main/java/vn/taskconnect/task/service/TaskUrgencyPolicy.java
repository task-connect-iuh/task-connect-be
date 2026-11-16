package vn.taskconnect.task.service;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import org.springframework.stereotype.Component;
import vn.taskconnect.admin.api.AdminFacade;
import vn.taskconnect.common.time.AppTimeZone;

/**
 * Quy tac "viec gap" (quyet dinh nguoi dung 2026-11-15): viec la gap khi gio hen nam trong CUNG NGAY (gio Viet Nam)
 * voi luc dang, HOAC cach luc dang khong qua task_urgent_window_hours (mac dinh 6 gio, tham so he thong, khong
 * hardcode). Vi du dang 8h sang, hen 20h cung ngay van la gap. Gio hen toi thieu van la task_min_lead_minutes (3 gio)
 * cho moi viec nen khoang gap thuc te la tu 3 gio tro len. Tinh 1 lan luc dang viec va luc Poster doi gio hen roi
 * luu thanh co Task.urgent - khong tinh lai theo thoi gian, nen viec dang xa roi tien sat ngay khong tu thanh gap.
 */
@Component
class TaskUrgencyPolicy {

    private final AdminFacade adminFacade;

    TaskUrgencyPolicy(AdminFacade adminFacade) {
        this.adminFacade = adminFacade;
    }

    /** true neu scheduledAt (khac null) cung ngay Viet Nam voi now hoac khong qua now + task_urgent_window_hours. */
    boolean isUrgent(Instant scheduledAt, Instant now) {
        if (scheduledAt == null) {
            return false;
        }
        LocalDate postedDay = now.atZone(AppTimeZone.VIETNAM).toLocalDate();
        LocalDate scheduledDay = scheduledAt.atZone(AppTimeZone.VIETNAM).toLocalDate();
        if (postedDay.equals(scheduledDay)) {
            return true;
        }
        return !scheduledAt.isAfter(now.plus(Duration.ofHours(adminFacade.getTaskUrgentWindowHours())));
    }
}
