package vn.taskconnect.payment.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.AmqpException;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.data.domain.Limit;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.TransactionStatus;

/**
 * Unit test (mock, khong RabbitMQ/DB thuc) cho PaymentOutboxRelayJob - bao phu tinh huong nguoi
 * dung yeu cau kiem chung sau Checkpoint 4 ve outbox: gui RabbitMQ thanh cong nhung ghi
 * published_at loi/crash (message se duoc gui LAI lan quet sau - chap nhan duoc vi consumer
 * idempotent), va RabbitMQ khong nhan duoc message (khong danh dau publish, giu nguyen cho lan
 * sau, khong mat thong diep).
 */
class PaymentOutboxRelayJobTest {

    private static final Instant FIXED_NOW = Instant.parse("2026-10-12T10:00:00Z");

    private final PaymentOutboxMessageRepository repository = mock(PaymentOutboxMessageRepository.class);
    private final RabbitTemplate rabbitTemplate = mock(RabbitTemplate.class);
    private final PlatformTransactionManager transactionManager = mock(PlatformTransactionManager.class);
    private final Clock clock = Clock.fixed(FIXED_NOW, ZoneOffset.UTC);
    private final PaymentOutboxRelayJob job = new PaymentOutboxRelayJob(repository, rabbitTemplate,
            transactionManager, clock);

    @Test
    void should_sendAndMarkPublished_when_pendingMessagesExist() {
        PaymentOutboxMessage message = pendingMessage("PaymentHeld");
        when(repository.findByPublishedAtIsNullOrderByCreatedAtAsc(any(Limit.class))).thenReturn(List.of(message));
        when(repository.findById(message.getId())).thenReturn(Optional.of(message));
        stubTransactionTemplate();

        job.relay();

        verify(rabbitTemplate).send(eq(PaymentRabbitConfig.EXCHANGE), eq(PaymentRabbitConfig.ROUTING_HELD),
                any(Message.class));
        assertThat(message.getPublishedAt()).isEqualTo(FIXED_NOW);
    }

    @Test
    void should_notCallMarkPublished_when_rabbitTemplateSendFails() {
        // RabbitMQ khong nhan duoc message (mat ket noi broker...) - KHONG duoc danh dau
        // published_at, de lan quet sau (2s) gui lai dung thong diep nay, khong mat.
        PaymentOutboxMessage message = pendingMessage("PaymentHeld");
        when(repository.findByPublishedAtIsNullOrderByCreatedAtAsc(any(Limit.class))).thenReturn(List.of(message));
        org.mockito.Mockito.doThrow(new AmqpException("broker unreachable")).when(rabbitTemplate)
                .send(any(String.class), any(String.class), any(Message.class));

        assertThatThrownBy(job::relay).isInstanceOf(AmqpException.class);

        verify(repository, never()).findById(any());
        assertThat(message.getPublishedAt()).isNull();
    }

    @Test
    void should_acceptDuplicateSendRisk_when_markPublishedTransactionFailsAfterSuccessfulSend() {
        // Dung tinh huong dac biet nguoi dung neu: gui RabbitMQ THANH CONG nhung ghi published_at
        // bi loi/crash truoc khi commit. Thiet ke CHAP NHAN rui ro nay (xem Javadoc
        // PaymentOutboxMessage) - vi consumer phia ben kia idempotent qua task_processed_messages,
        // nen lan quet sau gui LAI dung thong diep nay (van publishedAt = null) khong gay xu ly
        // nghiep vu trung lap, chi tao 1 message AMQP du thua vo hai. relay() KHONG duoc nuot loi
        // nay im lang - phai nem ra ngoai de Spring @Scheduled log/giam sat duoc.
        PaymentOutboxMessage message = pendingMessage("PaymentFailed");
        when(repository.findByPublishedAtIsNullOrderByCreatedAtAsc(any(Limit.class))).thenReturn(List.of(message));
        when(transactionManager.getTransaction(any(TransactionDefinition.class)))
                .thenThrow(new RuntimeException("DB tam thoi mat ket noi luc commit"));

        assertThatThrownBy(job::relay).isInstanceOf(RuntimeException.class);

        // Gui AMQP DA xay ra that (khong the "hoan tac" mot message da gui len broker) - day la
        // diem mau chot: tien/thong tin da ra ngoai, chi co trang thai publishedAt trong DB la
        // chua ghi kip. Test nay xac nhan dung hanh vi "chap nhan gui trung, khong mat thong diep".
        verify(rabbitTemplate).send(eq(PaymentRabbitConfig.EXCHANGE), eq(PaymentRabbitConfig.ROUTING_FAILED),
                any(Message.class));
        assertThat(message.getPublishedAt()).isNull();
    }

    @Test
    void should_processRemainingBatchIndependently_when_multipleMessagesPending() {
        PaymentOutboxMessage first = pendingMessage("PaymentHeld");
        PaymentOutboxMessage second = pendingMessage("PaymentFailed");
        when(repository.findByPublishedAtIsNullOrderByCreatedAtAsc(any(Limit.class)))
                .thenReturn(List.of(first, second));
        when(repository.findById(first.getId())).thenReturn(Optional.of(first));
        when(repository.findById(second.getId())).thenReturn(Optional.of(second));
        stubTransactionTemplate();

        job.relay();

        verify(rabbitTemplate, times(2)).send(eq(PaymentRabbitConfig.EXCHANGE), any(String.class), any(Message.class));
        assertThat(first.getPublishedAt()).isEqualTo(FIXED_NOW);
        assertThat(second.getPublishedAt()).isEqualTo(FIXED_NOW);
    }

    @SuppressWarnings("unchecked")
    private void stubTransactionTemplate() {
        when(transactionManager.getTransaction(any(TransactionDefinition.class))).thenReturn(mock(TransactionStatus.class));
    }

    private PaymentOutboxMessage pendingMessage(String eventType) {
        return PaymentOutboxMessage.pending(UUID.randomUUID(), "ESCROW_HOLD", UUID.randomUUID(), eventType,
                "{\"bookingId\":\"" + UUID.randomUUID() + "\"}", FIXED_NOW);
    }
}
