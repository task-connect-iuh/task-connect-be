package vn.taskconnect.booking.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.PageRequest;
import vn.taskconnect.admin.api.AdminFacade;
import vn.taskconnect.booking.api.BookingStatus;
import vn.taskconnect.booking.api.PaymentMethod;
import vn.taskconnect.booking.api.dto.BookingSummary;
import vn.taskconnect.booking.api.event.TaskClosedEvent;
import vn.taskconnect.booking.entity.Booking;
import vn.taskconnect.booking.repository.BookingRepository;
import vn.taskconnect.common.exception.BusinessException;
import vn.taskconnect.common.exception.ErrorCode;
import vn.taskconnect.payment.api.EscrowHoldStatus;
import vn.taskconnect.payment.api.PaymentFacade;
import vn.taskconnect.booking.infrastructure.BookingRealtimePublisher;
import vn.taskconnect.payment.api.dto.EscrowHoldSummary;
import vn.taskconnect.task.api.TaskFacade;
import vn.taskconnect.task.api.TaskStatus;
import vn.taskconnect.task.api.dto.TaskSummary;
import vn.taskconnect.user.api.UserFacade;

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
    private final UserFacade userFacade = mock(UserFacade.class);
    private final BookingRealtimePublisher realtimePublisher = mock(BookingRealtimePublisher.class);
    private final ApplicationEventPublisher eventPublisher = mock(ApplicationEventPublisher.class);
    private final Clock clock = Clock.fixed(FIXED_NOW, ZoneOffset.UTC);
    private final BookingFacadeImpl facade = new BookingFacadeImpl(
            bookingRepository, taskFacade, paymentFacade, adminFacade, userFacade, realtimePublisher, eventPublisher, clock);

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
                        invocation.getArgument(3), EscrowHoldStatus.PENDING, FIXED_NOW, null, null, null));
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

    /** Booking CONFIRMED co gio hen sau FIXED_NOW them `hoursAhead` gio - dung cho test moc mo khoa "Bat dau di chuyen". */
    private Booking confirmedBookingScheduledAhead(long hoursAhead) {
        Booking booking = Booking.createFromApplication(UUID.randomUUID(), APPLICATION_ID, TASK_ID, POSTER_ID,
                TASKER_ID, 500_000L, PaymentMethod.FULL_ESCROW, new BigDecimal("0.08"), 24L,
                FIXED_NOW.plusSeconds(hoursAhead * 3600), FIXED_NOW);
        booking.confirmFromPendingEscrow(FIXED_NOW);
        return booking;
    }

    /** Con 24 gio toi gio hen (> 180 phut) thi chua cho bat dau di chuyen, trang thai booking khong doi. */
    @Test
    void should_throwTooEarlyToStart_when_startMoving_beforeStartWindow() {
        Booking booking = confirmedBookingScheduledAhead(24);
        when(bookingRepository.findByApplicationIdOrderByCreatedAtDesc(APPLICATION_ID)).thenReturn(List.of(booking));
        when(adminFacade.getBookingStartMovingLeadMinutes()).thenReturn(180L);

        assertThatThrownBy(() -> facade.startMoving(APPLICATION_ID, TASKER_ID))
                .isInstanceOf(BusinessException.class)
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.TOO_EARLY_TO_START);
        assertThat(booking.getStatus()).isEqualTo(BookingStatus.CONFIRMED);
    }

    /** Con 2 gio toi gio hen (< 180 phut) thi da mo khoa. */
    @Test
    void should_moveToMoving_when_startMoving_insideStartWindow() {
        Booking booking = confirmedBookingScheduledAhead(2);
        when(bookingRepository.findByApplicationIdOrderByCreatedAtDesc(APPLICATION_ID)).thenReturn(List.of(booking));
        when(adminFacade.getBookingStartMovingLeadMinutes()).thenReturn(180L);

        assertThat(facade.startMoving(APPLICATION_ID, TASKER_ID).status()).isEqualTo(BookingStatus.MOVING);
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
                new EscrowHoldSummary(UUID.randomUUID(), booking.getId(), 500_000L, EscrowHoldStatus.HELD, FIXED_NOW, null, null, null)));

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
                new EscrowHoldSummary(UUID.randomUUID(), booking.getId(), 500_000L, EscrowHoldStatus.HELD, FIXED_NOW, null, null, null)));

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

    /** Gio hen rong thi khong co gi de so lich - tra rong va khong cham DB (viec chua co gio hen). */
    @Test
    void should_returnEmptyWithoutQuerying_when_findScheduleConflicts_scheduledAtIsNull() {
        assertThat(facade.findScheduleConflicts(TASKER_ID, null, TASK_ID)).isEmpty();
        verify(bookingRepository, never()).findByTaskerIdAndStatusInAndScheduledAtGreaterThanAndScheduledAtLessThanAndTaskIdNot(
                any(), any(), any(), any(), any());
    }

    /**
     * Cua so doc tu tham so (180 phut o day) va ap DOI XUNG quanh gio hen; moi trang thai chua xong chiem
     * lich, KE CA PENDING_ESCROW (giu lich luc Poster chon) - COMPLETED/CANCELLED KHONG nam trong danh sach.
     */
    @Test
    @SuppressWarnings("unchecked")
    void should_queryWindowSymmetricallyAndOnlyUnfinishedStatuses_when_findScheduleConflicts() {
        when(adminFacade.getBookingConflictWindowMinutes()).thenReturn(180L);
        when(bookingRepository.findByTaskerIdAndStatusInAndScheduledAtGreaterThanAndScheduledAtLessThanAndTaskIdNot(
                any(), any(), any(), any(), any())).thenReturn(List.of());
        Instant scheduledAt = Instant.parse("2026-11-06T03:00:00Z");

        List<BookingSummary> result = facade.findScheduleConflicts(TASKER_ID, scheduledAt, TASK_ID);

        assertThat(result).isEmpty();
        ArgumentCaptor<Collection<BookingStatus>> statuses = ArgumentCaptor.forClass(Collection.class);
        verify(bookingRepository).findByTaskerIdAndStatusInAndScheduledAtGreaterThanAndScheduledAtLessThanAndTaskIdNot(
                eq(TASKER_ID), statuses.capture(), eq(Instant.parse("2026-11-06T00:00:00Z")),
                eq(Instant.parse("2026-11-06T06:00:00Z")), eq(TASK_ID));
        assertThat(statuses.getValue()).containsExactlyInAnyOrder(BookingStatus.PENDING_ESCROW,
                BookingStatus.CONFIRMED, BookingStatus.MOVING, BookingStatus.ARRIVED, BookingStatus.WORKING,
                BookingStatus.AWAITING_CONFIRMATION);
    }

    /** Gia lap task dang ASSIGNED (dieu kien de duoc doi lich) va 1 booking cua Tasker o gio khac dang chiem lich quanh newTime. */
    private void stubAssignedTaskWithOtherJobNear(Instant newTime, boolean hasConflict) {
        when(taskFacade.findTask(TASK_ID)).thenReturn(Optional.of(new TaskSummary(TASK_ID, POSTER_ID, UUID.randomUUID(),
                TaskStatus.ASSIGNED, "Sua dien", "mo ta", "dia chi", null, null, null, FIXED_NOW)));
        when(adminFacade.getBookingConflictWindowMinutes()).thenReturn(180L);
        List<Booking> others = hasConflict ? List.of(confirmedBooking()) : List.of();
        when(bookingRepository.findByTaskerIdAndStatusInAndScheduledAtGreaterThanAndScheduledAtLessThanAndTaskIdNot(
                eq(TASKER_ID), any(), eq(newTime.minusSeconds(180 * 60)), eq(newTime.plusSeconds(180 * 60)), eq(TASK_ID)))
                .thenReturn(others);
    }

    /** De xuat doi lich sang gio trung viec khac cua Tasker bi chan ngay luc tao de xuat. */
    @Test
    void should_throwRescheduleConflict_when_proposeReschedule_newTimeOverlapsOtherJob() {
        Instant newTime = Instant.parse("2026-11-06T03:00:00Z");
        when(bookingRepository.findByApplicationIdOrderByCreatedAtDesc(APPLICATION_ID)).thenReturn(List.of(confirmedBooking()));
        stubAssignedTaskWithOtherJobNear(newTime, true);

        assertThatThrownBy(() -> facade.proposeReschedule(APPLICATION_ID, newTime))
                .isInstanceOf(BusinessException.class)
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.RESCHEDULE_TASKER_SCHEDULE_CONFLICT);
    }

    /** Con it hon reschedule_proposal_expiry_lead_minutes toi gio hen thi khong tao duoc de xuat doi lich moi. */
    @Test
    void should_throwRescheduleNotAllowed_when_proposeReschedule_tooCloseToCurrentSchedule() {
        Booking booking = confirmedBooking();
        when(bookingRepository.findByApplicationIdOrderByCreatedAtDesc(APPLICATION_ID)).thenReturn(List.of(booking));
        stubAssignedTaskWithOtherJobNear(Instant.parse("2026-11-06T03:00:00Z"), false);
        // FIXED_NOW la gio hen va cung la "bay gio": lead 60 phut thi bay gio da nam sau moc (gio hen - 60 phut).
        when(adminFacade.getRescheduleProposalExpiryLeadMinutes()).thenReturn(60L);

        assertThatThrownBy(() -> facade.proposeReschedule(APPLICATION_ID, Instant.parse("2026-11-06T03:00:00Z")))
                .isInstanceOf(BusinessException.class)
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.RESCHEDULE_NOT_ALLOWED);
    }

    /** Tasker da xuat phat (MOVING) thi khong con de xuat doi lich duoc. */
    @Test
    void should_throwRescheduleNotAllowed_when_proposeReschedule_bookingAlreadyMoving() {
        Booking booking = confirmedBooking();
        booking.startMoving(FIXED_NOW);
        when(bookingRepository.findByApplicationIdOrderByCreatedAtDesc(APPLICATION_ID)).thenReturn(List.of(booking));
        stubAssignedTaskWithOtherJobNear(Instant.parse("2026-11-06T03:00:00Z"), false);

        assertThatThrownBy(() -> facade.proposeReschedule(APPLICATION_ID, Instant.parse("2026-11-06T03:00:00Z")))
                .isInstanceOf(BusinessException.class)
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.RESCHEDULE_NOT_ALLOWED);
    }

    /** De xuat cu con treo luc viec da WORKING thi Dong y cung bi chan, gio hen khong bi doi giua chung. */
    @Test
    void should_throwRescheduleNotAllowedAndKeepSchedule_when_acceptReschedule_bookingAlreadyWorking() {
        Booking booking = workingBooking();
        when(bookingRepository.findByApplicationIdOrderByCreatedAtDesc(APPLICATION_ID)).thenReturn(List.of(booking));

        assertThatThrownBy(() -> facade.acceptReschedule(APPLICATION_ID, Instant.parse("2026-11-06T03:00:00Z")))
                .isInstanceOf(BusinessException.class)
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.RESCHEDULE_NOT_ALLOWED);
        assertThat(booking.getScheduledAt()).isEqualTo(FIXED_NOW);
        verify(taskFacade, never()).syncScheduledAt(any(), any());
    }

    /** Dong y doi lich bi chan cung va KHONG ghi gi: gio hen cua booking giu nguyen, khong dong bo sang Task. */
    @Test
    void should_throwRescheduleConflictAndKeepSchedule_when_acceptReschedule_newTimeOverlapsOtherJob() {
        Instant newTime = Instant.parse("2026-11-06T03:00:00Z");
        Booking booking = confirmedBooking();
        when(bookingRepository.findByApplicationIdOrderByCreatedAtDesc(APPLICATION_ID)).thenReturn(List.of(booking));
        stubAssignedTaskWithOtherJobNear(newTime, true);

        assertThatThrownBy(() -> facade.acceptReschedule(APPLICATION_ID, newTime))
                .isInstanceOf(BusinessException.class)
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.RESCHEDULE_TASKER_SCHEDULE_CONFLICT);
        assertThat(booking.getScheduledAt()).isEqualTo(FIXED_NOW);
        verify(taskFacade, never()).syncScheduledAt(any(), any());
    }

    /** Khong co viec trung thi doi lich thanh cong: booking va Task cung nhan gio moi. */
    @Test
    void should_updateScheduleAndSyncTask_when_acceptReschedule_noConflict() {
        Instant newTime = Instant.parse("2026-11-06T03:00:00Z");
        Booking booking = confirmedBooking();
        when(bookingRepository.findByApplicationIdOrderByCreatedAtDesc(APPLICATION_ID)).thenReturn(List.of(booking));
        stubAssignedTaskWithOtherJobNear(newTime, false);

        BookingSummary summary = facade.acceptReschedule(APPLICATION_ID, newTime);

        assertThat(summary.scheduledAt()).isEqualTo(newTime);
        verify(taskFacade).syncScheduledAt(TASK_ID, newTime);
    }

    /** Booking da COMPLETED (completedAt = FIXED_NOW) - fixture cho cac test cua so danh gia. */
    private Booking completedBooking() {
        Booking booking = workingBooking();
        booking.reportCompleted(FIXED_NOW);
        booking.confirmCompletion(FIXED_NOW, FIXED_NOW.plusSeconds(72L * 3600), false);
        return booking;
    }

    /** Han chot danh gia = completedAt + review_window_days (14 ngay o day), Review doc truc tiep tu BookingSummary. */
    @Test
    void should_returnReviewWindowEndsAt_when_bookingCompleted() {
        when(adminFacade.getReviewWindowDays()).thenReturn(14L);
        when(bookingRepository.findByApplicationIdOrderByCreatedAtDesc(APPLICATION_ID)).thenReturn(List.of(completedBooking()));

        BookingSummary summary = facade.findByApplicationId(APPLICATION_ID).orElseThrow();

        assertThat(summary.reviewWindowEndsAt()).isEqualTo(FIXED_NOW.plusSeconds(14L * 24 * 3600));
    }

    /** Booking chua COMPLETED chua co han chot danh gia. */
    @Test
    void should_returnNullReviewWindowEndsAt_when_bookingNotCompleted() {
        when(bookingRepository.findByApplicationIdOrderByCreatedAtDesc(APPLICATION_ID)).thenReturn(List.of(workingBooking()));

        assertThat(facade.findByApplicationId(APPLICATION_ID).orElseThrow().reviewWindowEndsAt()).isNull();
    }

    /** Lan goi dau chot cua so danh gia + dong Task + gui TaskClosedEvent; lan goi lai la no-op (khong dong/thong bao 2 lan). */
    @Test
    void should_closeTaskOnlyOnce_when_closeTaskAfterReviews_calledTwice() {
        Booking booking = completedBooking();
        when(bookingRepository.findByApplicationIdOrderByCreatedAtDesc(APPLICATION_ID)).thenReturn(List.of(booking));

        facade.closeTaskAfterReviews(APPLICATION_ID);
        facade.closeTaskAfterReviews(APPLICATION_ID);

        assertThat(booking.getReviewWindowClosedAt()).isEqualTo(FIXED_NOW);
        verify(taskFacade, times(1)).closeTask(TASK_ID);
        verify(eventPublisher, times(1)).publishEvent(any(TaskClosedEvent.class));
    }

    /** "Toi da den noi" phai ghi lai thoi diem den (V111) de tinh % dung gio. */
    @Test
    void should_recordArrivedAt_when_taskerMarksArrived() {
        Booking booking = confirmedBooking();
        booking.startMoving(FIXED_NOW);
        when(bookingRepository.findByApplicationIdOrderByCreatedAtDesc(APPLICATION_ID)).thenReturn(List.of(booking));

        facade.markArrived(APPLICATION_ID, TASKER_ID);

        assertThat(booking.getArrivedAt()).isEqualTo(FIXED_NOW);
    }

    /** % hoan tat chi tinh viec da xong (viec dang lam do khong vao mau so) = 100%; 3 lan den dung gio tren 4 lan co ghi nhan = 75%. */
    @Test
    void should_computeRoundedPercentages_when_getTaskerPerformance() {
        when(bookingRepository.countByTaskerIdAndStatus(TASKER_ID, BookingStatus.COMPLETED)).thenReturn(8L);
        when(bookingRepository.countArrivalsWithSchedule(TASKER_ID)).thenReturn(4L);
        when(bookingRepository.countOnTimeArrivals(TASKER_ID)).thenReturn(3L);

        var performance = facade.getTaskerPerformance(TASKER_ID);

        assertThat(performance.completedCount()).isEqualTo(8L);
        assertThat(performance.completionRatePercent()).isEqualTo(100);
        assertThat(performance.onTimeRatePercent()).isEqualTo(75);
    }

    /** Chua co viec den han / chua co du lieu gio den: hai phan tram la null (UI hien "—"), khong phai 0%. */
    @Test
    void should_returnNullPercentages_when_taskerHasNoData() {
        var performance = facade.getTaskerPerformance(TASKER_ID);

        assertThat(performance.completedCount()).isZero();
        assertThat(performance.completionRatePercent()).isNull();
        assertThat(performance.onTimeRatePercent()).isNull();
        verify(bookingRepository, never()).countOnTimeArrivals(any());
    }

    /** So viec hoan tat khi lam Poster = so booking COMPLETED cua Poster do. */
    @Test
    void should_countCompletedBookings_when_getPosterPerformance() {
        when(bookingRepository.countByPosterIdAndStatus(POSTER_ID, BookingStatus.COMPLETED)).thenReturn(7L);

        assertThat(facade.getPosterPerformance(POSTER_ID).completedCount()).isEqualTo(7L);
    }

    /** Moc het han = bay gio tru 14 ngay, chi tim booking COMPLETED chua chot, toi da limit dong. */
    @Test
    void should_queryCutoffNowMinusWindow_when_findReviewWindowExpired() {
        when(adminFacade.getReviewWindowDays()).thenReturn(14L);
        Booking expired = completedBooking();
        when(bookingRepository.findByStatusAndReviewWindowClosedAtIsNullAndCompletedAtLessThanOrderByCompletedAtAsc(
                BookingStatus.COMPLETED, FIXED_NOW.minusSeconds(14L * 24 * 3600), PageRequest.of(0, 50)))
                .thenReturn(List.of(expired));

        List<BookingSummary> result = facade.findReviewWindowExpired(50);

        assertThat(result).hasSize(1);
        assertThat(result.get(0).applicationId()).isEqualTo(APPLICATION_ID);
    }
}
