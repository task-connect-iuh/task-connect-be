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
import vn.taskconnect.complaint.api.ComplaintFacade;
import vn.taskconnect.complaint.api.dto.ComplaintSummary;

/**
 * Quet dinh ky cac booking dang IN_REWORK, Tasker chua nop gi va da qua reworkDueAt (2026-11-09).
 * Day la @Component rieng (khong phai BookingFacadeImpl) nen duoc phep phu thuoc CA BookingFacade
 * VA ComplaintFacade ma khong tao circular bean dependency - vong tron chi xay ra neu chinh
 * BookingFacadeImpl phu thuoc nguoc lai ComplaintFacade (xem Javadoc BookingFacade.startRework()).
 * Nhanh xu ly theo dung quyet dinh nguoi dung moi nhat: co requestedAmount > 0 thi tu dong tao
 * RefundObligation (khong qua Admin); nguoc lai (null/0) BAT BUOC chuyen Admin phan xu.
 */
@Component
class BookingReworkDeadlineExpiryJob {

    private final BookingRepository bookingRepository;
    private final BookingFacade bookingFacade;
    private final ComplaintFacade complaintFacade;
    private final Clock clock;

    BookingReworkDeadlineExpiryJob(BookingRepository bookingRepository, BookingFacade bookingFacade,
            ComplaintFacade complaintFacade, Clock clock) {
        this.bookingRepository = bookingRepository;
        this.bookingFacade = bookingFacade;
        this.complaintFacade = complaintFacade;
        this.clock = clock;
    }

    @Scheduled(fixedDelay = 60_000)
    public void sweepMissedDeadlines() {
        Instant now = clock.instant();
        List<Booking> expired = bookingRepository
                .findByStatusAndReworkSubmittedAtIsNullAndReworkDueAtBefore(BookingStatus.IN_REWORK, now);
        for (Booking booking : expired) {
            ComplaintSummary complaint = complaintFacade.findComplaintByBooking(booking.getId()).orElse(null);
            if (complaint == null) {
                continue;
            }
            if (complaint.requestedAmount() != null && complaint.requestedAmount() > 0) {
                bookingFacade.failRework(booking.getId());
                complaintFacade.autoRefundOnReworkMissed(complaint.id());
            } else {
                complaintFacade.escalateReworkMissedToArbitration(complaint.id());
            }
        }
    }
}
