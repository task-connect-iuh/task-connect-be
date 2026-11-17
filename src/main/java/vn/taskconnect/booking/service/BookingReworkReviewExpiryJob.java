package vn.taskconnect.booking.service;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import vn.taskconnect.booking.api.BookingFacade;
import vn.taskconnect.booking.api.BookingStatus;
import vn.taskconnect.booking.entity.Booking;
import vn.taskconnect.booking.repository.BookingRepository;

/**
 * Quet dinh ky cac booking dang IN_REWORK, Tasker da nop nhung qua 48h (reworkReviewDueAt) Poster
 * chua nghiem thu - coi nhu dat (quyet dinh nguoi dung 2026-11-09, "qua han nghiem thu coi nhu
 * dat"), tu dong goi BookingFacade.confirmRework() thay Poster.
 */
@Component
class BookingReworkReviewExpiryJob {

    private final BookingRepository bookingRepository;
    private final BookingFacade bookingFacade;
    private final Clock clock;

    BookingReworkReviewExpiryJob(BookingRepository bookingRepository, BookingFacade bookingFacade, Clock clock) {
        this.bookingRepository = bookingRepository;
        this.bookingFacade = bookingFacade;
        this.clock = clock;
    }

    @Scheduled(fixedDelay = 60_000)
    public void sweepExpiredReviews() {
        Instant now = clock.instant();
        List<Booking> expired = bookingRepository
                .findByStatusAndReworkSubmittedAtIsNotNullAndReworkReviewDueAtBefore(BookingStatus.IN_REWORK, now);
        for (Booking booking : expired) {
            bookingFacade.confirmRework(booking.getApplicationId(), booking.getPosterId());
        }
    }
}
