package vn.taskconnect.task.infrastructure;

import java.util.List;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import vn.taskconnect.booking.api.BookingFacade;
import vn.taskconnect.booking.api.dto.BookingSummary;
import vn.taskconnect.common.exception.BusinessException;
import vn.taskconnect.task.service.TaskApplicationService;

/**
 * Tu dong huy booking vi Tasker khong den gio hen sau AdminFacade.getBookingNoShowCancelHours()
 * gio ke tu scheduledAt (V152, 2026-12-17, quyet dinh nguoi dung). Dat o module Task (khong phai
 * Booking) vi can goi lai TaskApplicationService.autoCancelBookingForNoShow() de gui kem 1 SYSTEM
 * message qua Chat - cung ly do voi BookingAutoConfirmJob (Task duoc phep phu thuoc Booking/Chat).
 *
 * <p>Cung mau 2 buoc voi BookingAutoConfirmJob: BUOC 1 (trong transaction rieng cho tung booking)
 * doi trang thai + hoan tien noi bo + ghi vi pham, BUOC 2 (bookingFacade.payoutCancellationRefund(),
 * NGOAI transaction) goi PayOS payout THAT - loi o buoc 2 CHI log canh bao (tien van an toan,
 * EscrowRefundPayoutJob se tu retry). Loi o buoc 1 duoc log va bo qua, khong keo ca lo quet.
 */
@Component
class BookingNoShowAutoCancelJob {

    private static final Logger log = LoggerFactory.getLogger(BookingNoShowAutoCancelJob.class);

    private static final int BATCH_SIZE = 100;

    private final BookingFacade bookingFacade;
    private final TaskApplicationService applicationService;
    private final PlatformTransactionManager transactionManager;

    BookingNoShowAutoCancelJob(BookingFacade bookingFacade, TaskApplicationService applicationService,
            PlatformTransactionManager transactionManager) {
        this.bookingFacade = bookingFacade;
        this.applicationService = applicationService;
        this.transactionManager = transactionManager;
    }

    /**
     * Lich chay: 10 phut/lan ke tu khi lan truoc KET THUC, bat dau 4 phut sau khi app khoi dong
     * (cho Flyway/seed xong). 10 phut la con so SUY LUAN, cung muc do chinh xac voi BookingAutoConfirmJob.
     */
    @Scheduled(initialDelayString = "PT4M", fixedDelayString = "PT10M")
    public void run() {
        autoCancelDueBookings();
    }

    /** Quet va tu dong huy tung booking qua han - loi o 1 booking duoc ghi log va bo qua, quet tiep booking khac. */
    void autoCancelDueBookings() {
        List<BookingSummary> due = bookingFacade.findNoShowCancelDue(BATCH_SIZE);
        for (BookingSummary booking : due) {
            UUID bookingId = booking.id();
            UUID applicationId = booking.applicationId();
            try {
                new TransactionTemplate(transactionManager)
                        .execute(status -> applicationService.autoCancelBookingForNoShow(bookingId));
            } catch (RuntimeException ex) {
                log.error("Khong tu dong huy duoc bookingId={}: {}", bookingId, ex.getMessage(), ex);
                continue;
            }
            try {
                bookingFacade.payoutCancellationRefund(applicationId);
            } catch (BusinessException ex) {
                log.warn("Hoan tien tu dong loi sau khi huy vi khong den gio hen applicationId={}: {}",
                        applicationId, ex.getMessage());
            }
        }
    }
}
