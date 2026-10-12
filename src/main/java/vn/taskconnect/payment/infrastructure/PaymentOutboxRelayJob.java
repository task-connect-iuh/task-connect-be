package vn.taskconnect.payment.infrastructure;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.util.List;
import java.util.UUID;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageBuilder;
import org.springframework.amqp.core.MessageProperties;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.data.domain.Limit;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Tien trinh chuyen tiep outbox -> RabbitMQ (.claude/rules/13-async-messaging.md: "Mot tien
 * trinh chuyen tiep doc bang outbox va day len broker"). Chay dinh ky qua {@code @Scheduled}
 * (TaskConnectApplication da bat {@code @EnableScheduling}). messageId cua moi thong diep AMQP
 * = id dong outbox - PaymentEscrowEventConsumer dung gia tri nay de dedupe (idempotent, xem
 * task_processed_messages).
 *
 * <p>Addendum (quyet dinh nguoi dung - sau khi ra soat rui ro): {@code rabbitTemplate.send()}
 * KHONG duoc goi ben trong 1 transaction DB dang mo (.claude/rules/14-payment-escrow.md "cam goi
 * API ben ngoai trong transaction dang mo" - RabbitMQ la "ben ngoai" du la ha tang noi bo).
 * {@link #relay()} vi vay KHONG con {@code @Transactional} bao het ca vong lap - doc danh sach
 * (tu quan ly transaction rieng cua Spring Data JPA), gui AMQP NGOAI transaction, roi
 * {@link #markPublished} mo 1 transaction RIENG, NGAN, chi cho buoc ghi {@code published_at} cua
 * DUNG 1 dong.
 */
@Component
class PaymentOutboxRelayJob {

    private static final int BATCH_SIZE = 50;

    private final PaymentOutboxMessageRepository repository;
    private final RabbitTemplate rabbitTemplate;
    private final PlatformTransactionManager transactionManager;
    private final Clock clock;

    PaymentOutboxRelayJob(PaymentOutboxMessageRepository repository, RabbitTemplate rabbitTemplate,
            PlatformTransactionManager transactionManager, Clock clock) {
        this.repository = repository;
        this.rabbitTemplate = rabbitTemplate;
        this.transactionManager = transactionManager;
        this.clock = clock;
    }

    /** Quet toi da 50 dong chua publish moi 2 giay, day tung dong len exchange taskconnect.payment roi danh dau publishedAt. */
    @Scheduled(fixedDelay = 2000)
    public void relay() {
        List<PaymentOutboxMessage> pending = repository
                .findByPublishedAtIsNullOrderByCreatedAtAsc(Limit.of(BATCH_SIZE));
        for (PaymentOutboxMessage outboxMessage : pending) {
            String routingKey = routingKeyFor(outboxMessage.getEventType());
            Message amqpMessage = MessageBuilder.withBody(outboxMessage.getPayload().getBytes(StandardCharsets.UTF_8))
                    .setContentType(MessageProperties.CONTENT_TYPE_JSON)
                    .setMessageId(outboxMessage.getId().toString())
                    .build();
            // Neu gui thanh cong nhung markPublished() ben duoi loi (vd DB tam thoi mat ket noi),
            // dong nay se duoc GUI LAI o lan quet sau (van publishedAt = null) - trung lap vo hai
            // vi consumer idempotent (task_processed_messages), khong phai mat thong diep.
            rabbitTemplate.send(PaymentRabbitConfig.EXCHANGE, routingKey, amqpMessage);
            markPublished(outboxMessage.getId());
        }
    }

    /** Mo 1 transaction NGAN rieng, chi danh dau publishedAt cho dung 1 dong - xem Javadoc class. */
    private void markPublished(UUID outboxMessageId) {
        new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
            repository.findById(outboxMessageId).ifPresent(message -> message.markPublished(clock.instant()));
        });
    }

    /** eventType (dat trong OutboxPublisher.publish()) -> routing key cua queue tuong ung - xem PaymentRabbitConfig. */
    private String routingKeyFor(String eventType) {
        return switch (eventType) {
            case "PaymentHeld" -> PaymentRabbitConfig.ROUTING_HELD;
            case "PaymentFailed" -> PaymentRabbitConfig.ROUTING_FAILED;
            default -> throw new IllegalStateException("Khong biet routing key cho eventType: " + eventType);
        };
    }
}
