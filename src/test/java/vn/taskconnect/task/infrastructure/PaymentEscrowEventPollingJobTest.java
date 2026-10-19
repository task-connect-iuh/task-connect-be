package vn.taskconnect.task.infrastructure;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import vn.taskconnect.payment.api.PaymentFacade;
import vn.taskconnect.payment.api.dto.PendingEscrowEvent;
import vn.taskconnect.task.entity.TaskProcessedMessage;
import vn.taskconnect.task.repository.TaskProcessedMessageRepository;
import vn.taskconnect.task.service.TaskApplicationService;

/**
 * Unit test (mock, khong DB) cho PaymentEscrowEventPollingJob - THAY THE
 * PaymentEscrowEventConsumerTest cu (dua tren @RabbitListener, DA XOA cung RabbitMQ, quyet dinh
 * nguoi dung 2026-10-15). Bao phu dung tinh huong nguoi dung yeu cau kiem chung truoc day: 1 su
 * kien outbox khong duoc xu ly nghiep vu 2 lan (dedupe qua existsById VA qua UNIQUE constraint
 * khi 2 luot quet gan nhu dong thoi), va KHONG danh dau da xu ly neu nghiep vu that bai (de lan
 * quet sau tu dong thu lai).
 */
class PaymentEscrowEventPollingJobTest {

    private static final Instant FIXED_NOW = Instant.parse("2026-10-15T10:00:00Z");
    private static final UUID BOOKING_ID = UUID.randomUUID();

    private final PaymentFacade paymentFacade = mock(PaymentFacade.class);
    private final TaskApplicationService applicationService = mock(TaskApplicationService.class);
    private final TaskProcessedMessageRepository processedMessageRepository = mock(TaskProcessedMessageRepository.class);
    private final Clock clock = Clock.fixed(FIXED_NOW, ZoneOffset.UTC);
    private final PaymentEscrowEventPollingJob job = new PaymentEscrowEventPollingJob(paymentFacade,
            applicationService, processedMessageRepository, clock);

    @Test
    void should_finalizeBookingAndMarkProcessed_when_heldEventReceivedFirstTime() {
        UUID eventId = UUID.randomUUID();
        PendingEscrowEvent event = new PendingEscrowEvent(eventId, BOOKING_ID, "PaymentHeld", FIXED_NOW);
        when(processedMessageRepository.existsById(eventId)).thenReturn(false);
        when(processedMessageRepository.saveAndFlush(any(TaskProcessedMessage.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        job.processOne(event);

        verify(applicationService).finalizeAfterEscrowHeld(BOOKING_ID);
        verify(paymentFacade).markEscrowEventProcessed(eventId);
    }

    @Test
    void should_skipSilently_when_eventAlreadyProcessedAccordingToExistsCheck() {
        UUID eventId = UUID.randomUUID();
        PendingEscrowEvent event = new PendingEscrowEvent(eventId, BOOKING_ID, "PaymentHeld", FIXED_NOW);
        when(processedMessageRepository.existsById(eventId)).thenReturn(true);

        job.processOne(event);

        verify(applicationService, never()).finalizeAfterEscrowHeld(any());
        verify(paymentFacade, never()).markEscrowEventProcessed(any());
    }

    @Test
    void should_skipSilently_when_concurrentPollRacesPastExistsCheckAndLosesUniqueConstraint() {
        // 2 luot quet (vd 2 tick @Scheduled gan nhau) cung nhat trung 1 su kien chua processed -
        // existsById() ca hai deu tra false, nhung UNIQUE(message_id) chi cho 1 insert thanh
        // cong. Luot thua PHAI bo qua, KHONG duoc goi nghiep vu lan 2.
        UUID eventId = UUID.randomUUID();
        PendingEscrowEvent event = new PendingEscrowEvent(eventId, BOOKING_ID, "PaymentHeld", FIXED_NOW);
        when(processedMessageRepository.existsById(eventId)).thenReturn(false);
        when(processedMessageRepository.saveAndFlush(any(TaskProcessedMessage.class)))
                .thenThrow(new DataIntegrityViolationException("duplicate key"));

        job.processOne(event);

        verify(applicationService, never()).finalizeAfterEscrowHeld(any());
        verify(paymentFacade, never()).markEscrowEventProcessed(any());
    }

    @Test
    void should_cancelBookingAndMarkProcessed_when_failedEventReceivedFirstTime() {
        UUID eventId = UUID.randomUUID();
        PendingEscrowEvent event = new PendingEscrowEvent(eventId, BOOKING_ID, "PaymentFailed", FIXED_NOW);
        when(processedMessageRepository.existsById(eventId)).thenReturn(false);
        when(processedMessageRepository.saveAndFlush(any(TaskProcessedMessage.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        job.processOne(event);

        verify(applicationService).cancelAfterEscrowFailed(BOOKING_ID);
        verify(paymentFacade).markEscrowEventProcessed(eq(eventId));
    }

    @Test
    void should_notMarkProcessed_when_businessLogicThrows() {
        // Nghiep vu that bai (vd loi ky thuat tam thoi) - KHONG duoc danh dau da xu ly, de lan
        // quet sau (2 giay) tu dong nhat lai dung su kien nay va thu lai, khong mat.
        UUID eventId = UUID.randomUUID();
        PendingEscrowEvent event = new PendingEscrowEvent(eventId, BOOKING_ID, "PaymentHeld", FIXED_NOW);
        when(processedMessageRepository.existsById(eventId)).thenReturn(false);
        when(processedMessageRepository.saveAndFlush(any(TaskProcessedMessage.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
        org.mockito.Mockito.doThrow(new IllegalStateException("loi tam thoi"))
                .when(applicationService).finalizeAfterEscrowHeld(BOOKING_ID);

        assertThatThrownBy(() -> job.processOne(event)).isInstanceOf(IllegalStateException.class);

        verify(paymentFacade, never()).markEscrowEventProcessed(any());
    }

    @Test
    void should_throwIllegalState_when_eventTypeUnknown() {
        UUID eventId = UUID.randomUUID();
        PendingEscrowEvent event = new PendingEscrowEvent(eventId, BOOKING_ID, "SomethingElse", FIXED_NOW);
        when(processedMessageRepository.existsById(eventId)).thenReturn(false);
        when(processedMessageRepository.saveAndFlush(any(TaskProcessedMessage.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        assertThatThrownBy(() -> job.processOne(event)).isInstanceOf(IllegalStateException.class);

        verify(paymentFacade, never()).markEscrowEventProcessed(any());
    }

    @Test
    void should_recordFailure_when_processOneThrowsDuringPoll() {
        // Thay the gioi han "toi da 6 lan roi vao Dead Letter Queue" cua ban RabbitMQ cu
        // (bao cao nguoi dung 2026-10-15) - poll() KHONG duoc de 1 su kien loi nem exception
        // thoat ra ngoai (se chan @Scheduled tick nay), phai bat lai va bao qua
        // PaymentFacade.recordEscrowEventFailure() de Payment tu quyet dinh khi nao bo cuoc.
        UUID eventId = UUID.randomUUID();
        PendingEscrowEvent event = new PendingEscrowEvent(eventId, BOOKING_ID, "PaymentHeld", FIXED_NOW);
        when(paymentFacade.pollUnpublishedEscrowEvents(50)).thenReturn(List.of(event));
        when(processedMessageRepository.existsById(eventId)).thenReturn(false);
        when(processedMessageRepository.saveAndFlush(any(TaskProcessedMessage.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
        org.mockito.Mockito.doThrow(new IllegalStateException("loi tam thoi"))
                .when(applicationService).finalizeAfterEscrowHeld(BOOKING_ID);

        job.poll();

        verify(paymentFacade).recordEscrowEventFailure(eq(eventId), any());
        verify(paymentFacade, never()).markEscrowEventProcessed(any());
    }

    @Test
    void should_processRemainingEvents_when_earlierEventInBatchFails() {
        // 1 su kien loi KHONG duoc chan cac su kien tot khac trong cung batch - khac ban truoc
        // 2026-10-15 (1 vong for khong try/catch, exception thoat vong lap se bo qua het cac su
        // kien con lai cho den tick sau).
        UUID failingEventId = UUID.randomUUID();
        UUID okEventId = UUID.randomUUID();
        PendingEscrowEvent failingEvent = new PendingEscrowEvent(failingEventId, BOOKING_ID, "PaymentHeld", FIXED_NOW);
        PendingEscrowEvent okEvent = new PendingEscrowEvent(okEventId, UUID.randomUUID(), "PaymentFailed", FIXED_NOW);
        when(paymentFacade.pollUnpublishedEscrowEvents(50)).thenReturn(List.of(failingEvent, okEvent));
        when(processedMessageRepository.existsById(any())).thenReturn(false);
        when(processedMessageRepository.saveAndFlush(any(TaskProcessedMessage.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
        org.mockito.Mockito.doThrow(new IllegalStateException("loi tam thoi"))
                .when(applicationService).finalizeAfterEscrowHeld(BOOKING_ID);

        job.poll();

        verify(paymentFacade).recordEscrowEventFailure(eq(failingEventId), any());
        verify(applicationService).cancelAfterEscrowFailed(okEvent.bookingId());
        verify(paymentFacade).markEscrowEventProcessed(okEventId);
    }
}
