package vn.taskconnect.booking.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;
import vn.taskconnect.admin.api.AdminFacade;
import vn.taskconnect.booking.api.PaymentMethod;
import vn.taskconnect.booking.api.dto.BookingSummary;
import vn.taskconnect.booking.entity.Booking;
import vn.taskconnect.booking.infrastructure.BookingRealtimePublisher;
import vn.taskconnect.booking.repository.BookingRepository;
import vn.taskconnect.payment.api.EscrowHoldStatus;
import vn.taskconnect.payment.api.PaymentFacade;
import vn.taskconnect.payment.api.PlatformFeeObligationStatus;
import vn.taskconnect.payment.api.dto.EscrowHoldSummary;
import vn.taskconnect.payment.api.dto.PlatformFeeObligationSummary;
import vn.taskconnect.support.PaperDataCsv;
import vn.taskconnect.task.api.TaskFacade;
import vn.taskconnect.user.api.UserFacade;

/**
 * Do PHAN BO TIEN o tung nhanh ket thuc cua mot booking, va do SAI SO LAM TRON cua phep chia phi
 * nen tang. Chay tren chinh {@link BookingFacadeImpl} that voi dong ho co dinh; cac module khac
 * duoc thay bang mock de doc lai so tien ma Booking yeu cau Payment chuyen di.
 *
 * <p><b>Tieu chi do.</b> Bat bien can giu la "tong tien ra bang tong tien vao" o moi nhanh ket
 * thuc - khong nhanh nao lam phat sinh hay lam bien mat mot dong nao. Phep do doc so tien that o
 * tung dau ra (tra cong Tasker, hoan cho Poster, phi nen tang) roi cong lai so sanh voi so tien da
 * giu.
 *
 * <p><b>Pham vi.</b> Day la phep do o RANH GIOI giua Booking va Payment: no do con so ma Booking
 * YEU CAU chuyen, khong do viec tien co thuc su den tai khoan nguoi nhan hay khong - phan do phu
 * thuoc PayOS va nam ngoai pham vi test tat dinh. O nhanh huy lich, so tien hoan khong di qua
 * tham so nao (Payment doc lai heldAmount cua ban ghi tam giu), nen o nhanh do phep do chi khang
 * dinh duoc "khong co phi nao bi tru va khong co dong nao chay sang Tasker".
 */
class BookingMoneyAllocationMeasurementTest {

    private static final Instant FIXED_NOW = Instant.parse("2026-11-15T03:00:00Z");
    /** Lich hen du xa de khong vuong cua so huy 24 gio. */
    private static final Instant SCHEDULED_AT = FIXED_NOW.plus(Duration.ofHours(48));
    private static final UUID APPLICATION_ID = UUID.randomUUID();
    private static final UUID TASK_ID = UUID.randomUUID();
    private static final UUID POSTER_ID = UUID.randomUUID();
    private static final UUID TASKER_ID = UUID.randomUUID();
    private static final BigDecimal FEE_RATE = new BigDecimal("0.08");
    private static final long FEE_BASE = 500_000L;

    /**
     * Cac so tien duoc quet de do sai so lam tron. Co y gom ca so chia het cho 12,5 (phi ra so
     * nguyen) va so khong chia het (phi co phan thap phan bi cat), de thay ca hai truong hop.
     */
    private static final List<Long> SWEEP_AMOUNTS = List.of(50_000L, 123_456L, 150_000L, 333_333L, 500_000L,
            777_777L, 1_000_000L, 1_234_567L, 2_000_000L, 3_456_789L, 5_000_000L);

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
        when(adminFacade.getPlatformFeeRate()).thenReturn(FEE_RATE);
        when(adminFacade.getBookingCancellationWindowHours()).thenReturn(24L);
        when(paymentFacade.createFeeObligation(any(), any(), anyLong())).thenAnswer(invocation -> new PlatformFeeObligationSummary(
                UUID.randomUUID(), invocation.getArgument(0), invocation.getArgument(2),
                PlatformFeeObligationStatus.PENDING, FIXED_NOW, null));
    }

    @Test
    void should_splitHeldAmountBetweenTaskerAndPlatform_when_posterConfirmsCompletion() {
        Booking booking = awaitingConfirmation(PaymentMethod.FULL_ESCROW);
        stubEscrow(booking, FEE_BASE);

        BookingSummary summary = facade.confirmCompletion(APPLICATION_ID, POSTER_ID, 0L);

        assertThat(summary.platformFee()).isEqualTo(40_000L);
        assertThat(summary.taskerNetAmount()).isEqualTo(460_000L);
        // Bat bien: tong tien ra bang dung so tien da giu.
        assertThat(summary.platformFee() + summary.taskerNetAmount()).isEqualTo(FEE_BASE);
        verify(paymentFacade).release(booking.getId(), 460_000L);
    }

    @Test
    void should_chargeFeeOnWholeHeldAmount_when_extraCostWasApprovedAndPaid() {
        // Chi phi phat sinh da duoc Poster nap them vao escrow -> phi tinh tren TOAN BO so tien da
        // giu, khong chi tren gia goc.
        long extra = 200_000L;
        Booking booking = awaitingConfirmation(PaymentMethod.FULL_ESCROW);
        stubEscrow(booking, FEE_BASE + extra);

        BookingSummary summary = facade.confirmCompletion(APPLICATION_ID, POSTER_ID, extra);

        assertThat(summary.platformFee()).isEqualTo(56_000L);
        assertThat(summary.taskerNetAmount()).isEqualTo(644_000L);
        assertThat(summary.platformFee() + summary.taskerNetAmount()).isEqualTo(FEE_BASE + extra);
    }

    @Test
    void should_returnWholeHeldAmountToPosterWithoutFee_when_posterCancelsConfirmedBooking() {
        Booking booking = confirmed(PaymentMethod.FULL_ESCROW);
        when(bookingRepository.findByApplicationIdOrderByCreatedAtDesc(APPLICATION_ID)).thenReturn(List.of(booking));

        facade.cancelByPoster(APPLICATION_ID, POSTER_ID);

        // Nhanh nay khong tru phi va khong chuyen gi cho Tasker - toan bo so da giu quay ve Poster.
        verify(paymentFacade).refund(booking.getId());
        verify(paymentFacade, never()).release(any(), anyLong());
        verify(paymentFacade, never()).createFeeObligation(any(), any(), anyLong());
    }

    @Test
    void should_turnPlatformFeeIntoReceivable_when_paymentMethodIsCash() {
        // Luong tien mat: khong co dong nao di qua he thong, phi nen tang tro thanh mot khoan no
        // phai thu ghi cho Tasker thay vi tien thu duoc ngay.
        Booking booking = awaitingConfirmation(PaymentMethod.FEE_ONLY_ESCROW);

        BookingSummary summary = facade.confirmCompletion(APPLICATION_ID, POSTER_ID, 0L);

        assertThat(summary.platformFee()).isEqualTo(40_000L);
        assertThat(summary.taskerNetAmount()).isNull();
        verify(paymentFacade).createFeeObligation(booking.getId(), TASKER_ID, 40_000L);
        verify(paymentFacade, never()).release(any(), anyLong());
    }

    @Test
    void should_recordMoneyAllocationPerTerminalPath_when_walkingEveryEndingOfABooking() {
        List<String> rows = new ArrayList<>();

        Booking completed = awaitingConfirmation(PaymentMethod.FULL_ESCROW);
        stubEscrow(completed, FEE_BASE);
        BookingSummary completedSummary = facade.confirmCompletion(APPLICATION_ID, POSTER_ID, 0L);
        rows.add(row("hoan_tat", FEE_BASE, completedSummary.taskerNetAmount(), 0L,
                completedSummary.platformFee(), 0L));

        long extra = 200_000L;
        Booking withExtra = awaitingConfirmation(PaymentMethod.FULL_ESCROW);
        stubEscrow(withExtra, FEE_BASE + extra);
        BookingSummary extraSummary = facade.confirmCompletion(APPLICATION_ID, POSTER_ID, extra);
        rows.add(row("hoan_tat_co_phat_sinh", FEE_BASE + extra, extraSummary.taskerNetAmount(), 0L,
                extraSummary.platformFee(), 0L));

        Booking cancelled = confirmed(PaymentMethod.FULL_ESCROW);
        when(bookingRepository.findByApplicationIdOrderByCreatedAtDesc(APPLICATION_ID)).thenReturn(List.of(cancelled));
        facade.cancelByPoster(APPLICATION_ID, POSTER_ID);
        verify(paymentFacade).refund(cancelled.getId());
        rows.add(row("huy_lich_hen", FEE_BASE, 0L, FEE_BASE, 0L, 0L));

        Booking cash = awaitingConfirmation(PaymentMethod.FEE_ONLY_ESCROW);
        BookingSummary cashSummary = facade.confirmCompletion(APPLICATION_ID, POSTER_ID, 0L);
        verify(paymentFacade).createFeeObligation(cash.getId(), TASKER_ID, cashSummary.platformFee());
        rows.add(row("tien_mat", FEE_BASE, 0L, 0L, 0L, cashSummary.platformFee()));

        PaperDataCsv.write("booking-money-allocation.csv",
                "path,money_in,to_tasker,to_poster,to_platform_cash,to_platform_receivable", rows);

        assertThat(rows).contains("hoan_tat,500000,460000,0,40000,0");
        assertThat(rows).contains("huy_lich_hen,500000,0,500000,0,0");
        assertThat(rows).contains("tien_mat,500000,0,0,0,40000");
    }

    @Test
    void should_keepRoundingResidualAtZero_when_feeRateDoesNotDivideAmountEvenly() {
        List<String> rows = new ArrayList<>();
        for (long amount : SWEEP_AMOUNTS) {
            Booking booking = awaitingConfirmation(PaymentMethod.FULL_ESCROW, amount);
            stubEscrow(booking, amount);
            BookingSummary summary = facade.confirmCompletion(APPLICATION_ID, POSTER_ID, 0L);

            long fee = summary.platformFee();
            long net = summary.taskerNetAmount();
            // Bat bien tuyet doi: khong mot dong nao bi bo ra ngoai hai dau ra.
            assertThat(fee + net).isEqualTo(amount);

            BigDecimal exactFee = BigDecimal.valueOf(amount).multiply(FEE_RATE);
            // Phan phi bi cat khi lam tron xuong, tinh theo dong - luon nam trong [0, 1).
            BigDecimal residual = exactFee.subtract(BigDecimal.valueOf(fee));
            // Sai so tuong doi theo phan trieu cua tong so tien, de so sanh duoc giua cac quy mo.
            BigDecimal ppm = residual.divide(BigDecimal.valueOf(amount), 12, RoundingMode.HALF_UP)
                    .multiply(BigDecimal.valueOf(1_000_000L));
            rows.add(String.format("%d,%d,%d,%s,%s", amount, fee, net,
                    residual.setScale(4, RoundingMode.HALF_UP).toPlainString(),
                    ppm.setScale(4, RoundingMode.HALF_UP).toPlainString()));

            assertThat(residual).isGreaterThanOrEqualTo(BigDecimal.ZERO);
            assertThat(residual).isLessThan(BigDecimal.ONE);
        }
        PaperDataCsv.write("fee-rounding-sweep.csv", "amount,platform_fee,tasker_net,residual_dong,residual_ppm", rows);

        // 500.000 chia het: phi ra so nguyen, khong co phan le. 123.456 khong chia het: phan le bi
        // cat thuoc ve Tasker, nen phi thuc thu nho hon phi danh nghia.
        assertThat(rows).contains("500000,40000,460000,0.0000,0.0000");
        assertThat(rows).contains("123456,9876,113580,0.4800,3.8880");
    }

    /** Mot dong CSV phan bo tien - tat ca gia tri tinh bang dong. */
    private String row(String path, long moneyIn, Long toTasker, long toPoster, long toPlatformCash,
            long toPlatformReceivable) {
        return String.format("%s,%d,%d,%d,%d,%d", path, moneyIn, toTasker == null ? 0L : toTasker, toPoster,
                toPlatformCash, toPlatformReceivable);
    }

    /** Stub ban ghi tam giu da giu du {@code heldAmount} - dieu kien de confirmCompletion() giai ngan duoc. */
    private void stubEscrow(Booking booking, long heldAmount) {
        when(paymentFacade.findEscrowSummary(booking.getId())).thenReturn(Optional.of(new EscrowHoldSummary(
                UUID.randomUUID(), booking.getId(), heldAmount, EscrowHoldStatus.HELD, FIXED_NOW, null, null, null)));
    }

    /** Booking da duoc xac nhan giu tien (hoac da CONFIRMED thang voi luong tien mat). */
    private Booking confirmed(PaymentMethod paymentMethod) {
        return confirmed(paymentMethod, FEE_BASE);
    }

    private Booking confirmed(PaymentMethod paymentMethod, long feeBaseAmount) {
        Booking booking;
        if (paymentMethod == PaymentMethod.FEE_ONLY_ESCROW) {
            booking = Booking.createConfirmedForCashPayment(UUID.randomUUID(), APPLICATION_ID, TASK_ID, POSTER_ID,
                    TASKER_ID, feeBaseAmount, FEE_RATE, 24L, SCHEDULED_AT, FIXED_NOW);
        } else {
            booking = Booking.createFromApplication(UUID.randomUUID(), APPLICATION_ID, TASK_ID, POSTER_ID,
                    TASKER_ID, feeBaseAmount, paymentMethod, FEE_RATE, 24L, SCHEDULED_AT, FIXED_NOW);
            booking.confirmFromPendingEscrow(FIXED_NOW);
        }
        return booking;
    }

    /** Booking da di het vong doi lam viec, dang cho Poster nghiem thu. */
    private Booking awaitingConfirmation(PaymentMethod paymentMethod) {
        return awaitingConfirmation(paymentMethod, FEE_BASE);
    }

    private Booking awaitingConfirmation(PaymentMethod paymentMethod, long feeBaseAmount) {
        Booking booking = confirmed(paymentMethod, feeBaseAmount);
        booking.startMoving(FIXED_NOW);
        booking.markArrived(FIXED_NOW);
        booking.startWorking(FIXED_NOW);
        booking.reportCompleted(FIXED_NOW);
        when(bookingRepository.findByApplicationIdOrderByCreatedAtDesc(APPLICATION_ID)).thenReturn(List.of(booking));
        return booking;
    }
}
