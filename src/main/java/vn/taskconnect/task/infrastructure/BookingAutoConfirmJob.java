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
 * Tu dong xac nhan hoan tat cac booking dang AWAITING_CONFIRMATION qua han (V150, quyet dinh
 * nguoi dung 2026-11-28, dao nguoc "khong timeout" 2026-10-05, xem Javadoc BookingStatus) - Poster
 * khong bam "Xac nhan hoan tat" trong AdminFacade.getBookingAutoConfirmWindowHours() gio ke tu luc
 * Tasker bao xong thi he thong tu xac nhan thay, danh dau autoConfirmed=true (anh huong
 * PosterPerformance.onTimePayoutRatePercent). Ap dung cho CA HAI phuong thuc thanh toan
 * (FULL_ESCROW va FEE_ONLY_ESCROW).
 *
 * <p>Dat o module Task (khong phai Booking) vi can goi lai TaskApplicationService.
 * autoConfirmBookingCompletion() - cung logic da gom san (giai ngan/nghia vu phi/SYSTEM message)
 * voi confirmBookingCompletion() cua Poster, tranh lap code; Task duoc phep phu thuoc Booking.
 *
 * <p>Cung mau 2 buoc voi TaskApplicationController.confirmBookingCompletion(): BUOC 1 (trong
 * transaction rieng cho tung booking, cung mau ReviewWindowExpiryJob) doi trang thai + giai ngan
 * noi bo; BUOC 2 (bookingFacade.payoutReleasedEarnings(), NGOAI transaction) goi PayOS payout
 * THAT - loi o buoc 2 CHI log canh bao (tien van an toan trong vi Tasker, se duoc
 * PaymentWithdrawReconciliationJob/rut tien thu cong bu sau). Loi o buoc 1 (vd
 * EXTRA_COST_NOT_FULLY_PAID, hoac BOOKING_NOT_AWAITING_CONFIRMATION do Poster vua tu xac nhan kip
 * truoc khi job chay toi - race vo hai) duoc log va bo qua, khong keo ca lo quet.
 */
@Component
class BookingAutoConfirmJob {

    private static final Logger log = LoggerFactory.getLogger(BookingAutoConfirmJob.class);

    private static final int BATCH_SIZE = 100;

    private final BookingFacade bookingFacade;
    private final TaskApplicationService applicationService;
    private final PlatformTransactionManager transactionManager;

    BookingAutoConfirmJob(BookingFacade bookingFacade, TaskApplicationService applicationService,
            PlatformTransactionManager transactionManager) {
        this.bookingFacade = bookingFacade;
        this.applicationService = applicationService;
        this.transactionManager = transactionManager;
    }

    /**
     * Lich chay: 10 phut/lan ke tu khi lan truoc KET THUC, bat dau 3 phut sau khi app khoi dong
     * (cho Flyway/seed xong). 10 phut la con so SUY LUAN - cua so tinh theo gio (mac dinh 6h) nen
     * tre toi da 10 phut moi tu dong xac nhan la chap nhan duoc.
     */
    @Scheduled(initialDelayString = "PT3M", fixedDelayString = "PT10M")
    public void run() {
        autoConfirmDueBookings();
    }

    /** Quet va tu dong xac nhan tung booking qua han - loi o 1 booking duoc ghi log va bo qua, quet tiep booking khac. */
    void autoConfirmDueBookings() {
        List<BookingSummary> due = bookingFacade.findAwaitingConfirmationDue(BATCH_SIZE);
        for (BookingSummary booking : due) {
            UUID applicationId = booking.applicationId();
            try {
                new TransactionTemplate(transactionManager)
                        .execute(status -> applicationService.autoConfirmBookingCompletion(applicationId));
            } catch (RuntimeException ex) {
                log.error("Khong tu dong xac nhan duoc applicationId={}: {}", applicationId, ex.getMessage(), ex);
                continue;
            }
            try {
                bookingFacade.payoutReleasedEarnings(applicationId);
            } catch (BusinessException ex) {
                log.warn("Chi tra tu dong cho Tasker loi sau khi he thong tu xac nhan applicationId={}: {}",
                        applicationId, ex.getMessage());
            }
        }
    }
}
