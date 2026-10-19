package vn.taskconnect.payment.infrastructure;

import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.JpaRepository;

/** Truy xuat du lieu bang payment_outbox_messages - chi dung noi bo boi OutboxPublisher (package-private, module khac khong duoc inject truc tiep). */
interface PaymentOutboxMessageRepository extends JpaRepository<PaymentOutboxMessage, UUID> {

    /**
     * Toi da N dong chua publish VA chua bo cuoc (failedAt null), cu nhat truoc - OutboxPublisher.
     * pollUnpublished() quet dinh ky qua Task. Loai tru failedAt khac null (da het nguong thu lai,
     * xem PaymentOutboxMessage.recordFailure()) - dung vai tro tuong duong "khong con nam trong
     * hang doi chinh nua" cua Dead Letter Queue cu, tranh spam retry vo han.
     */
    List<PaymentOutboxMessage> findByPublishedAtIsNullAndFailedAtIsNullOrderByCreatedAtAsc(Limit limit);
}
