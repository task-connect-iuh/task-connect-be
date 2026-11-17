package vn.taskconnect.booking.service;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZonedDateTime;
import java.util.List;
import java.util.UUID;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import vn.taskconnect.admin.api.AdminFacade;
import vn.taskconnect.booking.api.BookingStatus;
import vn.taskconnect.booking.api.event.BookingScheduleReminderDueEvent;
import vn.taskconnect.booking.entity.Booking;
import vn.taskconnect.booking.repository.BookingRepository;
import vn.taskconnect.common.time.AppTimeZone;

/**
 * Nhac lich lam viec cho ca Poster va Tasker vao toi hom truoc ngay hen (quyet dinh nguoi dung
 * 2026-11-04, xem docs/PROGRESS-BOOKING-MODULE.md):
 * <ul>
 * <li>Nhac <b>1 lan duy nhat</b>, tu moc admin.system_parameters.booking_reminder_hour_of_day (mac dinh
 * 20:00) gio Viet Nam - khong nhac them sat gio (tranh thong bao luc nua dem cho viec sang som).</li>
 * <li>"Ngay hen" tinh theo gio Viet Nam ({@link AppTimeZone#VIETNAM}), KHONG theo mui gio JVM/container
 * (co the dang UTC) - DB van luu UTC.</li>
 * <li>Chi booking CONFIRMED (da giu tien/tien mat, Tasker chua bam "Bat dau di chuyen"), co gio hen,
 * chua nhac cho gio hen hien tai (reminderSentAt null).</li>
 * <li>Booking tao SAU moc nhac toi nay (dat viec luc 21:00 cho sang mai) khong nhac - hai ben vua nhan
 * thong bao xac nhan dat viec. Doi lich sang ngay da qua moc nhac cung khong gui bu.</li>
 * </ul>
 *
 * <p>Quet moi 5 phut tu moc nhac den het ngay (gio Viet Nam): app tat dung 20:00 thi bat lai truoc nua dem
 * van gui bu duoc. Moi booking xu ly trong transaction RIENG (cung mau PaymentEscrowExpiryJob) - doc lai,
 * kiem tra lai dieu kien, danh dau reminderSentAt roi publish BookingScheduleReminderDueEvent TRONG
 * transaction de listener AFTER_COMMIT ben Notification chi chay khi da ghi dau thanh cong (khong gui
 * trung, khong gui khi ghi loi).
 */
@Component
class BookingReminderJob {

    private final BookingRepository bookingRepository;
    private final AdminFacade adminFacade;
    private final ApplicationEventPublisher eventPublisher;
    private final PlatformTransactionManager transactionManager;
    private final Clock clock;

    BookingReminderJob(BookingRepository bookingRepository, AdminFacade adminFacade,
            ApplicationEventPublisher eventPublisher, PlatformTransactionManager transactionManager, Clock clock) {
        this.bookingRepository = bookingRepository;
        this.adminFacade = adminFacade;
        this.eventPublisher = eventPublisher;
        this.transactionManager = transactionManager;
        this.clock = clock;
    }

    /**
     * Lich chay: 5 phut/lan ke tu khi lan truoc KET THUC, bat dau 1 phut sau khi app khoi dong (cho
     * Flyway/seed xong). 5 phut la con so SUY LUAN - nhac lich khong can chinh xac den phut, tre toi da
     * 5 phut sau 20:00 la chap nhan duoc.
     */
    @Scheduled(initialDelayString = "PT1M", fixedDelayString = "PT5M")
    public void run() {
        sendDueReminders();
    }

    /**
     * Gui nhac cho moi booking hen vao NGAY MAI (gio Viet Nam) neu hien tai da qua moc nhac hom nay.
     * Truoc moc nhac thi khong lam gi - lan quet dau tien sau moc se gui.
     */
    void sendDueReminders() {
        Instant now = clock.instant();
        ZonedDateTime nowVn = now.atZone(AppTimeZone.VIETNAM);
        LocalDate today = nowVn.toLocalDate();
        Instant reminderMoment = today.atTime(adminFacade.getBookingReminderHourOfDay(), 0)
                .atZone(AppTimeZone.VIETNAM).toInstant();
        if (now.isBefore(reminderMoment)) {
            return;
        }
        Instant tomorrowStart = today.plusDays(1).atStartOfDay(AppTimeZone.VIETNAM).toInstant();
        Instant dayAfterStart = today.plusDays(2).atStartOfDay(AppTimeZone.VIETNAM).toInstant();
        List<Booking> due = bookingRepository
                .findByStatusAndReminderSentAtIsNullAndScheduledAtGreaterThanEqualAndScheduledAtLessThanAndCreatedAtLessThan(
                        BookingStatus.CONFIRMED, tomorrowStart, dayAfterStart, reminderMoment);
        for (Booking booking : due) {
            remindOne(booking.getId(), tomorrowStart, dayAfterStart, now);
        }
    }

    /**
     * Xu ly dung 1 booking trong transaction rieng: doc lai va kiem tra lai dieu kien (Tasker co the vua
     * bam "Bat dau di chuyen", hoac vua doi lich, giua luc quet va luc xu ly) roi moi danh dau + publish.
     */
    private void remindOne(UUID bookingId, Instant tomorrowStart, Instant dayAfterStart, Instant now) {
        new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
            Booking booking = bookingRepository.findById(bookingId).orElse(null);
            if (booking == null || booking.getStatus() != BookingStatus.CONFIRMED
                    || booking.getReminderSentAt() != null || booking.getScheduledAt() == null
                    || booking.getScheduledAt().isBefore(tomorrowStart)
                    || !booking.getScheduledAt().isBefore(dayAfterStart)) {
                return;
            }
            booking.markReminderSent(now);
            bookingRepository.save(booking);
            eventPublisher.publishEvent(new BookingScheduleReminderDueEvent(booking.getApplicationId(),
                    booking.getTaskId(), booking.getPosterId(), booking.getTaskerId(), booking.getScheduledAt()));
        });
    }
}
