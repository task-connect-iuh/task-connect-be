package vn.taskconnect.review.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;
import vn.taskconnect.booking.api.BookingFacade;
import vn.taskconnect.booking.api.BookingStatus;
import vn.taskconnect.booking.api.PaymentMethod;
import vn.taskconnect.booking.api.dto.BookingSummary;
import vn.taskconnect.chat.api.ChatFacade;
import vn.taskconnect.common.exception.BusinessException;
import vn.taskconnect.common.exception.ErrorCode;
import vn.taskconnect.review.api.ReviewVisibilityStatus;
import vn.taskconnect.review.api.dto.ReviewPairView;
import vn.taskconnect.review.api.dto.ReviewView;
import vn.taskconnect.review.entity.Review;
import vn.taskconnect.review.infrastructure.ReviewRealtimePublisher;
import vn.taskconnect.review.repository.ReviewRepository;
import vn.taskconnect.user.api.UserFacade;

/**
 * Unit test thuan tuy cho ReviewFacadeImpl - trong tam vao submit() (gate quyen/trang thai booking,
 * chan gui trung, cong khai dong thoi khi ca hai ben da gui) vi day la logic nghiep vu de sai
 * nhat cua module Review (xem docs/PROGRESS-REVIEW-MODULE.md).
 */
class ReviewFacadeImplTest {

    private static final Instant FIXED_NOW = Instant.parse("2026-10-07T10:00:00Z");
    private static final UUID APPLICATION_ID = UUID.randomUUID();
    private static final UUID TASK_ID = UUID.randomUUID();
    private static final UUID BOOKING_ID = UUID.randomUUID();
    private static final UUID POSTER_ID = UUID.randomUUID();
    private static final UUID TASKER_ID = UUID.randomUUID();
    private static final UUID STRANGER_ID = UUID.randomUUID();

    private final ReviewRepository reviewRepository = mock(ReviewRepository.class);
    private final BookingFacade bookingFacade = mock(BookingFacade.class);
    private final ChatFacade chatFacade = mock(ChatFacade.class);
    private final UserFacade userFacade = mock(UserFacade.class);
    private final ReviewRealtimePublisher realtimePublisher = mock(ReviewRealtimePublisher.class);
    private final ObjectMapper objectMapper = new ObjectMapper();
    private final ApplicationEventPublisher eventPublisher = mock(ApplicationEventPublisher.class);
    private final Clock clock = Clock.fixed(FIXED_NOW, ZoneOffset.UTC);
    private final ReviewFacadeImpl facade = new ReviewFacadeImpl(reviewRepository, bookingFacade, chatFacade,
            userFacade, realtimePublisher, objectMapper, eventPublisher, clock);

    {
        when(reviewRepository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
        // Gate "thanh toan THAT da xong" them 2026-11-10 (xem ReviewFacadeImpl.submit()) - stub
        // true o day lam mac dinh de cac test hanh vi danh gia khong bi chan nham; test nao can
        // kiem chung chinh gate nay se tu stub lai false (Mockito lay stub gan nhat).
        when(bookingFacade.isSettlementComplete(APPLICATION_ID)).thenReturn(true);
    }

    private BookingSummary completedBooking() {
        return new BookingSummary(BOOKING_ID, APPLICATION_ID, TASK_ID, POSTER_ID, TASKER_ID, 500_000L,
                PaymentMethod.FULL_ESCROW, BookingStatus.COMPLETED, FIXED_NOW, 40_000L, 460_000L, null, null,
                // escrowStatus (them 2026-11-14): null o day la dung - chi tra cuu cho booking
                // PENDING_ESCROW/CANCELLED, booking COMPLETED khong can.
                null, FIXED_NOW, null, null, null, null, 0);
    }

    @Test
    void should_saveHiddenReview_when_posterSubmitsFirst_onCompletedBooking() {
        when(bookingFacade.findByApplicationId(APPLICATION_ID)).thenReturn(Optional.of(completedBooking()));
        when(reviewRepository.findByApplicationIdAndReviewerId(APPLICATION_ID, POSTER_ID)).thenReturn(Optional.empty());
        when(reviewRepository.findByApplicationIdAndReviewerId(APPLICATION_ID, TASKER_ID)).thenReturn(Optional.empty());

        ReviewView view = facade.submit(APPLICATION_ID, POSTER_ID, 5, "Rất hài lòng", null);

        assertThat(view.visibilityStatus()).isEqualTo(ReviewVisibilityStatus.HIDDEN);
        assertThat(view.revieweeId()).isEqualTo(TASKER_ID);
    }

    @Test
    void should_throwForbidden_when_submitCalledByStranger() {
        when(bookingFacade.findByApplicationId(APPLICATION_ID)).thenReturn(Optional.of(completedBooking()));

        assertThatThrownBy(() -> facade.submit(APPLICATION_ID, STRANGER_ID, 5, null, null))
                .isInstanceOf(BusinessException.class)
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.FORBIDDEN);
    }

    @Test
    void should_throwTaskNotCompleted_when_bookingNotCompletedYet() {
        BookingSummary confirmedBooking = new BookingSummary(BOOKING_ID, APPLICATION_ID, TASK_ID, POSTER_ID,
                TASKER_ID, 500_000L, PaymentMethod.FULL_ESCROW, BookingStatus.CONFIRMED, FIXED_NOW, null, null, null,
                null, null, null, null, null, null, null, 0);
        when(bookingFacade.findByApplicationId(APPLICATION_ID)).thenReturn(Optional.of(confirmedBooking));

        assertThatThrownBy(() -> facade.submit(APPLICATION_ID, POSTER_ID, 5, null, null))
                .isInstanceOf(BusinessException.class)
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.TASK_NOT_COMPLETED);
    }

    @Test
    void should_throwAlreadyReviewed_when_submitCalledTwiceBySameReviewer() {
        when(bookingFacade.findByApplicationId(APPLICATION_ID)).thenReturn(Optional.of(completedBooking()));
        Review existing = Review.submit(UUID.randomUUID(), APPLICATION_ID, POSTER_ID, TASKER_ID, 5, null, null, FIXED_NOW);
        when(reviewRepository.findByApplicationIdAndReviewerId(APPLICATION_ID, POSTER_ID))
                .thenReturn(Optional.of(existing));

        assertThatThrownBy(() -> facade.submit(APPLICATION_ID, POSTER_ID, 4, null, null))
                .isInstanceOf(BusinessException.class)
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.ALREADY_REVIEWED);
    }

    @Test
    void should_publishBothReviews_when_counterpartAlreadySubmitted() {
        when(bookingFacade.findByApplicationId(APPLICATION_ID)).thenReturn(Optional.of(completedBooking()));
        when(reviewRepository.findByApplicationIdAndReviewerId(APPLICATION_ID, TASKER_ID)).thenReturn(Optional.empty());
        Review posterReview = Review.submit(UUID.randomUUID(), APPLICATION_ID, POSTER_ID, TASKER_ID, 5, null, null, FIXED_NOW);
        when(reviewRepository.findByApplicationIdAndReviewerId(APPLICATION_ID, POSTER_ID))
                .thenReturn(Optional.of(posterReview));

        ReviewView view = facade.submit(APPLICATION_ID, TASKER_ID, 4, "Thanh toán đúng hạn", List.of("Thanh toán đúng hạn"));

        assertThat(view.visibilityStatus()).isEqualTo(ReviewVisibilityStatus.PUBLISHED);
        assertThat(view.tags()).containsExactly("Thanh toán đúng hạn");
        assertThat(posterReview.getVisibilityStatus()).isEqualTo(ReviewVisibilityStatus.PUBLISHED);
        // Poster (nguoi da gui truoc do, dang dung im o the "cho doi phuong") phai duoc bao qua
        // WebSocket de tu goi lai GET /reviews - xem Javadoc ReviewRealtimePublisher.
        verify(realtimePublisher).publishReviewsUpdated(APPLICATION_ID, FIXED_NOW);
    }

    @Test
    void should_returnMineAlwaysAndTheirsOnlyWhenPublished() {
        when(bookingFacade.findByApplicationId(APPLICATION_ID)).thenReturn(Optional.of(completedBooking()));
        Review mine = Review.submit(UUID.randomUUID(), APPLICATION_ID, POSTER_ID, TASKER_ID, 5, null, null, FIXED_NOW);
        Review theirsHidden = Review.submit(UUID.randomUUID(), APPLICATION_ID, TASKER_ID, POSTER_ID, 4, null, null, FIXED_NOW);
        when(reviewRepository.findByApplicationId(APPLICATION_ID)).thenReturn(List.of(mine, theirsHidden));

        ReviewPairView pairBeforePublish = facade.findForApplication(APPLICATION_ID, POSTER_ID);
        assertThat(pairBeforePublish.mine()).isNotNull();
        assertThat(pairBeforePublish.theirs()).isNull();

        theirsHidden.publish(FIXED_NOW);
        ReviewPairView pairAfterPublish = facade.findForApplication(APPLICATION_ID, POSTER_ID);
        assertThat(pairAfterPublish.theirs()).isNotNull();
    }

    @Test
    void should_throwForbidden_when_findForApplicationCalledByStranger() {
        when(bookingFacade.findByApplicationId(APPLICATION_ID)).thenReturn(Optional.of(completedBooking()));

        assertThatThrownBy(() -> facade.findForApplication(APPLICATION_ID, STRANGER_ID))
                .isInstanceOf(BusinessException.class)
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.FORBIDDEN);
    }
}
