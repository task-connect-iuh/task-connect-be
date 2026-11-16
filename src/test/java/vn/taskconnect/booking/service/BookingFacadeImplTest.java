package vn.taskconnect.booking.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;
import vn.taskconnect.admin.api.AdminFacade;
import vn.taskconnect.booking.api.BookingStatus;
import vn.taskconnect.booking.api.PaymentMethod;
import vn.taskconnect.booking.api.dto.BookingSummary;
import vn.taskconnect.booking.entity.Booking;
import vn.taskconnect.booking.repository.BookingRepository;
import vn.taskconnect.common.exception.BusinessException;
import vn.taskconnect.common.exception.ErrorCode;
import vn.taskconnect.payment.api.EscrowHoldStatus;
import vn.taskconnect.payment.api.PaymentFacade;
import vn.taskconnect.booking.infrastructure.BookingRealtimePublisher;
import vn.taskconnect.payment.api.dto.EscrowHoldSummary;
import vn.taskconnect.task.api.TaskFacade;

/**
 * Unit test thuan tuy cho BookingFacadeImpl.createFromApplication() - trong tam vao
 * computeHoldAmount() (NGUON SU THAT DUY NHAT cho so tien giu theo tung PaymentMethod, xem
 * docs/PROGRESS-PAYMENT-MODULE.md) vi day la logic tien bac de sai nhat trong dot 2026-10-02. Tu
 * 2026-10-07 them test cho vong doi di chuyen/lam viec that (startMoving()/markArrived()/
 * startWorking()/updateTaskerLocation()) VA cho publishStatusChange() (auto-refresh UI khong
 * can tai lai trang).
 */
class BookingFacadeImplTest {

    private static final Instant FIXED_NOW = Instant.parse("2026-10-02T10:00:00Z");
    private static final UUID APPLICATION_ID = UUID.randomUUID();
    private static final UUID TASK_ID = UUID.randomUUID();
    private static final UUID POSTER_ID = UUID.randomUUID();
    private static final UUID TASKER_ID = UUID.randomUUID();

    private final BookingRepository bookingRepository = mock(BookingRepository.class);
    private final TaskFacade taskFacade = mock(TaskFacade.class);
    private final PaymentFacade paymentFacade = mock(PaymentFacade.class);
    private final AdminFacade adminFacade = mock(AdminFacade.class);
    private final BookingRealtimePublisher realtimePublisher = mock(BookingRealtimePublisher.class);
    private final ApplicationEventPublisher eventPublisher = mock(ApplicationEventPublisher.class);
    private final Clock clock = Clock.fixed(FIXED_NOW, ZoneOffset.UTC);
    private final BookingFacadeImpl facade = new BookingFacadeImpl(
            bookingRepository, taskFacade, paymentFacade, adminFacade, realtimePublisher, eventPublisher, clock);

    {
        // createFromApplication() doc 2 tham so nay 1 LAN de chot (snapshot) vao booking moi
        // (quyet dinh nguoi dung 2026-11-13, xem Javadoc Booking.getPlatformFeeRate()/
        // getBookingCancellationWindowHours()) - stub mac dinh o day de moi test goi
        // facade.createFromApplication() khong bi NPE/gia tri sai lech, tru test nao can gia tri
        // khac se tu stub lai (Mockito lay stub gan nhat).
        when(adminFacade.getPlatformFeeRate()).thenReturn(new BigDecimal("0.08"));
        when(adminFacade.getBookingCancellationWindowHours()).thenReturn(24L);
    }

    private void stubHoldInitial() {
        // Checkpoint 8: gate "phai co tai khoan ngan hang VERIFIED truoc khi tao booking" chay
        // TRUOC holdInitial() - stub true o day de cac test hanh vi thanh cong khong bi chan nham.
        when(paymentFacade.hasVerifiedBankAccount(TASKER_ID)).thenReturn(true);
        when(paymentFacade.holdInitial(any(), eq(POSTER_ID), eq(TASKER_ID), anyLong()))
                .thenAnswer(invocation -> new EscrowHoldSummary(UUID.randomUUID(), invocation.getArgument(0),
                        invocation.getArgument(3), EscrowHoldStatus.PENDING, FIXED_NOW, null, null));
    }

    /**
     * createFromApplication() tu dot tich hop PayOS thuc dung saveAndFlush() (khong phai save())
     * de UNIQUE constraint pending_escrow_guard (V76) co co hoi nem loi THAT SU trong request,
     * xem Javadoc BookingFacadeImpl.createFromApplication().
     */
    @Test
    void should_holdFullFeeBase_when_paymentMethodIsFullEscrow() {
        stubHoldInitial();
        when(bookingRepository.saveAndFlush(any(Booking.class))).thenAnswer(invocation -> invocation.getArgument(0));

        BookingSummary summary = facade.createFromApplication(APPLICATION_ID, TASK_ID, POSTER_ID, TASKER_ID,
                500_000L, PaymentMethod.FULL_ESCROW, FIXED_NOW);

        verify(paymentFacade).holdInitial(any(), eq(POSTER_ID), eq(TASKER_ID), eq(500_000L));
        // Tu dot tich hop PayOS thuc: booking bat dau PENDING_ESCROW (cho Poster thanh toan that),
        // KHONG con CONFIRMED ngay trong request nay - xem Javadoc Booking.createFromApplication().
        assertThat(summary.status()).isEqualTo(BookingStatus.PENDING_ESCROW);
        assertThat(summary.paymentMethod()).isEqualTo(PaymentMethod.FULL_ESCROW);
        assertThat(summary.feeBaseAmount()).isEqualTo(500_000L);
    }

    /**
     * FEE_ONLY_ESCROW (luong "tra tien mat", quyet dinh nguoi dung 2026-10-15) KHONG con giu
     * truoc gi qua PayOS nua - booking tao THANG CONFIRMED, KHONG goi holdInitial()/
     * hasVerifiedBankAccount() (khong co giai ngan tu dong cho payment method nay, xem Javadoc
     * Booking.createConfirmedForCashPayment()). Test nay THAY THE
     * should_holdOnlyPlatformFeeRoundedDown_when_paymentMethodIsFeeOnlyEscrow cu (kiem tra hanh
     * vi giu truoc 8% qua PayOS - khong con dung tu khi doi sang tien mat).
     */
    @Test
    void should_confirmDirectlyWithoutHoldingAnything_when_paymentMethodIsFeeOnlyEscrow() {
        when(bookingRepository.saveAndFlush(any(Booking.class))).thenAnswer(invocation -> invocation.getArgument(0));

        BookingSummary summary = facade.createFromApplication(APPLICATION_ID, TASK_ID, POSTER_ID, TASKER_ID,
                333_333L, PaymentMethod.FEE_ONLY_ESCROW, FIXED_NOW);

        verify(paymentFacade, never()).holdInitial(any(), any(), any(), anyLong());
        verify(paymentFacade, never()).hasVerifiedBankAccount(any());
        assertThat(summary.status()).isEqualTo(BookingStatus.CONFIRMED);
        assertThat(summary.paymentMethod()).isEqualTo(PaymentMethod.FEE_ONLY_ESCROW);
        assertThat(summary.feeBaseAmount()).isEqualTo(333_333L);
    }

    @Test
    void should_throwEscrowPaymentInProgress_when_taskAlreadyHasPendingEscrowBooking() {
        when(bookingRepository.existsByTaskIdAndStatus(TASK_ID, BookingStatus.PENDING_ESCROW)).thenReturn(true);

        assertThatThrownBy(() -> facade.createFromApplication(APPLICATION_ID, TASK_ID, POSTER_ID, TASKER_ID,
                500_000L, PaymentMethod.FULL_ESCROW, FIXED_NOW))
                .isInstanceOf(BusinessException.class)
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.ESCROW_PAYMENT_IN_PROGRESS);
        verify(paymentFacade, never()).holdInitial(any(), any(), any(), anyLong());
    }

    @Test
    void should_throwBankAccountNotVerifiedForBooking_when_taskerHasNoVerifiedBankAccount() {
        // Lop chan phong thu thu 2 (Checkpoint 8) - Task/Matching da chan truoc do, nhung
        // BookingFacadeImpl van phai tu kiem tra lai, khong duoc tin tuong mu caller.
        when(bookingRepository.existsByTaskIdAndStatus(TASK_ID, BookingStatus.PENDING_ESCROW)).thenReturn(false);
        when(paymentFacade.hasVerifiedBankAccount(TASKER_ID)).thenReturn(false);

        assertThatThrownBy(() -> facade.createFromApplication(APPLICATION_ID, TASK_ID, POSTER_ID, TASKER_ID,
                500_000L, PaymentMethod.FULL_ESCROW, FIXED_NOW))
                .isInstanceOf(BusinessException.class)
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.BANK_ACCOUNT_NOT_VERIFIED_FOR_BOOKING);
        verify(bookingRepository, never()).saveAndFlush(any());
        verify(paymentFacade, never()).holdInitial(any(), any(), any(), anyLong());
    }

    /**
     * Mo phong RACE THAT (2 request gan nhu dong thoi deu vuot qua kiem tra existsBy... o tang
     * Java) - UNIQUE constraint tang DB (V76) nem DataIntegrityViolationException luc flush,
     * BookingFacadeImpl phai dich sang cung loi nghiep vu voi nhanh kiem tra nhanh o tren.
     */
    @Test
    void should_throwEscrowPaymentInProgress_when_saveAndFlushViolatesUniqueConstraint() {
        when(bookingRepository.existsByTaskIdAndStatus(TASK_ID, BookingStatus.PENDING_ESCROW)).thenReturn(false);
        when(paymentFacade.hasVerifiedBankAccount(TASKER_ID)).thenReturn(true);
        when(bookingRepository.saveAndFlush(any(Booking.class)))
                .thenThrow(new org.springframework.dao.DataIntegrityViolationException("duplicate key"));

        assertThatThrownBy(() -> facade.createFromApplication(APPLICATION_ID, TASK_ID, POSTER_ID, TASKER_ID,
                500_000L, PaymentMethod.FULL_ESCROW, FIXED_NOW))
                .isInstanceOf(BusinessException.class)
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.ESCROW_PAYMENT_IN_PROGRESS);
        verify(paymentFacade, never()).holdInitial(any(), any(), any(), anyLong());
    }

    @Test
    void should_confirmBooking_when_escrowHeldWebhookArrives() {
        Booking booking = Booking.createFromApplication(UUID.randomUUID(), APPLICATION_ID, TASK_ID, POSTER_ID,
                TASKER_ID, 500_000L, PaymentMethod.FULL_ESCROW, new BigDecimal("0.08"), 24L, FIXED_NOW, FIXED_NOW);
        when(bookingRepository.findById(booking.getId())).thenReturn(Optional.of(booking));

        BookingSummary summary = facade.confirmEscrowHeld(booking.getId());

        assertThat(summary.status()).isEqualTo(BookingStatus.CONFIRMED);
    }

    @Test
    void should_cancelBooking_when_escrowFailedEventArrives() {
        Booking booking = Booking.createFromApplication(UUID.randomUUID(), APPLICATION_ID, TASK_ID, POSTER_ID,
                TASKER_ID, 500_000L, PaymentMethod.FULL_ESCROW, new BigDecimal("0.08"), 24L, FIXED_NOW, FIXED_NOW);
        when(bookingRepository.findById(booking.getId())).thenReturn(Optional.of(booking));

        BookingSummary summary = facade.cancelEscrowFailed(booking.getId());

        assertThat(summary.status()).isEqualTo(BookingStatus.CANCELLED);
    }

    @Test
    void should_pickAliveBooking_when_applicationHasCancelledAttemptListedFirst() {
        // Lõi cua phuong an B (quyet dinh nguoi dung 2026-11-14): 1 application co NHIEU dong
        // booking - moi lan Poster chon roi khong chuyen khoan kip de lai 1 dong CANCELLED. Danh
        // sach sap xep createdAt GIAM DAN nen dong dau tien co the la dong da huy; findEffective()
        // phai lay dong CON SONG chu khong phai dong dau danh sach.
        Booking cancelledAttempt = Booking.createFromApplication(UUID.randomUUID(), APPLICATION_ID, TASK_ID, POSTER_ID,
                TASKER_ID, 500_000L, PaymentMethod.FULL_ESCROW, new BigDecimal("0.08"), 24L, FIXED_NOW, FIXED_NOW);
        cancelledAttempt.cancelFromPendingEscrow(FIXED_NOW);
        Booking alive = confirmedBooking();
        when(bookingRepository.findByApplicationIdOrderByCreatedAtDesc(APPLICATION_ID))
                .thenReturn(List.of(cancelledAttempt, alive));

        Optional<BookingSummary> summary = facade.findByApplicationId(APPLICATION_ID);

        assertThat(summary).isPresent();
        assertThat(summary.get().id()).isEqualTo(alive.getId());
        assertThat(summary.get().status()).isEqualTo(BookingStatus.CONFIRMED);
    }

    @Test
    void should_pickMostRecentAttempt_when_allBookingsOfApplicationCancelled() {
        // Khong con dong nao song thi PHAI tra dong gan nhat, KHONG tra rong: FE can thay duoc
        // "lan truoc qua han thanh toan" de giai thich cho Poster, tra rong se lam man hinh quay
        // ve trang thai "chua tung chon ai" - dung loi nguoi dung da bao cao.
        Booking newest = Booking.createFromApplication(UUID.randomUUID(), APPLICATION_ID, TASK_ID, POSTER_ID,
                TASKER_ID, 500_000L, PaymentMethod.FULL_ESCROW, new BigDecimal("0.08"), 24L, FIXED_NOW, FIXED_NOW);
        newest.cancelFromPendingEscrow(FIXED_NOW);
        Booking older = Booking.createFromApplication(UUID.randomUUID(), APPLICATION_ID, TASK_ID, POSTER_ID,
                TASKER_ID, 500_000L, PaymentMethod.FULL_ESCROW, new BigDecimal("0.08"), 24L, FIXED_NOW, FIXED_NOW);
        older.cancelFromPendingEscrow(FIXED_NOW);
        when(bookingRepository.findByApplicationIdOrderByCreatedAtDesc(APPLICATION_ID))
                .thenReturn(List.of(newest, older));

        Optional<BookingSummary> summary = facade.findByApplicationId(APPLICATION_ID);

        assertThat(summary).isPresent();
        assertThat(summary.get().id()).isEqualTo(newest.getId());
    }

    @Test
    void should_returnEmpty_when_applicationHasNoBookingAttemptYet() {
        when(bookingRepository.findByApplicationIdOrderByCreatedAtDesc(APPLICATION_ID)).thenReturn(List.of());

        assertThat(facade.findByApplicationId(APPLICATION_ID)).isEmpty();
    }

    /** Booking moi tao da CONFIRMED (gia lap webhook da xac nhan) - dung lam fixture cho cac test vong doi di chuyen/lam/hoan tat duoi day. */
    private Booking confirmedBooking() {
        Booking booking = Booking.createFromApplication(UUID.randomUUID(), APPLICATION_ID, TASK_ID, POSTER_ID,
                TASKER_ID, 500_000L, PaymentMethod.FULL_ESCROW, new BigDecimal("0.08"), 24L, FIXED_NOW, FIXED_NOW);
        booking.confirmFromPendingEscrow(FIXED_NOW);
        return booking;
    }

    /** Booking da di du 3 buoc di chuyen/lam, dang WORKING - dung lam fixture cho test reportCompleted() tro xuong. */
    private Booking workingBooking() {
        Booking booking = confirmedBooking();
        booking.startMoving(FIXED_NOW);
        booking.markArrived(FIXED_NOW);
        booking.startWorking(FIXED_NOW);
        return booking;
    }

    @Test
    void should_moveToMoving_when_taskerStartsMoving_onConfirmedBooking() {
        Booking booking = confirmedBooking();
        when(bookingRepository.findByApplicationIdOrderByCreatedAtDesc(APPLICATION_ID)).thenReturn(List.of(booking));

        BookingSummary summary = facade.startMoving(APPLICATION_ID, TASKER_ID);

        assertThat(summary.status()).isEqualTo(BookingStatus.MOVING);
        // Poster phai duoc bao qua WebSocket ngay, khong doi tai lai trang - xem Javadoc BookingRealtimePublisher.
        verify(realtimePublisher).publishStatusChange(APPLICATION_ID, BookingStatus.MOVING, FIXED_NOW);
    }

    @Test
    void should_throwForbidden_when_startMoving_calledByWrongTasker() {
        Booking booking = confirmedBooking();
        when(bookingRepository.findByApplicationIdOrderByCreatedAtDesc(APPLICATION_ID)).thenReturn(List.of(booking));

        assertThatThrownBy(() -> facade.startMoving(APPLICATION_ID, UUID.randomUUID()))
                .isInstanceOf(BusinessException.class)
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.FORBIDDEN);
    }

    @Test
    void should_throwInvalidTravelStage_when_startMoving_calledTwice() {
        Booking booking = confirmedBooking();
        booking.startMoving(FIXED_NOW);
        when(bookingRepository.findByApplicationIdOrderByCreatedAtDesc(APPLICATION_ID)).thenReturn(List.of(booking));

        assertThatThrownBy(() -> facade.startMoving(APPLICATION_ID, TASKER_ID))
                .isInstanceOf(BusinessException.class)
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.INVALID_TRAVEL_STAGE);
    }

    @Test
    void should_moveToArrived_when_taskerMarksArrived_onMovingBooking() {
        Booking booking = confirmedBooking();
        booking.startMoving(FIXED_NOW);
        when(bookingRepository.findByApplicationIdOrderByCreatedAtDesc(APPLICATION_ID)).thenReturn(List.of(booking));

        BookingSummary summary = facade.markArrived(APPLICATION_ID, TASKER_ID);

        assertThat(summary.status()).isEqualTo(BookingStatus.ARRIVED);
    }

    @Test
    void should_throwInvalidTravelStage_when_markArrived_calledOnConfirmedBooking() {
        Booking booking = confirmedBooking();
        when(bookingRepository.findByApplicationIdOrderByCreatedAtDesc(APPLICATION_ID)).thenReturn(List.of(booking));

        assertThatThrownBy(() -> facade.markArrived(APPLICATION_ID, TASKER_ID))
                .isInstanceOf(BusinessException.class)
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.INVALID_TRAVEL_STAGE);
    }

    @Test
    void should_moveToWorking_when_taskerStartsWorking_onArrivedBooking() {
        Booking booking = confirmedBooking();
        booking.startMoving(FIXED_NOW);
        booking.markArrived(FIXED_NOW);
        when(bookingRepository.findByApplicationIdOrderByCreatedAtDesc(APPLICATION_ID)).thenReturn(List.of(booking));

        BookingSummary summary = facade.startWorking(APPLICATION_ID, TASKER_ID);

        assertThat(summary.status()).isEqualTo(BookingStatus.WORKING);
    }

    @Test
    void should_saveLocationAndPublish_when_taskerUpdatesLocation() {
        Booking booking = confirmedBooking();
        booking.startMoving(FIXED_NOW);
        when(bookingRepository.findByApplicationIdOrderByCreatedAtDesc(APPLICATION_ID)).thenReturn(List.of(booking));
        BigDecimal lat = new BigDecimal("10.7769000");
        BigDecimal lng = new BigDecimal("106.7009000");

        facade.updateTaskerLocation(APPLICATION_ID, TASKER_ID, lat, lng);

        assertThat(booking.getTaskerLat()).isEqualTo(lat);
        assertThat(booking.getTaskerLng()).isEqualTo(lng);
        verify(realtimePublisher).publishLocation(APPLICATION_ID, lat, lng, FIXED_NOW);
    }

    @Test
    void should_throwForbidden_when_updateTaskerLocation_calledByWrongTasker() {
        Booking booking = confirmedBooking();
        when(bookingRepository.findByApplicationIdOrderByCreatedAtDesc(APPLICATION_ID)).thenReturn(List.of(booking));

        assertThatThrownBy(() -> facade.updateTaskerLocation(APPLICATION_ID, UUID.randomUUID(),
                BigDecimal.ONE, BigDecimal.ONE))
                .isInstanceOf(BusinessException.class)
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.FORBIDDEN);
    }

    @Test
    void should_moveToAwaitingConfirmation_when_taskerReportsCompleted_onWorkingBooking() {
        Booking booking = workingBooking();
        when(bookingRepository.findByApplicationIdOrderByCreatedAtDesc(APPLICATION_ID)).thenReturn(List.of(booking));

        BookingSummary summary = facade.reportCompleted(APPLICATION_ID, TASKER_ID);

        assertThat(summary.status()).isEqualTo(BookingStatus.AWAITING_CONFIRMATION);
    }

    @Test
    void should_throwForbidden_when_reportCompleted_calledByWrongTasker() {
        Booking booking = workingBooking();
        when(bookingRepository.findByApplicationIdOrderByCreatedAtDesc(APPLICATION_ID)).thenReturn(List.of(booking));

        assertThatThrownBy(() -> facade.reportCompleted(APPLICATION_ID, UUID.randomUUID()))
                .isInstanceOf(BusinessException.class)
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.FORBIDDEN);
    }

    @Test
    void should_throwBookingNotConfirmed_when_reportCompleted_calledOnConfirmedBooking() {
        Booking booking = confirmedBooking();
        when(bookingRepository.findByApplicationIdOrderByCreatedAtDesc(APPLICATION_ID)).thenReturn(List.of(booking));

        assertThatThrownBy(() -> facade.reportCompleted(APPLICATION_ID, TASKER_ID))
                .isInstanceOf(BusinessException.class)
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.BOOKING_NOT_CONFIRMED);
    }

    @Test
    void should_throwBookingNotConfirmed_when_reportCompleted_calledTwice() {
        Booking booking = workingBooking();
        booking.reportCompleted(FIXED_NOW);
        when(bookingRepository.findByApplicationIdOrderByCreatedAtDesc(APPLICATION_ID)).thenReturn(List.of(booking));

        assertThatThrownBy(() -> facade.reportCompleted(APPLICATION_ID, TASKER_ID))
                .isInstanceOf(BusinessException.class)
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.BOOKING_NOT_CONFIRMED);
    }

    @Test
    void should_completeBookingAndTask_when_posterConfirmsCompletion_onAwaitingConfirmationBooking() {
        Booking booking = workingBooking();
        booking.reportCompleted(FIXED_NOW);
        when(bookingRepository.findByApplicationIdOrderByCreatedAtDesc(APPLICATION_ID)).thenReturn(List.of(booking));
        when(paymentFacade.findEscrowSummary(booking.getId())).thenReturn(Optional.of(
                new EscrowHoldSummary(UUID.randomUUID(), booking.getId(), 500_000L, EscrowHoldStatus.HELD, FIXED_NOW, null, null)));

        BookingSummary summary = facade.confirmCompletion(APPLICATION_ID, POSTER_ID, 0L);

        assertThat(summary.status()).isEqualTo(BookingStatus.COMPLETED);
        verify(taskFacade).completeTask(TASK_ID);
    }

    @Test
    void should_releaseEscrowWithFeeDeducted_when_posterConfirmsCompletion() {
        Booking booking = workingBooking();
        booking.reportCompleted(FIXED_NOW);
        when(bookingRepository.findByApplicationIdOrderByCreatedAtDesc(APPLICATION_ID)).thenReturn(List.of(booking));
        when(paymentFacade.findEscrowSummary(booking.getId())).thenReturn(Optional.of(
                new EscrowHoldSummary(UUID.randomUUID(), booking.getId(), 500_000L, EscrowHoldStatus.HELD, FIXED_NOW, null, null)));

        BookingSummary summary = facade.confirmCompletion(APPLICATION_ID, POSTER_ID, 0L);

        // 500.000 x 8% = 40.000 phi, 460.000 con lai cho Tasker - lam tron XUONG (khong co phan le o day).
        assertThat(summary.platformFee()).isEqualTo(40_000L);
        assertThat(summary.taskerNetAmount()).isEqualTo(460_000L);
        verify(paymentFacade).release(booking.getId(), 460_000L);
    }

    @Test
    void should_throwForbidden_when_confirmCompletion_calledByWrongPoster() {
        Booking booking = workingBooking();
        booking.reportCompleted(FIXED_NOW);
        when(bookingRepository.findByApplicationIdOrderByCreatedAtDesc(APPLICATION_ID)).thenReturn(List.of(booking));

        assertThatThrownBy(() -> facade.confirmCompletion(APPLICATION_ID, UUID.randomUUID(), 0L))
                .isInstanceOf(BusinessException.class)
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.FORBIDDEN);
        verify(taskFacade, never()).completeTask(any());
    }

    @Test
    void should_throwBookingNotAwaitingConfirmation_when_confirmCompletion_calledBeforeTaskerReports() {
        Booking booking = workingBooking();
        when(bookingRepository.findByApplicationIdOrderByCreatedAtDesc(APPLICATION_ID)).thenReturn(List.of(booking));

        assertThatThrownBy(() -> facade.confirmCompletion(APPLICATION_ID, POSTER_ID, 0L))
                .isInstanceOf(BusinessException.class)
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.BOOKING_NOT_AWAITING_CONFIRMATION);
        verify(taskFacade, never()).completeTask(any());
    }
}
