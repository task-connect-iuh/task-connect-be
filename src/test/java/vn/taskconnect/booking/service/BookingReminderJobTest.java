package vn.taskconnect.booking.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.TransactionStatus;
import vn.taskconnect.admin.api.AdminFacade;
import vn.taskconnect.booking.api.BookingStatus;
import vn.taskconnect.booking.api.event.BookingScheduleReminderDueEvent;
import vn.taskconnect.booking.entity.Booking;
import vn.taskconnect.booking.repository.BookingRepository;

/**
 * Unit test (mock, khong DB) cho BookingReminderJob - kiem chung cac quyet dinh nguoi dung 2026-11-04: nhac
 * 1 lan luc 20:00 GIO VIET NAM hom truoc (khong theo mui gio may chu), chi booking CONFIRMED chua nhac, khong
 * gui trung, va doi lich thi duoc nhac lai.
 */
class BookingReminderJobTest {

    // 20:05 ngay 04/11 gio Viet Nam = 13:05Z - da qua moc nhac 20:00.
    private static final Instant AFTER_REMINDER_HOUR = Instant.parse("2026-11-04T13:05:00Z");
    // 19:55 ngay 04/11 gio Viet Nam = 12:55Z - chua toi moc nhac.
    private static final Instant BEFORE_REMINDER_HOUR = Instant.parse("2026-11-04T12:55:00Z");
    // 00:00 ngay 05/11 va 00:00 ngay 06/11 gio Viet Nam, quy doi UTC.
    private static final Instant TOMORROW_START = Instant.parse("2026-11-04T17:00:00Z");
    private static final Instant DAY_AFTER_START = Instant.parse("2026-11-05T17:00:00Z");
    private static final Instant REMINDER_MOMENT = Instant.parse("2026-11-04T13:00:00Z");
    // 09:00 ngay 05/11 gio Viet Nam - gio Tasker co mat.
    private static final Instant SCHEDULED_9AM_TOMORROW = Instant.parse("2026-11-05T02:00:00Z");

    private final BookingRepository bookingRepository = mock(BookingRepository.class);
    private final AdminFacade adminFacade = mock(AdminFacade.class);
    private final ApplicationEventPublisher eventPublisher = mock(ApplicationEventPublisher.class);
    private final PlatformTransactionManager transactionManager = mock(PlatformTransactionManager.class);

    /** Tao job voi dong ho co dinh tai thoi diem cho truoc (UTC). */
    private BookingReminderJob jobAt(Instant now) {
        when(adminFacade.getBookingReminderHourOfDay()).thenReturn(20);
        when(transactionManager.getTransaction(any(TransactionDefinition.class))).thenReturn(mock(TransactionStatus.class));
        return new BookingReminderJob(bookingRepository, adminFacade, eventPublisher, transactionManager,
                Clock.fixed(now, ZoneOffset.UTC));
    }

    /** Booking da CONFIRMED (luong tien mat) hen luc scheduledAt, tao tu chieu hom truoc. */
    private Booking confirmedBooking(Instant scheduledAt) {
        return Booking.createConfirmedForCashPayment(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(),
                UUID.randomUUID(), UUID.randomUUID(), 300_000L, new java.math.BigDecimal("0.08"), 24L, scheduledAt,
                Instant.parse("2026-11-03T03:00:00Z"));
    }

    /** Stub vong quet: tra ve dung danh sach cho cua so ngay mai, va findById tra lai chinh booking do. */
    private void stubScan(Booking booking) {
        when(bookingRepository
                .findByStatusAndReminderSentAtIsNullAndScheduledAtGreaterThanEqualAndScheduledAtLessThanAndCreatedAtLessThan(
                        BookingStatus.CONFIRMED, TOMORROW_START, DAY_AFTER_START, REMINDER_MOMENT))
                .thenReturn(List.of(booking));
        when(bookingRepository.findById(booking.getId())).thenReturn(Optional.of(booking));
    }

    @Test
    void should_doNothing_when_beforeReminderHourInVietnamTime() {
        BookingReminderJob job = jobAt(BEFORE_REMINDER_HOUR);

        job.sendDueReminders();

        verifyNoInteractions(bookingRepository);
        verifyNoInteractions(eventPublisher);
    }

    @Test
    void should_markAndPublish_when_bookingConfirmedForTomorrowAndNotYetReminded() {
        BookingReminderJob job = jobAt(AFTER_REMINDER_HOUR);
        Booking booking = confirmedBooking(SCHEDULED_9AM_TOMORROW);
        stubScan(booking);

        job.sendDueReminders();

        assertThat(booking.getReminderSentAt()).isEqualTo(AFTER_REMINDER_HOUR);
        ArgumentCaptor<BookingScheduleReminderDueEvent> captor = ArgumentCaptor.forClass(BookingScheduleReminderDueEvent.class);
        verify(eventPublisher).publishEvent(captor.capture());
        assertThat(captor.getValue().applicationId()).isEqualTo(booking.getApplicationId());
        assertThat(captor.getValue().posterId()).isEqualTo(booking.getPosterId());
        assertThat(captor.getValue().taskerId()).isEqualTo(booking.getTaskerId());
        assertThat(captor.getValue().scheduledAt()).isEqualTo(SCHEDULED_9AM_TOMORROW);
    }

    @Test
    void should_skip_when_taskerAlreadyStartedMovingBetweenScanAndProcessing() {
        BookingReminderJob job = jobAt(AFTER_REMINDER_HOUR);
        Booking booking = confirmedBooking(SCHEDULED_9AM_TOMORROW);
        booking.startMoving(AFTER_REMINDER_HOUR);
        stubScan(booking);

        job.sendDueReminders();

        assertThat(booking.getReminderSentAt()).isNull();
        verify(eventPublisher, never()).publishEvent(any());
    }

    @Test
    void should_notSendTwice_when_alreadyRemindedForCurrentSchedule() {
        BookingReminderJob job = jobAt(AFTER_REMINDER_HOUR);
        Booking booking = confirmedBooking(SCHEDULED_9AM_TOMORROW);
        booking.markReminderSent(REMINDER_MOMENT);
        stubScan(booking);

        job.sendDueReminders();

        assertThat(booking.getReminderSentAt()).isEqualTo(REMINDER_MOMENT);
        verify(eventPublisher, never()).publishEvent(any());
    }

    @Test
    void should_clearReminderMark_when_scheduleChangesButKeepIt_when_sameTime() {
        Booking booking = confirmedBooking(SCHEDULED_9AM_TOMORROW);
        booking.markReminderSent(REMINDER_MOMENT);

        booking.updateScheduledAt(SCHEDULED_9AM_TOMORROW, AFTER_REMINDER_HOUR);
        assertThat(booking.getReminderSentAt()).isEqualTo(REMINDER_MOMENT);

        booking.updateScheduledAt(SCHEDULED_9AM_TOMORROW.plusSeconds(3600), AFTER_REMINDER_HOUR);
        assertThat(booking.getReminderSentAt()).isNull();
    }
}
