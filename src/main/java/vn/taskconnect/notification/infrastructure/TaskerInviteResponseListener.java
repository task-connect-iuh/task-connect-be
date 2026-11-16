package vn.taskconnect.notification.infrastructure;

import java.util.UUID;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;
import vn.taskconnect.matching.api.event.TaskerInviteAcceptedEvent;
import vn.taskconnect.matching.api.event.TaskerInviteDeclinedEvent;
import vn.taskconnect.notification.api.NotificationFacade;
import vn.taskconnect.notification.api.dto.TaskerInviteAcceptedNotice;
import vn.taskconnect.notification.api.dto.TaskerInviteDeclinedNotice;
import vn.taskconnect.task.api.TaskFacade;
import vn.taskconnect.user.api.UserFacade;
import vn.taskconnect.user.api.dto.UserProfileSummary;

/** Cau noi giua su kien cua Matching (Tasker vua chap nhan/tu choi loi moi truc tiep) va viec ghi 1 dong notification_items bao Poster - xem ADR-005. */
@Component
class TaskerInviteResponseListener {

    private final NotificationFacade notificationFacade;
    private final TaskFacade taskFacade;
    private final UserFacade userFacade;

    TaskerInviteResponseListener(NotificationFacade notificationFacade, TaskFacade taskFacade, UserFacade userFacade) {
        this.notificationFacade = notificationFacade;
        this.taskFacade = taskFacade;
        this.userFacade = userFacade;
    }

    /** Tasker vua chap nhan loi moi - bao Poster rang cong viec da duoc giao. */
    @Async("notificationExecutor")
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    void on(TaskerInviteAcceptedEvent event) {
        notificationFacade.notifyTaskerInviteAccepted(new TaskerInviteAcceptedNotice(event.posterId(), event.taskId(),
                event.applicationId(), resolveTaskTitle(event.taskId()), resolveTaskerName(event.taskerId())));
    }

    /** Tasker vua tu choi loi moi - bao Poster de co the moi nguoi khac. */
    @Async("notificationExecutor")
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    void on(TaskerInviteDeclinedEvent event) {
        notificationFacade.notifyTaskerInviteDeclined(new TaskerInviteDeclinedNotice(event.posterId(), event.taskId(),
                resolveTaskTitle(event.taskId()), resolveTaskerName(event.taskerId())));
    }

    /** Tieu de task de dua vao noi dung thong bao, roi ve cau chung chung neu khong doc duoc. */
    private String resolveTaskTitle(UUID taskId) {
        return taskFacade.findTask(taskId).map(t -> t.title()).orElse("một công việc");
    }

    /** Ten hien thi cua Tasker, roi ve cau chung chung neu chua co ho so. */
    private String resolveTaskerName(UUID taskerId) {
        return userFacade.findProfile(taskerId).map(UserProfileSummary::fullName).orElse("Một Tasker");
    }
}
