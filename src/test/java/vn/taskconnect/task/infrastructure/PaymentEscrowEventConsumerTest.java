package vn.taskconnect.task.infrastructure;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageProperties;
import org.springframework.dao.DataIntegrityViolationException;
import vn.taskconnect.task.entity.TaskProcessedMessage;
import vn.taskconnect.task.repository.TaskProcessedMessageRepository;
import vn.taskconnect.task.service.TaskApplicationService;

/**
 * Unit test (mock, khong RabbitMQ/DB thuc) cho PaymentEscrowEventConsumer - bao phu yeu cau
 * nguoi dung sau Checkpoint 4: RabbitMQ giao lai cung message_id khong duoc xu ly nghiep vu 2
 * lan (dedupe qua existsById VA qua UNIQUE constraint khi 2 luong nhan trung gan dong thoi).
 */
class PaymentEscrowEventConsumerTest {

    private static final Instant FIXED_NOW = Instant.parse("2026-10-12T10:00:00Z");
    private static final UUID BOOKING_ID = UUID.randomUUID();

    private final TaskApplicationService applicationService = mock(TaskApplicationService.class);
    private final TaskProcessedMessageRepository processedMessageRepository = mock(TaskProcessedMessageRepository.class);
    private final ObjectMapper objectMapper = new ObjectMapper().registerModule(new JavaTimeModule());
    private final Clock clock = Clock.fixed(FIXED_NOW, ZoneOffset.UTC);
    private final PaymentEscrowEventConsumer consumer = new PaymentEscrowEventConsumer(applicationService,
            processedMessageRepository, objectMapper, clock);

    @Test
    void should_finalizeBookingExactlyOnce_when_heldMessageReceivedFirstTime() {
        UUID messageId = UUID.randomUUID();
        when(processedMessageRepository.existsById(messageId)).thenReturn(false);
        when(processedMessageRepository.saveAndFlush(any(TaskProcessedMessage.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        consumer.onPaymentHeld(heldMessage(messageId));

        verify(applicationService).finalizeAfterEscrowHeld(BOOKING_ID);
    }

    @Test
    void should_skipSilently_when_heldMessageAlreadyProcessedAccordingToExistsCheck() {
        UUID messageId = UUID.randomUUID();
        when(processedMessageRepository.existsById(messageId)).thenReturn(true);

        consumer.onPaymentHeld(heldMessage(messageId));

        verify(applicationService, never()).finalizeAfterEscrowHeld(any());
        verify(processedMessageRepository, never()).saveAndFlush(any());
    }

    @Test
    void should_skipSilently_when_redeliveredMessageRacesPastExistsCheckAndLosesUniqueConstraint() {
        // RabbitMQ giao lai CUNG message_id cho 2 luong gan nhu dong thoi (vd consumer crash sau
        // khi nhan nhung truoc khi ack, broker redeliver sang 1 instance/luong khac dung luc luong
        // cu van dang xu ly) - existsById() ca hai deu tra false, nhung UNIQUE(message_id) chi cho
        // 1 insert thanh cong. Luong thua PHAI bo qua, KHONG duoc goi nghiep vu lan 2.
        UUID messageId = UUID.randomUUID();
        when(processedMessageRepository.existsById(messageId)).thenReturn(false);
        when(processedMessageRepository.saveAndFlush(any(TaskProcessedMessage.class)))
                .thenThrow(new DataIntegrityViolationException("duplicate key"));

        consumer.onPaymentHeld(heldMessage(messageId));

        verify(applicationService, never()).finalizeAfterEscrowHeld(any());
    }

    @Test
    void should_cancelBookingExactlyOnce_when_failedMessageReceivedFirstTime() {
        UUID messageId = UUID.randomUUID();
        when(processedMessageRepository.existsById(messageId)).thenReturn(false);
        when(processedMessageRepository.saveAndFlush(any(TaskProcessedMessage.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        consumer.onPaymentFailed(failedMessage(messageId));

        verify(applicationService).cancelAfterEscrowFailed(BOOKING_ID);
    }

    @Test
    void should_skipSilently_when_failedMessageRedeliveredLosesUniqueConstraint() {
        UUID messageId = UUID.randomUUID();
        when(processedMessageRepository.existsById(messageId)).thenReturn(false);
        when(processedMessageRepository.saveAndFlush(any(TaskProcessedMessage.class)))
                .thenThrow(new DataIntegrityViolationException("duplicate key"));

        consumer.onPaymentFailed(failedMessage(messageId));

        verify(applicationService, never()).cancelAfterEscrowFailed(any());
    }

    @Test
    void should_throwIllegalState_when_messageHasNoMessageId() {
        // Message khong co messageId thi khong the dedupe duoc - PHAI nem loi NGAY, de RabbitMQ
        // retry/DLQ dung quy trinh thong thuong, tuyet doi khong duoc "co xu ly lieu" roi co the
        // tao ra xu ly trung lap sau nay neu co loi khac trong logic dedupe.
        Message message = new Message(toJsonBytes(), new MessageProperties());

        assertThatThrownBy(() -> consumer.onPaymentHeld(message)).isInstanceOf(IllegalStateException.class);
        verify(processedMessageRepository, never()).existsById(any());
    }

    private Message heldMessage(UUID messageId) {
        return message(messageId);
    }

    private Message failedMessage(UUID messageId) {
        return message(messageId);
    }

    private Message message(UUID messageId) {
        MessageProperties properties = new MessageProperties();
        properties.setMessageId(messageId.toString());
        return new Message(toJsonBytes(), properties);
    }

    private byte[] toJsonBytes() {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("bookingId", BOOKING_ID.toString());
        payload.put("occurredAt", FIXED_NOW.toString());
        try {
            return objectMapper.writeValueAsBytes(payload);
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }
}
