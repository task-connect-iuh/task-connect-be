package vn.taskconnect.notification.infrastructure;

import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;
import vn.taskconnect.auth.api.AuthFacade;
import vn.taskconnect.auth.api.dto.AccountSummary;
import vn.taskconnect.notification.api.NotificationFacade;
import vn.taskconnect.notification.api.dto.TaskInviteNotice;
import vn.taskconnect.task.api.TaskFacade;
import vn.taskconnect.task.api.event.TaskInviteCreatedEvent;
import vn.taskconnect.user.api.UserFacade;
import vn.taskconnect.user.api.dto.UserProfileSummary;

/**
 * Cau noi giua su kien cua Task (Poster vua moi truc tiep 1 Tasker) va module Notification -
 * thay cho TaskerInviteCreatedListener cua module Matching (da xoa 2026-11-16 cung luong moi
 * trung lap). AFTER_COMMIT + Async cung ly do voi cac listener khac: chi bao sau khi loi moi
 * chac chan nam trong DB, va SMTP khong nam trong transaction nghiep vu.
 *
 * <p>Day la listener DUY NHAT cua nhom invite phai doc email that qua AuthFacade - loai
 * TASK_INVITE_RECEIVED gui kem email (xem NotificationFacadeImpl.notifyTaskInviteReceived()).
 * Khong tim duoc tai khoan thi KHONG bo qua ca thong bao nhu ban cu da lam: van ghi dong
 * notification trong app voi email null, chi mat phan email.
 */
@Component
class TaskInviteCreatedListener {

    private final NotificationFacade notificationFacade;
    private final AuthFacade authFacade;
    private final TaskFacade taskFacade;
    private final UserFacade userFacade;

    TaskInviteCreatedListener(NotificationFacade notificationFacade, AuthFacade authFacade, TaskFacade taskFacade,
            UserFacade userFacade) {
        this.notificationFacade = notificationFacade;
        this.authFacade = authFacade;
        this.taskFacade = taskFacade;
        this.userFacade = userFacade;
    }

    @Async("notificationExecutor")
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    void on(TaskInviteCreatedEvent event) {
        String taskTitle = taskFacade.findTask(event.taskId()).map(t -> t.title()).orElse("một công việc");
        String posterName = userFacade.findProfile(event.posterId()).map(UserProfileSummary::fullName)
                .orElse("Một người đăng việc");
        String email = authFacade.findAccount(event.taskerId()).map(AccountSummary::email).orElse(null);
        notificationFacade.notifyTaskInviteReceived(new TaskInviteNotice(event.taskerId(), email, event.taskId(),
                event.applicationId(), taskTitle, posterName));
    }
}
