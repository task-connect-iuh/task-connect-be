package vn.taskconnect.payment.infrastructure;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Clock;
import java.util.UUID;
import org.springframework.stereotype.Component;

/**
 * Ghi 1 dong outbox trong CUNG transaction voi ban ghi nghiep vu dang goi no (xem Javadoc
 * PaymentOutboxMessage) - BAT BUOC goi tu ben trong mot @Transactional dang mo cua caller, lop
 * nay khong tu mo transaction rieng. Cam goi rabbitTemplate.convertAndSend() truc tiep trong
 * service nghiep vu (.claude/rules/13-async-messaging.md) - moi lan publish PHAI di qua day.
 */
@Component
public class OutboxPublisher {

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
}
