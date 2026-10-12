package vn.taskconnect.task.infrastructure;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Clock;
import java.time.Instant;
import java.util.UUID;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import vn.taskconnect.task.entity.TaskProcessedMessage;
import vn.taskconnect.task.repository.TaskProcessedMessageRepository;
import vn.taskconnect.task.service.TaskApplicationService;

/**
 * Nhan PaymentHeld/PaymentFailed tu module Payment (RabbitMQ noi bo, xem
 * .claude/rules/13-async-messaging.md) - dat o module Task (KHAC voi danh muc goc cua
 * 00-architecture.md liet ke consumer la Booking) vi TaskApplicationService la noi DUY NHAT co
 * san toan bo logic "Chon nguoi nay" (task.assignTo(), cascade REJECTED_AUTO, 2 thong bao chat)
 * can tai su dung khi escrow duoc xac nhan bat dong bo - dat o Booking se phai tach logic nay
 * sang TaskFacade, nhung TaskFacadeImpl KHONG duoc phep phu thuoc ChatFacade (ChatServiceImpl da
 * phu thuoc nguoc lai TaskFacade - vong tron bean, cung quy tac da phat hien Round B3, xem
 * Javadoc BookingFacadeImpl). Day la ADDENDUM so voi danh muc goc, ghi ro o
 * docs/PROGRESS-PAYMENT-MODULE.md.
 *
 * <p>Hop dong JSON khop {@code PaymentHeldEventPayload}/{@code PaymentFailedEventPayload} ben
 * module Payment ({@code bookingId}, {@code occurredAt}) - DTO RIENG o day, khong import class
 * cua module Payment (hop dong qua thong diep, khong phai qua api/dto Java, xem Javadoc 2 class
 * do o payment.infrastructure).
 */
@Component
class PaymentEscrowEventConsumer {

    private static final String QUEUE_HELD = "taskconnect.payment.held";
    private static final String QUEUE_FAILED = "taskconnect.payment.failed";

    private final TaskApplicationService applicationService;
    private final TaskProcessedMessageRepository processedMessageRepository;
    private final ObjectMapper objectMapper;
    private final Clock clock;

    PaymentEscrowEventConsumer(TaskApplicationService applicationService,
            TaskProcessedMessageRepository processedMessageRepository, ObjectMapper objectMapper, Clock clock) {
        this.applicationService = applicationService;
        this.processedMessageRepository = processedMessageRepository;
        this.objectMapper = objectMapper;
        this.clock = clock;
    }

    /**
     * PaymentHeld - PENDING_ESCROW -> CONFIRMED that su. Dedupe qua task_processed_messages
     * TRUOC (insert CUNG transaction voi finalizeAfterEscrowHeld() - 2 method @Transactional
     * khac bean nen join dung 1 transaction, khong phai self-invocation) - that bai (nghiep vu
     * nem loi) thi ROLLBACK CA dong dedupe, RabbitMQ requeue + retry co backoff (toi da 5 lan,
     * xem PaymentRabbitConfig.rabbitListenerContainerFactory) de thu lai dung nghia at-least-once,
     * vuot qua day sang hang doi chet (DLQ) de kiem tra thu cong. saveAndFlush() + bat
     * DataIntegrityViolationException phong truong hop RabbitMQ (hiem, vd tang concurrency sau
     * nay) giao cung 1 message cho 2 luong xu ly gan nhu dong thoi - PK trung thi coi nhu ben kia
     * da/dang xu ly, bo qua, khong nem loi tiep.
     */
    @RabbitListener(queues = QUEUE_HELD)
    @Transactional
    public void onPaymentHeld(Message message) {
        UUID messageId = messageIdOf(message);
        if (processedMessageRepository.existsById(messageId)) {
            return;
        }
        try {
            processedMessageRepository.saveAndFlush(TaskProcessedMessage.of(messageId, clock.instant()));
        } catch (DataIntegrityViolationException e) {
            return;
        }
        PaymentEscrowMessage payload = parse(message);
        applicationService.finalizeAfterEscrowHeld(payload.bookingId());
    }

    /** PaymentFailed - PENDING_ESCROW -> CANCELLED (het han thanh toan). Cung co che dedupe voi onPaymentHeld(). */
    @RabbitListener(queues = QUEUE_FAILED)
    @Transactional
    public void onPaymentFailed(Message message) {
        UUID messageId = messageIdOf(message);
        if (processedMessageRepository.existsById(messageId)) {
            return;
        }
        try {
            processedMessageRepository.saveAndFlush(TaskProcessedMessage.of(messageId, clock.instant()));
        } catch (DataIntegrityViolationException e) {
            return;
        }
        PaymentEscrowMessage payload = parse(message);
        applicationService.cancelAfterEscrowFailed(payload.bookingId());
    }

    private UUID messageIdOf(Message message) {
        String messageId = message.getMessageProperties().getMessageId();
        if (messageId == null) {
            throw new IllegalStateException("Thong diep PaymentHeld/PaymentFailed thieu messageId - khong the dedupe.");
        }
        return UUID.fromString(messageId);
    }

    private PaymentEscrowMessage parse(Message message) {
        try {
            return objectMapper.readValue(message.getBody(), PaymentEscrowMessage.class);
        } catch (Exception e) {
            throw new IllegalStateException("Khong parse duoc payload PaymentHeld/PaymentFailed.", e);
        }
    }

    /** Ban sao RIENG (phia Task) cua PaymentHeldEventPayload/PaymentFailedEventPayload ben module Payment - xem Javadoc class. */
    private record PaymentEscrowMessage(UUID bookingId, Instant occurredAt) {
    }
}
