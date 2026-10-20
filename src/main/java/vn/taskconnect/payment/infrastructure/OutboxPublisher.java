package vn.taskconnect.payment.infrastructure;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.Limit;
import org.springframework.stereotype.Component;
import vn.taskconnect.payment.api.dto.PendingEscrowEvent;

/**
 * Ghi 1 dong outbox trong CUNG transaction voi ban ghi nghiep vu dang goi no (xem Javadoc
 * PaymentOutboxMessage) - BAT BUOC goi tu ben trong mot @Transactional dang mo cua caller, lop
 * nay khong tu mo transaction rieng. Cam goi rabbitTemplate.convertAndSend() truc tiep trong
 * service nghiep vu (.claude/rules/13-async-messaging.md) - moi lan publish PHAI di qua day.
 *
 * <p>Addendum (quyet dinh nguoi dung 2026-10-15) - bo RabbitMQ (modular monolith chay 1 tien
 * trinh duy nhat, khong can broker mang de goi ham noi bo giua Payment va Task). Lop nay gio
 * kiem luon 2 viec truoc day thuoc ve PaymentOutboxRelayJob (DA XOA): doc danh sach dong outbox
 * chua xu ly (pollUnpublished()) va danh dau da xu ly xong (markPublished()) - goi qua
 * PaymentFacade.pollUnpublishedEscrowEvents()/markEscrowEventProcessed(), CHI module Task duoc
 * goi (xem PaymentEscrowEventPollingJob, thay the PaymentEscrowEventConsumer cu dua tren
 * @RabbitListener). Van giu nguyen bang payment_outbox_messages va co che ghi atomic voi ban ghi
 * nghiep vu - chi bo phan "van chuyen qua broker", KHONG bo phan dam bao atomic/durable/retry.
 *
 * <p>Addendum (V84, cung ngay, bao cao nguoi dung) - bo RabbitMQ lam mat luon gioi han "toi da 6
 * lan thu roi vao Dead Letter Queue" cua ban cu (RetryInterceptorBuilder). Khoi phuc lai dung
 * nguong do o day (MAX_ATTEMPTS) qua recordFailure() - Task module bao "lan nay that bai" qua
 * PaymentFacade.recordEscrowEventFailure(), KHONG tu quyet dinh khi nao bo cuoc (dung dong gon
 * policy nay o day, giong PayoutRetryPolicy da lam cho payout).
 */
@Component
public class OutboxPublisher {

    /** So lan thu toi da truoc khi coi 1 su kien la "bo cuoc" (failedAt) - khoi phuc dung nguong cua ban RabbitMQ cu (RetryInterceptorBuilder.maxAttempts(5), +1 lan dau = 6 tong). */
    private static final int MAX_ATTEMPTS = 6;

    private final PaymentOutboxMessageRepository repository;
    private final ObjectMapper objectMapper;
    private final Clock clock;

    public OutboxPublisher(PaymentOutboxMessageRepository repository, ObjectMapper objectMapper, Clock clock) {
        this.repository = repository;
        this.objectMapper = objectMapper;
        this.clock = clock;
    }

    /** Serialize payload thanh JSON phang roi ghi 1 dong outbox moi, chua publish. */
    public void publish(String aggregateType, UUID aggregateId, String eventType, Object payload) {
        String json;
        try {
            json = objectMapper.writeValueAsString(payload);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Khong serialize duoc payload outbox: " + eventType, e);
        }
        repository.save(PaymentOutboxMessage.pending(UUID.randomUUID(), aggregateType, aggregateId, eventType, json,
                clock.instant()));
    }

    /**
     * Doc toi da {@code limit} dong outbox chua xu ly VA chua bo cuoc (publishedAt null, failedAt
     * null), cu nhat truoc - giai ma san payload JSON thanh PendingEscrowEvent (chi can bookingId,
     * eventType deu dung chung 1 hinh dang {@code {bookingId, occurredAt}} du la PaymentHeld hay
     * PaymentFailed, xem Javadoc PaymentHeldEventPayload/PaymentFailedEventPayload). Goi tu
     * PaymentFacadeImpl.pollUnpublishedEscrowEvents() - module Task doc qua facade, khong duoc
     * inject repository nay truc tiep (cam xuyen module, xem 10-module-boundary.md).
     */
    public List<PendingEscrowEvent> pollUnpublished(int limit) {
        return repository.findByPublishedAtIsNullAndFailedAtIsNullOrderByCreatedAtAsc(Limit.of(limit)).stream()
                .map(this::toPendingEvent)
                .toList();
    }

    /** Danh dau 1 dong outbox da xu ly xong THANH CONG - goi tu PaymentFacadeImpl.markEscrowEventProcessed(). */
    public void markPublished(UUID messageId) {
        repository.findById(messageId).ifPresent(message -> message.markPublished(clock.instant()));
    }

    /**
     * Ghi nhan 1 lan thu xu ly su kien outbox that bai - goi tu PaymentFacadeImpl.
     * recordEscrowEventFailure() (Task module bao loi qua facade, khong tu quyet dinh nguong bo
     * cuoc). Qua MAX_ATTEMPTS lan thi dong nay bi loai khoi pollUnpublished() tu lan quet sau -
     * tuong duong "roi vao Dead Letter Queue" cua ban RabbitMQ cu, dung spam retry vo han.
     */
    public void recordFailure(UUID messageId, String errorMessage) {
        repository.findById(messageId)
                .ifPresent(message -> message.recordFailure(errorMessage, MAX_ATTEMPTS, clock.instant()));
    }

    /** Giai ma payload JSON (hinh dang chung {bookingId, occurredAt}) thanh PendingEscrowEvent. */
    private PendingEscrowEvent toPendingEvent(PaymentOutboxMessage message) {
        Instant occurredAt;
        UUID bookingId;
        try {
            PaymentHeldEventPayload parsed = objectMapper.readValue(message.getPayload(), PaymentHeldEventPayload.class);
            bookingId = parsed.bookingId();
            occurredAt = parsed.occurredAt();
        } catch (JsonProcessingException e) {
            throw new IllegalStateException(
                    "Khong parse duoc payload outbox id=" + message.getId() + " eventType=" + message.getEventType(),
                    e);
        }
        return new PendingEscrowEvent(message.getId(), bookingId, message.getEventType(), occurredAt);
    }
}
