package vn.taskconnect.payment.infrastructure;

import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.JpaRepository;

/** Truy xuat du lieu bang payment_outbox_messages - chi dung noi bo boi OutboxPublisher/PaymentOutboxRelayJob. */
interface PaymentOutboxMessageRepository extends JpaRepository<PaymentOutboxMessage, UUID> {

    /** Toi da 50 dong chua publish, cu nhat truoc - PaymentOutboxRelayJob quet dinh ky. */
    List<PaymentOutboxMessage> findByPublishedAtIsNullOrderByCreatedAtAsc(Limit limit);
}
