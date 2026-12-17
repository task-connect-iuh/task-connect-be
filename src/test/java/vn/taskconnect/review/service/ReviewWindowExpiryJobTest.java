package vn.taskconnect.review.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.SimpleTransactionStatus;
import vn.taskconnect.booking.api.BookingFacade;
import vn.taskconnect.booking.api.BookingStatus;
import vn.taskconnect.booking.api.PaymentMethod;
import vn.taskconnect.booking.api.dto.BookingSummary;
import vn.taskconnect.chat.api.ChatFacade;
import vn.taskconnect.chat.api.ChatSystemMessages;
import vn.taskconnect.review.api.ReputationRole;
import vn.taskconnect.review.api.ReviewVisibilityStatus;
import vn.taskconnect.review.entity.Review;
import vn.taskconnect.review.infrastructure.ReviewRealtimePublisher;
import vn.taskconnect.review.repository.ReviewRepository;

/**
 * Unit test cho ReviewWindowExpiryJob (2026-11-09): het cua so danh gia thi cong khai danh gia da gui, dong chat,
 * chot Task, bao realtime; 1 booking loi khong lam hong cac booking con lai.
 */
class ReviewWindowExpiryJobTest {

    private static final Instant NOW = Instant.parse("2026-11-09T10:00:00Z");
    private static final UUID POSTER_ID = UUID.randomUUID();
    private static final UUID TASKER_ID = UUID.randomUUID();

    private final ReviewRepository reviewRepository = mock(ReviewRepository.class);
    private final BookingFacade bookingFacade = mock(BookingFacade.class);
    private final ChatFacade chatFacade = mock(ChatFacade.class);
    private final ReviewRealtimePublisher realtimePublisher = mock(ReviewRealtimePublisher.class);
    private final PlatformTransactionManager transactionManager = mock(PlatformTransactionManager.class);
    private final Clock clock = Clock.fixed(NOW, ZoneOffset.UTC);
    private final ReviewWindowExpiryJob job = new ReviewWindowExpiryJob(reviewRepository, bookingFacade, chatFacade,
            realtimePublisher, transactionManager, clock);

    /** Booking COMPLETED da qua han, chi application id la quan trong voi job. */
    private BookingSummary expiredBooking(UUID applicationId) {
        return new BookingSummary(UUID.randomUUID(), applicationId, UUID.randomUUID(), POSTER_ID, TASKER_ID, 500_000L,
                PaymentMethod.FULL_ESCROW, BookingStatus.COMPLETED, NOW, 40_000L, 460_000L, NOW, NOW, null, null,
                null, NOW, null, null, null, null, 0, NOW, null, null);
    }

    /** TransactionTemplate can getTransaction() tra ve status khac null de chay callback. */
    private void stubTransactionManager() {
        when(transactionManager.getTransaction(any())).thenReturn(new SimpleTransactionStatus());
    }

    /** Ben da gui danh gia (HIDDEN), ben kia khong gui: danh gia duoc cong khai, chat dong, Task chot, realtime bao. */
    @Test
    void should_publishHiddenReviewAndCloseEverything_when_onlyOneSideReviewed() {
        stubTransactionManager();
        UUID applicationId = UUID.randomUUID();
        Review hidden = Review.submit(UUID.randomUUID(), applicationId, POSTER_ID, TASKER_ID, ReputationRole.TASKER, 5, null, null, NOW);
        when(bookingFacade.findReviewWindowExpired(100)).thenReturn(List.of(expiredBooking(applicationId)));
        when(reviewRepository.findByApplicationId(applicationId)).thenReturn(List.of(hidden));

        job.expireDueWindows();

        assertThat(hidden.getVisibilityStatus()).isEqualTo(ReviewVisibilityStatus.PUBLISHED);
        verify(chatFacade).closeChannelIfExists(applicationId, ChatSystemMessages.REVIEW_WINDOW_EXPIRED);
        verify(bookingFacade).closeTaskAfterReviews(applicationId);
        verify(realtimePublisher).publishReviewsUpdated(applicationId, NOW);
    }

    /** Khong ai danh gia: khong co gi de cong khai nhung chat va Task van phai dong. */
    @Test
    void should_stillCloseChatAndTask_when_nobodyReviewed() {
        stubTransactionManager();
        UUID applicationId = UUID.randomUUID();
        when(bookingFacade.findReviewWindowExpired(100)).thenReturn(List.of(expiredBooking(applicationId)));
        when(reviewRepository.findByApplicationId(applicationId)).thenReturn(List.of());

        job.expireDueWindows();

        verify(chatFacade).closeChannelIfExists(eq(applicationId), anyString());
        verify(bookingFacade).closeTaskAfterReviews(applicationId);
    }

    /** Khong co booking nao het han thi job khong lam gi. */
    @Test
    void should_doNothing_when_noBookingExpired() {
        when(bookingFacade.findReviewWindowExpired(100)).thenReturn(List.of());

        job.expireDueWindows();

        verify(chatFacade, never()).closeChannelIfExists(any(), anyString());
        verify(bookingFacade, never()).closeTaskAfterReviews(any());
    }

    /** 1 booking loi (vd Task o trang thai la) bi bo qua, booking ke tiep van duoc dong. */
    @Test
    void should_continueWithNextBooking_when_oneBookingFails() {
        stubTransactionManager();
        UUID failing = UUID.randomUUID();
        UUID healthy = UUID.randomUUID();
        when(bookingFacade.findReviewWindowExpired(100))
                .thenReturn(List.of(expiredBooking(failing), expiredBooking(healthy)));
        when(reviewRepository.findByApplicationId(any())).thenReturn(List.of());
        doThrow(new IllegalStateException("task khong o COMPLETED")).when(bookingFacade).closeTaskAfterReviews(failing);

        job.expireDueWindows();

        verify(bookingFacade).closeTaskAfterReviews(healthy);
        verify(chatFacade).closeChannelIfExists(eq(healthy), anyString());
    }
}
