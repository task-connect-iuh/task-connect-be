package vn.taskconnect.booking.service;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import vn.taskconnect.admin.api.AdminFacade;
import vn.taskconnect.booking.api.BookingStatus;
import vn.taskconnect.booking.api.event.BookingNoShowWarningEvent;
import vn.taskconnect.booking.entity.Booking;
import vn.taskconnect.booking.repository.BookingRepository;

/**
 * Canh bao Tasker khi da qua AdminFacade.getBookingNoShowWarningMinutes() phut sau scheduledAt ma
 * van chua bam "Toi da den noi" (V152, 2026-12-17, quyet dinh nguoi dung: hen 10h, qua 10h30 canh
 * bao, qua 11h tu dong huy - xem BookingNoShowAutoCancelJob). Canh bao 1 LAN DUY NHAT
 * (noShowWarnedAt), khong lap lai. Cung mau 1 buoc voi BookingReminderJob (doc truc tiep
 * BookingRepository, moi booking xu ly trong transaction RIENG) - job nay nam trong chinh module
 * Booking nen khong can qua BookingFacade.
 */
@Component
class BookingNoShowWarningJob {

    private static final List<BookingStatus> OCCUPYING_STATUSES = List.of(BookingStatus.CONFIRMED,
            BookingStatus.MOVING);

    private final BookingRepository bookingRepository;
    private final AdminFacade adminFacade;
    private final ApplicationEventPublisher eventPublisher;
    private final PlatformTransactionManager transactionManager;
    private final Clock clock;

    BookingNoShowWarningJob(BookingRepository bookingRepository, AdminFacade adminFacade,
            ApplicationEventPublisher eventPublisher, PlatformTransactionManager transactionManager, Clock clock) {
        this.bookingRepository = bookingRepository;
        this.adminFacade = adminFacade;
        this.eventPublisher = eventPublisher;
        this.transactionManager = transactionManager;
        this.clock = clock;
    }

    /**
     * Lich chay: 5 phut/lan ke tu khi lan truoc KET THUC, bat dau 2 phut sau khi app khoi dong
     * (cho Flyway/seed xong). 5 phut la con so SUY LUAN, cung muc do chinh xac voi BookingReminderJob.
     */
    @Scheduled(initialDelayString = "PT2M", fixedDelayString = "PT5M")
    public void run() {
        warnDueBookings();
    }

    /** Quet va canh bao tung booking qua han - loi o 1 booking duoc ghi log boi @Async executor va bo qua, quet tiep booking khac. */
    void warnDueBookings() {
        Instant now = clock.instant();
        Instant cutoff = now.minus(Duration.ofMinutes(adminFacade.getBookingNoShowWarningMinutes()));
        List<Booking> due = bookingRepository.findByStatusInAndNoShowWarnedAtIsNullAndScheduledAtLessThan(
                OCCUPYING_STATUSES, cutoff);
        for (Booking booking : due) {
            warnOne(booking.getId(), now);
        }
    }

    /** Xu ly dung 1 booking trong transaction rieng: doc lai va kiem tra lai dieu kien roi moi danh dau + publish. */
    private void warnOne(UUID bookingId, Instant now) {
        new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
            Booking booking = bookingRepository.findById(bookingId).orElse(null);
            if (booking == null || !OCCUPYING_STATUSES.contains(booking.getStatus())
                    || booking.getNoShowWarnedAt() != null) {
                return;
            }
            booking.markNoShowWarned(now);
            bookingRepository.save(booking);
            eventPublisher.publishEvent(
                    new BookingNoShowWarningEvent(booking.getApplicationId(), booking.getTaskId(),
                            booking.getTaskerId()));
        });
    }
}
