package vn.taskconnect.payment.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import vn.taskconnect.payment.api.WithdrawRequestStatus;
import vn.taskconnect.payment.entity.PaymentWithdrawRequest;
import vn.taskconnect.payment.repository.PaymentWithdrawRequestRepository;

/**
 * Unit test (mock, khong DB) cho PaymentPayoutRetryJob - xac nhan job quet dung dieu kien
 * (PENDING + nextRetryAt <= now) va uy quyen dung PaymentFacadeImpl.attemptPayout() voi
 * attemptsSoFar = retryCount hien co, KHONG tu lam lai logic goi PayOS (xem Javadoc class).
 */
class PaymentPayoutRetryJobTest {

    private static final Instant FIXED_NOW = Instant.parse("2026-10-12T10:00:00Z");
    private static final UUID TASKER_ID = UUID.randomUUID();

    private final PaymentWithdrawRequestRepository withdrawRequestRepository = mock(
            PaymentWithdrawRequestRepository.class);
    private final PaymentFacadeImpl paymentFacadeImpl = mock(PaymentFacadeImpl.class);
    private final Clock clock = Clock.fixed(FIXED_NOW, ZoneOffset.UTC);
    private final PaymentPayoutRetryJob job = new PaymentPayoutRetryJob(withdrawRequestRepository, paymentFacadeImpl,
            clock);

    @Test
    void should_callAttemptPayoutWithCurrentRetryCount_when_dueRequestsExist() {
        PaymentWithdrawRequest request = PaymentWithdrawRequest.pending(UUID.randomUUID(), UUID.randomUUID(),
                UUID.randomUUID(), TASKER_ID, 100_000L, "release:booking-1", FIXED_NOW.minus(Duration.ofMinutes(2)));
        request.scheduleRetry("loi tam thoi", 1, FIXED_NOW.minusSeconds(1));
        when(withdrawRequestRepository.findByStatusAndNextRetryAtLessThanEqual(WithdrawRequestStatus.PENDING,
                FIXED_NOW)).thenReturn(List.of(request));

        job.retryDuePayouts();

        verify(paymentFacadeImpl).attemptPayout(eq(request), eq(TASKER_ID), eq(1));
    }

    @Test
    void should_doNothing_when_noRequestsDue() {
        when(withdrawRequestRepository.findByStatusAndNextRetryAtLessThanEqual(WithdrawRequestStatus.PENDING,
                FIXED_NOW)).thenReturn(List.of());

        job.retryDuePayouts();

        verify(paymentFacadeImpl, org.mockito.Mockito.never()).attemptPayout(any(), any(), org.mockito.ArgumentMatchers.anyInt());
    }

    @Test
    void should_processEachDueRequestIndependently_when_multipleRequestsDue() {
        PaymentWithdrawRequest first = PaymentWithdrawRequest.pending(UUID.randomUUID(), UUID.randomUUID(),
                UUID.randomUUID(), TASKER_ID, 100_000L, "release:booking-1", FIXED_NOW.minus(Duration.ofMinutes(10)));
        first.scheduleRetry("loi", 2, FIXED_NOW.minusSeconds(1));
        PaymentWithdrawRequest second = PaymentWithdrawRequest.pending(UUID.randomUUID(), UUID.randomUUID(),
                UUID.randomUUID(), TASKER_ID, 200_000L, "release:booking-2", FIXED_NOW.minus(Duration.ofMinutes(20)));
        second.scheduleRetry("loi", 4, FIXED_NOW.minusSeconds(1));
        when(withdrawRequestRepository.findByStatusAndNextRetryAtLessThanEqual(WithdrawRequestStatus.PENDING,
                FIXED_NOW)).thenReturn(List.of(first, second));

        job.retryDuePayouts();

        verify(paymentFacadeImpl).attemptPayout(eq(first), eq(TASKER_ID), eq(2));
        verify(paymentFacadeImpl).attemptPayout(eq(second), eq(TASKER_ID), eq(4));
        assertThat(first.getRetryCount()).isEqualTo(2);
        assertThat(second.getRetryCount()).isEqualTo(4);
    }
}
