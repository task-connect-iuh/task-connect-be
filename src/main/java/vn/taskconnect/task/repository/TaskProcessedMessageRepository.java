package vn.taskconnect.task.repository;

import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import vn.taskconnect.task.entity.TaskProcessedMessage;

/** Truy xuat du lieu bang task_processed_messages - chi dung boi PaymentEscrowEventConsumer. */
public interface TaskProcessedMessageRepository extends JpaRepository<TaskProcessedMessage, UUID> {
}
