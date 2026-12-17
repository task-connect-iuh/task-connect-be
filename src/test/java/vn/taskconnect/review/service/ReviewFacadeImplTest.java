package vn.taskconnect.review.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Clock;
import java.time.Duration;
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
import vn.taskconnect.review.api.ReputationRole;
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

    /** Booking COMPLETED con trong cua so danh gia (han chot 14 ngay sau FIXED_NOW). */
    private BookingSummary completedBooking() {
        return completedBookingWithWindowEnd(FIXED_NOW.plus(Duration.ofDays(14)));
    }

    /** Booking COMPLETED voi han chot danh gia tuy y - dung de dung truong hop da het cua so. */
    private BookingSummary completedBookingWithWindowEnd(Instant reviewWindowEndsAt) {
        return new BookingSummary(BOOKING_ID, APPLICATION_ID, TASK_ID, POSTER_ID, TASKER_ID, 500_000L,
                PaymentMethod.FULL_ESCROW, BookingStatus.COMPLETED, FIXED_NOW, 40_000L, 460_000L, FIXED_NOW, FIXED_NOW,
                null, null,
                // escrowStatus (them 2026-11-14): null o day la dung - chi tra cuu cho booking
                // PENDING_ESCROW/CANCELLED, booking COMPLETED khong can.
                null, FIXED_NOW, null, null, null, null, 0, reviewWindowEndsAt, null, null);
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
                TASKER_ID, 500_000L, PaymentMethod.FULL_ESCROW, BookingStatus.CONFIRMED, FIXED_NOW, null, null,
                FIXED_NOW, null, null, null, null, null, null, null, null, null, 0, null, null, null);
        when(bookingFacade.findByApplicationId(APPLICATION_ID)).thenReturn(Optional.of(confirmedBooking));

        assertThatThrownBy(() -> facade.submit(APPLICATION_ID, POSTER_ID, 5, null, null))
                .isInstanceOf(BusinessException.class)
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.TASK_NOT_COMPLETED);
    }

    @Test
    void should_throwAlreadyReviewed_when_submitCalledTwiceBySameReviewer() {
        when(bookingFacade.findByApplicationId(APPLICATION_ID)).thenReturn(Optional.of(completedBooking()));
        Review existing = Review.submit(UUID.randomUUID(), APPLICATION_ID, POSTER_ID, TASKER_ID, ReputationRole.TASKER, 5, null, null, FIXED_NOW);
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
        Review posterReview = Review.submit(UUID.randomUUID(), APPLICATION_ID, POSTER_ID, TASKER_ID, ReputationRole.TASKER, 5, null, null, FIXED_NOW);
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
        Review mine = Review.submit(UUID.randomUUID(), APPLICATION_ID, POSTER_ID, TASKER_ID, ReputationRole.TASKER, 5, null, null, FIXED_NOW);
        Review theirsHidden = Review.submit(UUID.randomUUID(), APPLICATION_ID, TASKER_ID, POSTER_ID, ReputationRole.POSTER, 4, null, null, FIXED_NOW);
        when(reviewRepository.findByApplicationId(APPLICATION_ID)).thenReturn(List.of(mine, theirsHidden));

        ReviewPairView pairBeforePublish = facade.findForApplication(APPLICATION_ID, POSTER_ID);
        assertThat(pairBeforePublish.mine()).isNotNull();
        assertThat(pairBeforePublish.theirs()).isNull();

        theirsHidden.publish(FIXED_NOW);
        ReviewPairView pairAfterPublish = facade.findForApplication(APPLICATION_ID, POSTER_ID);
        assertThat(pairAfterPublish.theirs()).isNotNull();
    }

    /** Het cua so danh gia: tu choi gui moi, KHONG luu gi va KHONG dong chat/Task (viec do la cua ReviewWindowExpiryJob). */
    @Test
    void should_throwReviewWindowExpired_when_submitAfterWindowEnd() {
        when(bookingFacade.findByApplicationId(APPLICATION_ID))
                .thenReturn(Optional.of(completedBookingWithWindowEnd(FIXED_NOW)));

        assertThatThrownBy(() -> facade.submit(APPLICATION_ID, POSTER_ID, 5, null, null))
                .isInstanceOf(BusinessException.class)
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.REVIEW_WINDOW_EXPIRED);
        verify(reviewRepository, never()).save(any());
        verify(bookingFacade, never()).closeTaskAfterReviews(any());
    }

    /** Con 1 giay truoc han chot van gui duoc - moc het han la "bay gio >= han chot". */
    @Test
    void should_acceptSubmit_when_oneSecondBeforeWindowEnd() {
        when(bookingFacade.findByApplicationId(APPLICATION_ID))
                .thenReturn(Optional.of(completedBookingWithWindowEnd(FIXED_NOW.plusSeconds(1))));
        when(reviewRepository.findByApplicationIdAndReviewerId(any(), any())).thenReturn(Optional.empty());

        ReviewView view = facade.submit(APPLICATION_ID, POSTER_ID, 5, null, null);

        assertThat(view.visibilityStatus()).isEqualTo(ReviewVisibilityStatus.HIDDEN);
    }

    /** findForApplication tra han chot va co windowClosed de FE an form / hien thong bao het han. */
    @Test
    void should_exposeWindowEndAndClosedFlag_when_findForApplication() {
        Instant windowEnd = FIXED_NOW.plus(Duration.ofDays(14));
        when(bookingFacade.findByApplicationId(APPLICATION_ID)).thenReturn(Optional.of(completedBookingWithWindowEnd(windowEnd)));
        when(reviewRepository.findByApplicationId(APPLICATION_ID)).thenReturn(List.of());

        ReviewPairView open = facade.findForApplication(APPLICATION_ID, POSTER_ID);
        assertThat(open.windowEndsAt()).isEqualTo(windowEnd);
        assertThat(open.windowClosed()).isFalse();

        when(bookingFacade.findByApplicationId(APPLICATION_ID))
                .thenReturn(Optional.of(completedBookingWithWindowEnd(FIXED_NOW.minusSeconds(1))));
        assertThat(facade.findForApplication(APPLICATION_ID, POSTER_ID).windowClosed()).isTrue();
    }

    /** Gia lap ket qua gop cua repository (interface projection cua Spring Data). */
    private ReviewRepository.ReputationAggregate aggregate(Long count, Double average) {
        return new ReviewRepository.ReputationAggregate() {
            @Override
            public Long getReviewCount() {
                return count;
            }

            @Override
            public Double getAverageScore() {
                return average;
            }
        };
    }

    /** Diem uy tin = trung binh cong don gian, lam tron 2 chu so; chi tinh danh gia PUBLISHED. */
    @Test
    void should_returnSimpleAverageRoundedToTwoDecimals_when_accountHasPublishedReviews() {
        // (5 + 4 + 5) / 3 = 4,666... -> 4,67
        when(reviewRepository.aggregateByReviewee(TASKER_ID, ReputationRole.TASKER, ReviewVisibilityStatus.PUBLISHED))
                .thenReturn(aggregate(3L, 14.0 / 3));

        var reputation = facade.getReputation(TASKER_ID, ReputationRole.TASKER);

        assertThat(reputation.accountId()).isEqualTo(TASKER_ID);
        assertThat(reputation.role()).isEqualTo(ReputationRole.TASKER);
        assertThat(reputation.averageScore()).isEqualTo(4.67);
        assertThat(reputation.reviewCount()).isEqualTo(3L);
    }

    /** Poster va Tasker tinh RIENG: cung 1 tai khoan co diem Tasker 5,0 va diem Poster 2,0, khong gop. */
    @Test
    void should_keepRolesSeparate_when_sameAccountHasBothTaskerAndPosterReviews() {
        when(reviewRepository.aggregateByReviewee(TASKER_ID, ReputationRole.TASKER, ReviewVisibilityStatus.PUBLISHED))
                .thenReturn(aggregate(2L, 5.0));
        when(reviewRepository.aggregateByReviewee(TASKER_ID, ReputationRole.POSTER, ReviewVisibilityStatus.PUBLISHED))
                .thenReturn(aggregate(1L, 2.0));

        assertThat(facade.getReputation(TASKER_ID, ReputationRole.TASKER).averageScore()).isEqualTo(5.0);
        assertThat(facade.getReputation(TASKER_ID, ReputationRole.POSTER).averageScore()).isEqualTo(2.0);
    }

    /** Luc gui, vai tro nguoi duoc danh gia duoc ghi theo booking: Poster cham Tasker -> TASKER, Tasker cham Poster -> POSTER. */
    @Test
    void should_recordRevieweeRoleFromBooking_when_submit() {
        when(bookingFacade.findByApplicationId(APPLICATION_ID)).thenReturn(Optional.of(completedBooking()));
        when(reviewRepository.findByApplicationIdAndReviewerId(any(), any())).thenReturn(Optional.empty());
        org.mockito.ArgumentCaptor<Review> saved = org.mockito.ArgumentCaptor.forClass(Review.class);

        facade.submit(APPLICATION_ID, POSTER_ID, 5, null, null);
        facade.submit(APPLICATION_ID, TASKER_ID, 4, null, null);

        verify(reviewRepository, org.mockito.Mockito.times(2)).save(saved.capture());
        assertThat(saved.getAllValues().get(0).getRevieweeRole()).isEqualTo(ReputationRole.TASKER);
        assertThat(saved.getAllValues().get(1).getRevieweeRole()).isEqualTo(ReputationRole.POSTER);
    }

    /** Chua co danh gia cong khai nao: khong co diem (null), khong phai 0 sao. */
    @Test
    void should_returnNullAverageAndZeroCount_when_noPublishedReview() {
        when(reviewRepository.aggregateByReviewee(TASKER_ID, ReputationRole.TASKER, ReviewVisibilityStatus.PUBLISHED))
                .thenReturn(aggregate(0L, null));

        var reputation = facade.getReputation(TASKER_ID, ReputationRole.TASKER);

        assertThat(reputation.averageScore()).isNull();
        assertThat(reputation.reviewCount()).isZero();
    }

    @Test
    void should_throwForbidden_when_findForApplicationCalledByStranger() {
        when(bookingFacade.findByApplicationId(APPLICATION_ID)).thenReturn(Optional.of(completedBooking()));

        assertThatThrownBy(() -> facade.findForApplication(APPLICATION_ID, STRANGER_ID))
                .isInstanceOf(BusinessException.class)
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.FORBIDDEN);
    }
}
