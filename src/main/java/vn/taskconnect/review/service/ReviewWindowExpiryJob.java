package vn.taskconnect.review.service;

import java.time.Clock;
import java.time.Instant;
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
import vn.taskconnect.chat.api.ChatFacade;
import vn.taskconnect.chat.api.ChatSystemMessages;
import vn.taskconnect.review.api.ReviewVisibilityStatus;
import vn.taskconnect.review.entity.Review;
import vn.taskconnect.review.infrastructure.ReviewRealtimePublisher;
import vn.taskconnect.review.repository.ReviewRepository;

/**
 * Dong cac cong viec da het cua so danh gia (2026-11-09, quyet dinh nguoi dung): moi booking COMPLETED
 * qua han (completedAt + admin.system_parameters.review_window_days, mac dinh 14 ngay) ma chua chot, job:
 * <ol>
 * <li>cong khai cac danh gia con HIDDEN (ben da gui thi hien ra, ben khong gui thi khong co gi de hien);</li>
 * <li>dong kenh chat (chi xem lai) kem SYSTEM message {@link ChatSystemMessages#REVIEW_WINDOW_EXPIRED};</li>
 * <li>dong Task COMPLETED -&gt; CLOSED va chot cua so qua {@link BookingFacade#closeTaskAfterReviews(UUID)};</li>
 * <li>bao 2 ben tu tai lai danh gia qua WebSocket.</li>
 * </ol>
 * Sau khi het han ReviewFacadeImpl.submit() tu choi gui moi (RVW-409-REVIEW_WINDOW_EXPIRED) - viec chan nay
 * tinh theo thoi gian thuc, KHONG phu thuoc job da chay toi booking nay chua. Khong tru diem hay phat ben nao
 * khong danh gia.
 *
 * <p>Moi booking xu ly trong transaction RIENG (cung mau BookingReminderJob/PaymentEscrowExpiryJob) - 1 booking
 * loi khong keo ca lo. Idempotent: booking da chot khong con nam trong ket qua findReviewWindowExpired(); chat da
 * dong thi closeChannelIfExists() la no-op. Dat o module Review vi Review -&gt; Booking/Chat la canh da co; Booking
 * khong duoc goi nguoc Review.
 */
@Component
class ReviewWindowExpiryJob {

    private static final Logger log = LoggerFactory.getLogger(ReviewWindowExpiryJob.class);

    // So booking toi da xu ly moi lan quet - gioi han tai khi lan chay dau tien gap nhieu booking cu (backfill V107).
    // Phan con lai se duoc xu ly o cac lan quet ke tiep.
    private static final int BATCH_SIZE = 100;

    private final ReviewRepository reviewRepository;
    private final BookingFacade bookingFacade;
    private final ChatFacade chatFacade;
    private final ReviewRealtimePublisher realtimePublisher;
    private final PlatformTransactionManager transactionManager;
    private final Clock clock;

    ReviewWindowExpiryJob(ReviewRepository reviewRepository, BookingFacade bookingFacade, ChatFacade chatFacade,
            ReviewRealtimePublisher realtimePublisher, PlatformTransactionManager transactionManager, Clock clock) {
        this.reviewRepository = reviewRepository;
        this.bookingFacade = bookingFacade;
        this.chatFacade = chatFacade;
        this.realtimePublisher = realtimePublisher;
        this.transactionManager = transactionManager;
        this.clock = clock;
    }

    /**
     * Lich chay: 10 phut/lan ke tu khi lan truoc KET THUC, bat dau 2 phut sau khi app khoi dong (cho Flyway/seed
     * xong). 10 phut la con so SUY LUAN - han chot tinh theo ngay nen tre toi da 10 phut moi dong chat/Task la
     * chap nhan duoc (viec chan gui danh gia da dung gio, xem Javadoc class).
     */
    @Scheduled(initialDelayString = "PT2M", fixedDelayString = "PT10M")
    public void run() {
        expireDueWindows();
    }

    /** Quet va dong tung booking da het cua so danh gia - loi o 1 booking duoc ghi log va bo qua, quet tiep booking khac. */
    void expireDueWindows() {
        List<BookingSummary> due = bookingFacade.findReviewWindowExpired(BATCH_SIZE);
        for (BookingSummary booking : due) {
            try {
                expireOne(booking.applicationId());
            } catch (RuntimeException ex) {
                log.error("Khong dong duoc cua so danh gia cua application {}: {}", booking.applicationId(),
                        ex.getMessage(), ex);
            }
        }
    }

    /**
     * Xu ly dung 1 application trong transaction rieng: cong khai danh gia con HIDDEN, dong chat, dong Task (chot
     * cua so), roi bao realtime. Chat/Task/danh gia ghi chung 1 transaction nen khong bao gio dong chat ma Task
     * van mo (hoac nguoc lai) neu 1 buoc loi.
     */
    private void expireOne(UUID applicationId) {
        new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
            Instant now = clock.instant();
            for (Review review : reviewRepository.findByApplicationId(applicationId)) {
                if (review.getVisibilityStatus() == ReviewVisibilityStatus.HIDDEN) {
                    review.publish(now);
                }
            }
            chatFacade.closeChannelIfExists(applicationId, ChatSystemMessages.REVIEW_WINDOW_EXPIRED);
            bookingFacade.closeTaskAfterReviews(applicationId);
            realtimePublisher.publishReviewsUpdated(applicationId, now);
        });
    }
}
