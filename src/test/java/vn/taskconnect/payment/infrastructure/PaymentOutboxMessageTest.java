package vn.taskconnect.payment.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/**
 * Unit test cho PaymentOutboxMessage.recordFailure() - khoi phuc gioi han "toi da N lan thu roi
 * bo cuoc" cua ban RabbitMQ cu (bao cao nguoi dung 2026-10-15, xem OutboxPublisher.MAX_ATTEMPTS).
 */
class PaymentOutboxMessageTest {

    private static final Instant FIXED_NOW = Instant.parse("2026-10-15T10:00:00Z");

    @Test
    void should_incrementAttemptCountWithoutFailingYet_when_belowMaxAttempts() {
        PaymentOutboxMessage message = PaymentOutboxMessage.pending(UUID.randomUUID(), "ESCROW_HOLD",
                UUID.randomUUID(), "PaymentHeld", "{}", FIXED_NOW);

        message.recordFailure("loi tam thoi", 6, FIXED_NOW);
        message.recordFailure("loi tam thoi", 6, FIXED_NOW);

        assertThat(message.getAttemptCount()).isEqualTo(2);
        assertThat(message.getFailedAt()).isNull();
    }

    @Test
    void should_markFailed_when_attemptCountReachesMaxAttempts() {
        PaymentOutboxMessage message = PaymentOutboxMessage.pending(UUID.randomUUID(), "ESCROW_HOLD",
                UUID.randomUUID(), "PaymentHeld", "{}", FIXED_NOW);

        for (int i = 0; i < 6; i++) {
            message.recordFailure("loi tam thoi", 6, FIXED_NOW);
        }

        assertThat(message.getAttemptCount()).isEqualTo(6);
        assertThat(message.getFailedAt()).isEqualTo(FIXED_NOW);
    }

    @Test
    void should_truncateLastErrorTo500Chars_when_messageTooLong() {
        PaymentOutboxMessage message = PaymentOutboxMessage.pending(UUID.randomUUID(), "ESCROW_HOLD",
                UUID.randomUUID(), "PaymentHeld", "{}", FIXED_NOW);
        String longError = "x".repeat(600);

        message.recordFailure(longError, 6, FIXED_NOW);

        assertThat(message.getAttemptCount()).isEqualTo(1);
        assertThat(message.getLastError()).hasSize(500);
    }
}
