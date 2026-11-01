package vn.taskconnect.notification.infrastructure;

import java.util.UUID;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;
import vn.taskconnect.notification.api.NotificationFacade;
import vn.taskconnect.notification.api.dto.ExtraCostRejectedNotice;
import vn.taskconnect.notification.api.dto.ExtraCostSubmittedNotice;
import vn.taskconnect.task.api.TaskFacade;
import vn.taskconnect.task.api.event.ExtraCostRejectedEvent;
import vn.taskconnect.task.api.event.ExtraCostSubmittedEvent;
import vn.taskconnect.user.api.UserFacade;
import vn.taskconnect.user.api.dto.UserProfileSummary;

/** Cau noi giua su kien cua Task (Tasker gui / Poster tu choi 1 batch Chi phi phat sinh) va viec ghi 1 dong notification_items cho ben con lai - xem ADR-005. */
@Component
class ExtraCostReviewListener {

    private final NotificationFacade notificationFacade;
    private final TaskFacade taskFacade;
    private final UserFacade userFacade;

    ExtraCostReviewListener(NotificationFacade notificationFacade, TaskFacade taskFacade, UserFacade userFacade) {
        this.notificationFacade = notificationFacade;
        this.taskFacade = taskFacade;
        this.userFacade = userFacade;
    }

    /** Tasker vua gui batch can duyet - bao Poster chu task. */
    @Async("notificationExecutor")
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    void on(ExtraCostSubmittedEvent event) {
        notificationFacade.notifyExtraCostSubmitted(new ExtraCostSubmittedNotice(event.posterId(), event.taskId(),
                event.applicationId(), resolveTaskTitle(event.taskId()), resolveName(event.taskerId(), "Tasker"),
                event.amount()));
    }

    /** Poster vua tu choi batch - bao Tasker da gui. */
    @Async("notificationExecutor")
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    void on(ExtraCostRejectedEvent event) {
        notificationFacade.notifyExtraCostRejected(new ExtraCostRejectedNotice(event.taskerId(), event.taskId(),
                event.applicationId(), resolveTaskTitle(event.taskId()), resolveName(event.posterId(), "Người đăng"),
                event.amount()));
    }

    /** Tieu de task de dua vao noi dung thong bao, roi ve cau chung chung neu khong doc duoc. */
    private String resolveTaskTitle(UUID taskId) {
        return taskFacade.findTask(taskId).map(t -> t.title()).orElse("một công việc");
    }

    /** Ten hien thi cua mot tai khoan, roi ve gia tri mac dinh neu chua co ho so. */
    private String resolveName(UUID accountId, String fallback) {
        return userFacade.findProfile(accountId).map(UserProfileSummary::fullName).orElse(fallback);
    }
}
