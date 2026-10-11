package vn.taskconnect.review.service;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.taskconnect.booking.api.BookingFacade;
import vn.taskconnect.booking.api.BookingStatus;
import vn.taskconnect.booking.api.dto.BookingSummary;
import vn.taskconnect.chat.api.ChatFacade;
import vn.taskconnect.chat.api.ChatSystemMessages;
import vn.taskconnect.common.exception.BusinessException;
import vn.taskconnect.common.exception.ErrorCode;
import vn.taskconnect.review.api.ReviewFacade;
import vn.taskconnect.review.api.ReviewVisibilityStatus;
import vn.taskconnect.review.api.dto.ReviewPairView;
import vn.taskconnect.review.api.dto.ReviewView;
import vn.taskconnect.review.entity.Review;
import vn.taskconnect.review.infrastructure.ReviewRealtimePublisher;
import vn.taskconnect.review.repository.ReviewRepository;
import vn.taskconnect.user.api.UserFacade;
import vn.taskconnect.user.api.dto.UserProfileSummary;

/**
 * Trien khai duy nhat cua ReviewFacade - khong module nao khac trong review duoc implements
 * interface nay. Phu thuoc BookingFacade (Review -> Booking, dong bo - CHUA duoc liet ke trong
 * 10-module-boundary.md truoc dot nay, bo sung cung luc) de biet posterId/taskerId/status cua
 * booking gan voi 1 application, va ChatFacade (Review -> Chat, dong bo, da cho phep san) de
 * gui SYSTEM message - KHAC BookingFacadeImpl, o day AN TOAN inject truc tiep ChatFacade vi
 * khong co chieu nguoc lai (Chat khong phu thuoc ReviewFacade, xem Javadoc
 * BookingFacadeImpl ve ly do phai tranh lam vay o do). Tu 2026-10-07 them ReviewRealtimePublisher
 * (ha tang ky thuat trong chinh module nay, khong phai Facade) de ben da gui truoc do tu cap
 * nhat khi danh gia vua duoc CONG KHAI, khong can tai lai trang.
 */
@Service
class ReviewFacadeImpl implements ReviewFacade {

    private final ReviewRepository reviewRepository;
    private final BookingFacade bookingFacade;
    private final ChatFacade chatFacade;
    private final UserFacade userFacade;
    private final ReviewRealtimePublisher realtimePublisher;
    private final Clock clock;

    ReviewFacadeImpl(ReviewRepository reviewRepository, BookingFacade bookingFacade, ChatFacade chatFacade,
            UserFacade userFacade, ReviewRealtimePublisher realtimePublisher, Clock clock) {
        this.reviewRepository = reviewRepository;
        this.bookingFacade = bookingFacade;
        this.chatFacade = chatFacade;
        this.userFacade = userFacade;
        this.realtimePublisher = realtimePublisher;
        this.clock = clock;
    }

    /**
     * Gui 1 danh gia - xem Javadoc ReviewFacade.submit(). Sau khi luu, kiem tra ben kia
     * (revieweeId) da gui danh gia cho application nay chua - neu co, publish() CA HAI trong
     * cung transaction (dung tinh than "cong khai cung luc", xem Javadoc ReviewVisibilityStatus).
     * Gui SYSTEM message tuong ung qua Chat NGAY sau, KHONG lo diem so/noi dung khi chua publish.
     */
    @Override
    @Transactional
    public ReviewView submit(UUID applicationId, UUID reviewerAccountId, int score, String comment) {
        BookingSummary booking = requireCompletedBookingForParty(applicationId, reviewerAccountId);
        UUID revieweeId = booking.posterId().equals(reviewerAccountId) ? booking.taskerId() : booking.posterId();

        if (reviewRepository.findByApplicationIdAndReviewerId(applicationId, reviewerAccountId).isPresent()) {
            throw new BusinessException(ErrorCode.ALREADY_REVIEWED);
        }

        Instant now = clock.instant();
        Review review = Review.submit(UUID.randomUUID(), applicationId, reviewerAccountId, revieweeId, score,
                comment, now);
        reviewRepository.save(review);

        Optional<Review> counterpart = reviewRepository.findByApplicationIdAndReviewerId(applicationId, revieweeId);
        if (counterpart.isPresent()) {
            review.publish(now);
            counterpart.get().publish(now);
            chatFacade.postSystemMessageIfOpen(applicationId, ChatSystemMessages.REVIEWS_PUBLISHED);
        } else {
            chatFacade.postSystemMessageIfOpen(applicationId,
                    ChatSystemMessages.reviewSubmittedAwaitingCounterpart(resolveDisplayName(reviewerAccountId)));
        }
        // Bao ben kia (du da gui truoc do hay chua) tu goi lai GET /reviews - quan trong nhat la
        // truong hop counterpart.isPresent(): ben do dang dung im o the "cho doi phuong", day la
        // cach DUY NHAT de ho biet danh gia vua cong khai ma khong can tai lai trang.
        realtimePublisher.publishReviewsUpdated(applicationId, now);

        return toView(review);
    }

    /** Cap danh gia tu goc nhin 1 nguoi xem - xem Javadoc ReviewFacade.findForApplication(). */
    @Override
    @Transactional(readOnly = true)
    public ReviewPairView findForApplication(UUID applicationId, UUID viewerAccountId) {
        requirePartyOfApplication(applicationId, viewerAccountId);
        List<Review> reviews = reviewRepository.findByApplicationId(applicationId);
        ReviewView mine = reviews.stream()
                .filter(r -> r.getReviewerId().equals(viewerAccountId))
                .findFirst()
                .map(this::toView)
                .orElse(null);
        ReviewView theirs = reviews.stream()
                .filter(r -> !r.getReviewerId().equals(viewerAccountId) && r.getVisibilityStatus() == ReviewVisibilityStatus.PUBLISHED)
                .findFirst()
                .map(this::toView)
                .orElse(null);
        return new ReviewPairView(mine, theirs);
    }

    /**
     * Booking gan voi application PHAI dang COMPLETED VA actingAccountId PHAI la Poster/Tasker
     * cua booking do - dung chung cho submit() (can ca 2 dieu kien) va requirePartyOfApplication()
     * (chi can dieu kien quyen, tai su dung booking da tim duoc).
     */
    private BookingSummary requireCompletedBookingForParty(UUID applicationId, UUID actingAccountId) {
        BookingSummary booking = requirePartyOfApplication(applicationId, actingAccountId);
        if (booking.status() != BookingStatus.COMPLETED) {
            throw new BusinessException(ErrorCode.TASK_NOT_COMPLETED);
        }
        return booking;
    }

    /** Booking gan voi application PHAI ton tai VA actingAccountId PHAI la Poster/Tasker cua booking do. */
    private BookingSummary requirePartyOfApplication(UUID applicationId, UUID actingAccountId) {
        BookingSummary booking = bookingFacade.findByApplicationId(applicationId)
                .orElseThrow(() -> new BusinessException(ErrorCode.TASK_NOT_COMPLETED));
        if (!booking.posterId().equals(actingAccountId) && !booking.taskerId().equals(actingAccountId)) {
            throw new BusinessException(ErrorCode.FORBIDDEN);
        }
        return booking;
    }

    /** Ten hien thi cua 1 tai khoan, null-an-toan neu khong tim duoc profile - dung cho SYSTEM message. */
    private String resolveDisplayName(UUID accountId) {
        return userFacade.findProfile(accountId).map(UserProfileSummary::fullName).orElse(null);
    }

    /** Anh xa entity Review sang DTO cong khai ReviewView. */
    private ReviewView toView(Review review) {
        return new ReviewView(review.getId(), review.getApplicationId(), review.getReviewerId(),
                review.getRevieweeId(), review.getScore(), review.getComment(), review.getVisibilityStatus(),
                review.getCreatedAt());
    }
}
