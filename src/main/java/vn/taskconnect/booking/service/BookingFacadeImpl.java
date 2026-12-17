package vn.taskconnect.booking.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.taskconnect.admin.api.AdminFacade;
import vn.taskconnect.booking.api.BookingFacade;
import vn.taskconnect.booking.api.BookingStatus;
import vn.taskconnect.booking.api.PaymentMethod;
import vn.taskconnect.booking.api.dto.BookingEscrowSummary;
import vn.taskconnect.booking.api.dto.BookingRevenuePoint;
import vn.taskconnect.booking.api.dto.BookingSummary;
import vn.taskconnect.booking.api.dto.PosterPerformance;
import vn.taskconnect.booking.api.dto.TaskerPerformance;
import vn.taskconnect.booking.api.CancellationReason;
import vn.taskconnect.booking.api.event.BookingCancelledByPosterEvent;
import vn.taskconnect.booking.api.event.BookingCancelledMidJobEvent;
import vn.taskconnect.booking.api.event.BookingCancelledNoShowEvent;
import vn.taskconnect.booking.api.event.BookingCompletedEvent;
import vn.taskconnect.booking.api.event.BookingReportedCompletedEvent;
import vn.taskconnect.booking.api.event.BookingTaskerArrivedEvent;
import vn.taskconnect.booking.api.event.BookingTaskerStartedMovingEvent;
import vn.taskconnect.booking.api.event.TaskClosedEvent;
import vn.taskconnect.booking.entity.Booking;
import vn.taskconnect.booking.infrastructure.BookingRealtimePublisher;
import vn.taskconnect.booking.repository.BookingRepository;
import vn.taskconnect.common.exception.BusinessException;
import vn.taskconnect.common.exception.ErrorCode;
import vn.taskconnect.payment.api.EscrowHoldStatus;
import vn.taskconnect.payment.api.PaymentFacade;
import vn.taskconnect.payment.api.PlatformFeeObligationStatus;
import vn.taskconnect.payment.api.WithdrawRequestStatus;
import vn.taskconnect.payment.api.dto.EscrowHoldSummary;
import vn.taskconnect.payment.api.dto.EscrowTopupSummary;
import vn.taskconnect.payment.api.dto.PlatformFeeObligationSummary;
import vn.taskconnect.task.api.TaskFacade;
import vn.taskconnect.task.api.TaskStatus;
import vn.taskconnect.user.api.UserFacade;
import vn.taskconnect.user.api.dto.ViolationOutcome;

/**
 * Trien khai duy nhat cua BookingFacade - khong module nao khac trong booking duoc implements
 * interface nay. Tu Round B6 phu thuoc them TaskFacade (Booking -> Task, da cho phep san trong
 * 10-module-boundary.md) de kiem tra task.status khi xet de xuat doi lich - AN TOAN ve vong
 * tron bean vi TaskFacadeImpl khong phu thuoc nguoc lai BookingFacade (xem quy tac phat hien o
 * Round B3, docs/PROGRESS-CHAT-MODULE.md). Tu 2026-10-02 phu thuoc them PaymentFacade
 * (Booking -> Payment, dong bo, da cho phep san) de giu tien that luc tao booking, va AdminFacade
 * (doc ty le phi nen tang de tinh holdAmount cho PA FEE_ONLY_ESCROW). Tu 2026-10-07 phu thuoc them
 * BookingRealtimePublisher (ha tang ky thuat trong chinh module nay, khong phai Facade module
 * khac, doi ten tu BookingLocationPublisher khi them publishStatusChange()) de publish vi tri
 * Tasker VA thay doi trang thai qua WebSocket - CO Y khong inject ChatFacade vao class nay (du
 * Booking -> Chat duoc phep trong 10-module-boundary.md) de tranh lap lai circular bean dependency
 * da gap o Round B3: ChatServiceImpl da phu thuoc nguoc lai BookingFacade. Thong bao qua Chat cho
 * cac buoc di chuyen/lam/bao xong nam o TaskApplicationService (noi da san ca bookingFacade va
 * chatFacade), goi lien tiep 2 facade sau khi method o day tra ve, giong dung cach confirm() dang
 * lam cho notifyApplicationConfirmed() - publishStatusChange() o day CHI phuc vu dong bo lai UI
 * (stage/travelStatus) ngay khong can tai lai trang, khong thay the SYSTEM message cua Chat.
 */
@Service
class BookingFacadeImpl implements BookingFacade {

    private final BookingRepository bookingRepository;
    private final TaskFacade taskFacade;
    private final PaymentFacade paymentFacade;
    private final AdminFacade adminFacade;
    private final UserFacade userFacade;
    private final BookingRealtimePublisher realtimePublisher;
    private final ApplicationEventPublisher eventPublisher;
    private final Clock clock;

    BookingFacadeImpl(BookingRepository bookingRepository, TaskFacade taskFacade, PaymentFacade paymentFacade,
            AdminFacade adminFacade, UserFacade userFacade, BookingRealtimePublisher realtimePublisher,
            ApplicationEventPublisher eventPublisher, Clock clock) {
        this.bookingRepository = bookingRepository;
        this.taskFacade = taskFacade;
        this.paymentFacade = paymentFacade;
        this.adminFacade = adminFacade;
        this.userFacade = userFacade;
        this.realtimePublisher = realtimePublisher;
        this.eventPublisher = eventPublisher;
        this.clock = clock;
    }

    /** Doc booking theo applicationId va anh xa sang BookingSummary de tra cho module khac. */
    @Override
    public Optional<BookingSummary> findByApplicationId(UUID applicationId) {
        return findEffectiveByApplicationId(applicationId).map(this::toSummary);
    }

    /** Doc booking theo taskId va anh xa sang BookingSummary - dung de Task tra winningApplicationId cho FE. */
    @Override
    public Optional<BookingSummary> findByTaskId(UUID taskId) {
        return findEffective(bookingRepository.findByTaskIdOrderByCreatedAtDesc(taskId)).map(this::toSummary);
    }

    /** Booking hien hanh cua 1 application - xem Javadoc findEffective(). */
    private Optional<Booking> findEffectiveByApplicationId(UUID applicationId) {
        return findEffective(bookingRepository.findByApplicationIdOrderByCreatedAtDesc(applicationId));
    }

    /**
     * Chon ra DUNG 1 booking "hien hanh" trong danh sach moi lan dat lich (V138 cho phep 1
     * application/1 task co nhieu dong, moi lan Poster chon roi khong tra tien kip de lai 1 dong
     * CANCELLED). Thu tu uu tien:
     *
     * <ol>
     * <li>Dong CON SONG (status != CANCELLED) - toi da 1 dong cho moi application, bao dam o tang
     * DB boi UNIQUE(alive_application_guard) o V138. Day la nguon su that cho moi cau hoi "booking
     * cua don nay dang the nao".</li>
     * <li>Khong con dong nao song thi lay dong GAN NHAT (danh sach da sap xep createdAt giam dan).
     * KHONG tra rong: FE/Poster can thay duoc "lan truoc qua han thanh toan" de hieu tai sao, va
     * ChatService/Review van can doc lai booking cu. Tra rong o day se lam man hinh quay ve trang
     * thai "chua tung chon ai", dung loi bao cao nguoi dung da gap truoc do.</li>
     * </ol>
     *
     * <p>KHONG dung .stream().findFirst() tho tren danh sach: dong moi nhat co the la dong
     * CANCELLED (Poster chon lai Tasker khac tren task nay thi dong moi thuoc application khac,
     * nhung voi findByTaskIdOrderByCreatedAtDesc thi ca 2 cung nam trong 1 danh sach), luc do
     * "moi nhat" khong phai "hien hanh".
     */
    private Optional<Booking> findEffective(List<Booking> attempts) {
        return attempts.stream()
                .filter(booking -> booking.getStatus() != BookingStatus.CANCELLED)
                .findFirst()
                .or(() -> attempts.stream().findFirst());
    }

    /**
     * Trang thai booking dang chiem lich Tasker khi xet trung gio - xem Javadoc BookingFacade.findScheduleConflicts().
     * PENDING_ESCROW tinh tu 2026-11-05 (quyet dinh nguoi dung): giu lich ngay luc Poster bam "Chon nguoi nay",
     * khong doi toi khi thanh toan xong, de 2 Poster khong the cung chon 1 Tasker cho 2 viec trung gio trong
     * luc ca hai dang cho thanh toan.
     */
    private static final List<BookingStatus> SCHEDULE_OCCUPYING_STATUSES = List.of(BookingStatus.PENDING_ESCROW,
            BookingStatus.CONFIRMED, BookingStatus.MOVING, BookingStatus.ARRIVED, BookingStatus.WORKING,
            BookingStatus.AWAITING_CONFIRMATION);

    /** Trang thai con duoc tinh la "chua den gio hen" - xem Javadoc Booking.cancelForNoShow() (V152, 2026-12-17). */
    private static final List<BookingStatus> NO_SHOW_OCCUPYING_STATUSES = List.of(BookingStatus.CONFIRMED,
            BookingStatus.MOVING);

    /**
     * Tinh so viec hoan tat va % dung gio cua Tasker - dinh nghia xem Javadoc TaskerPerformance.
     * completionRatePercent tra ve day CHUA tru khieu nai (gia tri tam = 100 khi completed > 0) -
     * ReputationController ghi de lai gia tri that qua ComplaintFacade.countComplaintsAgainstTasker()
     * (tranh circular bean dependency Booking<->Complaint).
     */
    @Override
    @Transactional(readOnly = true)
    public TaskerPerformance getTaskerPerformance(UUID taskerId) {
        long completed = bookingRepository.countByTaskerIdAndStatus(taskerId, BookingStatus.COMPLETED);
        long arrivals = bookingRepository.countArrivalsWithSchedule(taskerId);
        long onTime = arrivals == 0 ? 0 : bookingRepository.countOnTimeArrivals(taskerId);
        return new TaskerPerformance(completed, percent(completed, completed), percent(onTime, arrivals));
    }

    /**
     * Chi so "UY TIN CHI TRA" cua Poster - dinh nghia xem Javadoc PosterPerformance (2026-11-28).
     * openComplaintsCount luon tra 0 o day - ReputationController tu ghep gia tri that qua
     * ComplaintFacade (tranh circular bean dependency giua Booking va Complaint).
     */
    @Override
    @Transactional(readOnly = true)
    public PosterPerformance getPosterPerformance(UUID posterId) {
        long completed = bookingRepository.countByPosterIdAndStatus(posterId, BookingStatus.COMPLETED);
        long booked = bookingRepository.countByPosterIdAndStatusNot(posterId, BookingStatus.CANCELLED);
        long onTime = bookingRepository.countByPosterIdAndStatusAndAutoConfirmed(posterId, BookingStatus.COMPLETED,
                false);
        return new PosterPerformance(completed, booked, percent(onTime, completed),
                computeAvgPayoutHours(posterId), 0L);
    }

    /** Trung binh so gio tu luc Tasker bao xong den luc COMPLETED cua 1 Poster - xem Javadoc PosterPerformance.avgPayoutHours. */
    private Integer computeAvgPayoutHours(UUID posterId) {
        List<BookingRepository.PayoutDurationRow> rows = bookingRepository.findPayoutDurationRows(posterId);
        if (rows.isEmpty()) {
            return null;
        }
        double avgHours = rows.stream()
                .mapToLong(row -> Duration.between(row.getAwaitingConfirmationAt(), row.getCompletedAt()).toHours())
                .average().orElse(0);
        return (int) Math.round(avgHours);
    }

    /** Phan tram lam tron so nguyen cua part/total; null khi total = 0 (chua co du lieu, UI hien "—" thay vi 0%). */
    private static Integer percent(long part, long total) {
        return total == 0 ? null : (int) Math.round(part * 100.0 / total);
    }

    /** Tim cac booking trung gio cua Tasker trong cua so +-N phut quanh scheduledAt, sap xep theo gio hen tang dan. */
    @Override
    public List<BookingSummary> findScheduleConflicts(UUID taskerId, Instant scheduledAt, UUID excludedTaskId) {
        if (scheduledAt == null) {
            return List.of();
        }
        Duration window = Duration.ofMinutes(adminFacade.getBookingConflictWindowMinutes());
        return bookingRepository
                .findByTaskerIdAndStatusInAndScheduledAtGreaterThanAndScheduledAtLessThanAndTaskIdNot(taskerId,
                        SCHEDULE_OCCUPYING_STATUSES, scheduledAt.minus(window), scheduledAt.plus(window), excludedTaskId)
                .stream()
                .sorted(Comparator.comparing(Booking::getScheduledAt))
                .map(this::toSummary)
                .toList();
    }

    /**
     * Doc booking theo chinh id cua no (Checkpoint 11, quyet dinh nguoi dung cho phep Task ghep
     * ten viec vao so thu nhap Tasker) - dung de Task tu bookingId (suy tu idempotencyKey cua
     * PaymentWithdrawRequest, xem PaymentFacadeImpl.parseBookingId()) tra ra taskId, roi Task tu
     * tra ten viec bang chinh TaskRepository cua no (khong goi nguoc qua Payment - Payment chi
     * tra bookingId tho, khong duoc biet gi ve Task/Booking).
     */
    @Override
    public Optional<BookingSummary> findById(UUID bookingId) {
        return bookingRepository.findById(bookingId).map(this::toSummary);
    }

    /**
     * Tao booking-lite moi - UNIQUE(alive_application_guard) o V138 tu chan tao trung neu bi goi
     * lai nham cho 1 application DANG co booking con song. Khong goi nguoc lai Task/Chat o day
     * (tranh circular bean dependency da gap va sua o Round B3, xem docs/PROGRESS-CHAT-MODULE.md) -
     * moi thong tin can thiet do TaskApplicationService truyen vao san.
     *
     * <p>Addendum (quyet dinh nguoi dung 2026-11-14, phuong an B) - MOI LAN dat lich tao 1 dong
     * booking RIENG, UNIQUE cu tren application_id da duoc thay bang UNIQUE tren cot sinh
     * alive_application_guard (xem V138). Nho vay Poster chon lai DUNG Tasker da de qua han thanh
     * toan lan truoc van tao duoc booking moi (truoc day bi chan vinh vien va bao sai thanh
     * ESCROW_PAYMENT_IN_PROGRESS), dong thoi lich su tung lan tra that bai duoc giu nguyen - moi
     * dong giu payos_order_code rieng nen webhook ve muon luon tra cuu duoc ve dung lan tra cua no.
     *
     * <p>Addendum (quyet dinh nguoi dung 2026-10-15) - FEE_ONLY_ESCROW tach han khoi FULL_ESCROW
     * tu day, khong con "giu truoc 8% qua PayOS" nhu cu: day la luong "tra tien mat" THAT SU,
     * booking tao THANG CONFIRMED (Booking.createConfirmedForCashPayment()), KHONG goi
     * paymentFacade.holdInitial() - NGOAI LE CO CHU DICH cua GUARDRAIL 2 CLAUDE.md, CHI danh cho
     * payment method nay (xem Javadoc Booking.createConfirmedForCashPayment()). Khong can gate
     * hasVerifiedBankAccount o day nua cho nhanh nay - khong co giai ngan/payout tu dong nao xay
     * ra cho booking tien mat (xem confirmCompletion()/payoutReleasedEarnings() ben duoi), tai
     * khoan ngan hang khong lien quan. FULL_ESCROW giu nguyen hanh vi cu: giu truoc toan bo
     * feeBaseAmount qua PayOS, booking bat dau PENDING_ESCROW cho den khi webhook xac nhan
     * (GUARDRAIL 2 thoa man binh thuong).
     *
     * <p>Addendum (quyet dinh nguoi dung 2026-11-13) - platform_fee_rate VA
     * booking_cancellation_window_hours deu duoc doc 1 LAN NGAY LUC TAO va chot (snapshot) vao
     * booking (xem Javadoc Booking.getPlatformFeeRate()/getBookingCancellationWindowHours()),
     * thay vi doc lai tham so song luc giai ngan/huy nhu truoc. Doi tham so sau khi booking da tao
     * se KHONG con anh huong booking nay nua - tranh gay boi roi neu phi hoac cua so huy tang/giam
     * giua luc dat lich va luc hoan tat/huy (xem confirmCompletion()/cancelByPoster() ben duoi).
     */
    @Override
    @Transactional
    public BookingSummary createFromApplication(UUID applicationId, UUID taskId, UUID posterId, UUID taskerId,
            long feeBaseAmount, PaymentMethod paymentMethod, Instant initialScheduledAt) {
        // Kiem tra nhanh o tang Java TRUOC - tra loi nghiep vu dep cho truong hop pho bien (khong
        // phai race that). KHONG du de chan race that su (TOCTOU: 2 transaction gan nhu dong thoi
        // deu co the doc "chua co PENDING_ESCROW nao" truoc khi ben nao commit) - hang chan that
        // su nam o UNIQUE(pending_escrow_guard) tang DB (xem V76), ep bang saveAndFlush() +
        // catch ben duoi.
        if (bookingRepository.existsByTaskIdAndStatus(taskId, BookingStatus.PENDING_ESCROW)) {
            throw new BusinessException(ErrorCode.ESCROW_PAYMENT_IN_PROGRESS);
        }
        // Don nay DA co 1 booking con song (vd Poster bam "Chon nguoi nay" 2 lan cho cung 1 ung
        // vien) - UNIQUE(alive_application_guard) o V138 cung se chan, nhung chan som o day de tra
        // dung thong diep BOOKING_ALREADY_ACTIVE thay vi roi vao catch ben duoi va bao sai thanh
        // "dang cho mot ung vien KHAC thanh toan". Van la TOCTOU nhu guard tren - hang chan that
        // su la UNIQUE o tang DB.
        if (findEffectiveByApplicationId(applicationId)
                .filter(existing -> existing.getStatus() != BookingStatus.CANCELLED).isPresent()) {
            throw new BusinessException(ErrorCode.BOOKING_ALREADY_ACTIVE);
        }
        Instant now = clock.instant();
        UUID bookingId = UUID.randomUUID();
        // Chot (snapshot) 1 LAN NGAY LUC TAO - quyet dinh nguoi dung 2026-11-13, xem Javadoc
        // Booking.getPlatformFeeRate()/getBookingCancellationWindowHours(). Doi tham so sau
        // request nay khong con anh huong booking nay.
        BigDecimal platformFeeRate = adminFacade.getPlatformFeeRate();
        long bookingCancellationWindowHours = adminFacade.getBookingCancellationWindowHours();
        if (paymentMethod == PaymentMethod.FEE_ONLY_ESCROW) {
            Booking cashBooking = Booking.createConfirmedForCashPayment(bookingId, applicationId, taskId, posterId,
                    taskerId, feeBaseAmount, platformFeeRate, bookingCancellationWindowHours, initialScheduledAt, now);
            try {
                bookingRepository.saveAndFlush(cashBooking);
            } catch (DataIntegrityViolationException e) {
                throw new BusinessException(ErrorCode.ESCROW_PAYMENT_IN_PROGRESS);
            }
            return toSummary(cashBooking);
        }
        // Lop chan phong thu thu 2 (Checkpoint 8, quyet dinh nguoi dung) - Task/Matching da chan
        // o ung tuyen/nhan loi moi roi, nhung van kiem tra lai o day truoc khi tao booking that su,
        // phong truong hop logic goi tu noi khac sau nay quen chan. Tasker PHAI co san tai khoan
        // ngan hang VERIFIED tu luc nay, de release() sau co the tu dong chi tra ngay (khong con
        // mo hinh "giu tien cho Tasker tu rut luc nao thich" - tranh bi xem la vi dien tu). CHI
        // ap dung cho FULL_ESCROW - nhanh FEE_ONLY_ESCROW o tren khong bao gio tu dong payout.
        if (!paymentFacade.hasVerifiedBankAccount(taskerId)) {
            throw new BusinessException(ErrorCode.BANK_ACCOUNT_NOT_VERIFIED_FOR_BOOKING);
        }
        Booking booking = Booking.createFromApplication(bookingId, applicationId, taskId, posterId, taskerId,
                feeBaseAmount, paymentMethod, platformFeeRate, bookingCancellationWindowHours, initialScheduledAt,
                now);
        try {
            // saveAndFlush (khong phai save()) - BAT BUOC de INSERT xay ra NGAY, cho UNIQUE
            // constraint tang DB co co hoi nem loi that su trong request nay (khong doi den luc
            // commit/flush tu dong sau do, luc do da tra response "thanh cong" sai cho FE).
            bookingRepository.saveAndFlush(booking);
        } catch (DataIntegrityViolationException e) {
            throw new BusinessException(ErrorCode.ESCROW_PAYMENT_IN_PROGRESS);
        }
        paymentFacade.holdInitial(bookingId, posterId, taskerId, feeBaseAmount);
        return toSummary(booking);
    }

    /**
     * Buoc 2 (moi) cua UC11 - xem Javadoc BookingFacade.requestEscrowCheckoutLink(). BUG DA SUA
     * (Checkpoint 10, phat hien qua test tay PayOS that) - truoc day method nay danh dau
     * {@code @Transactional(readOnly = true)} voi gia dinh SAI la "khong sao vi chinh no khong
     * ghi gi ca". Thuc te: paymentFacade.requestCheckoutLink() goi PayOS thanh cong roi dung
     * TransactionTemplate() rieng de ghi payosOrderCode/checkoutUrl - nhung TransactionTemplate
     * mac dinh PROPAGATION_REQUIRED se THAM GIA transaction readOnly=true dang mo o day thay vi
     * tu mo transaction moi, khien Hibernate bo qua flush (session readOnly khong ghi duoc),
     * ban ghi PENDING vinh vien khong bao gio luu duoc payosOrderCode/checkoutUrl that su (chi
     * dung duoc trong response HTTP 1 lan luc do, FE/Poster thay link that su hoat dong binh
     * thuong nen khong phat hien ra). He qua: webhook PayOS gui ve dung orderCode nhung
     * tra cuu theo payos_order_code trong DB khong khop ban ghi nao (vi la NULL), bi bo qua im
     * lang - escrow khong bao gio chuyen PENDING -> HELD du Poster da thanh toan that. KHONG con
     * @Transactional nua - dung voi moi method khac trong class nay gui PayOS (vd confirmEscrowHeld
     * khong lien quan, nhung requestEscrowCheckoutLink phai giong requestCheckoutLink/
     * requestTopupCheckoutLink ben PaymentFacadeImpl, deu KHONG @Transactional).
     */
    @Override
    public BookingSummary requestEscrowCheckoutLink(UUID applicationId) {
        Booking booking = requireBooking(applicationId);
        EscrowHoldSummary hold = paymentFacade.requestCheckoutLink(booking.getId());
        return toSummary(booking, null, null, hold.checkoutUrl());
    }

    /** Webhook PayOS xac nhan - xem Javadoc BookingFacade.confirmEscrowHeld(). */
    @Override
    @Transactional
    public BookingSummary confirmEscrowHeld(UUID bookingId) {
        Booking booking = bookingRepository.findById(bookingId)
                .orElseThrow(() -> new BusinessException(ErrorCode.BOOKING_NOT_FOUND));
        booking.confirmFromPendingEscrow(clock.instant());
        return toSummary(booking);
    }

    /** Escrow het han - xem Javadoc BookingFacade.cancelEscrowFailed(). */
    @Override
    @Transactional
    public BookingSummary cancelEscrowFailed(UUID bookingId) {
        Booking booking = bookingRepository.findById(bookingId)
                .orElseThrow(() -> new BusinessException(ErrorCode.BOOKING_NOT_FOUND));
        booking.cancelFromPendingEscrow(clock.instant());
        return toSummary(booking);
    }

    /**
     * Ghep feeBaseAmount/paymentMethod cua Booking voi heldAmount/status that cua Payment - rong
     * neu application chua tung co booking. Khong nen xay ra truong hop FULL_ESCROW ma khong co
     * escrow hold (holdInitial() luon goi truoc khi Booking duoc luu, xem createFromApplication)
     * nen escrow hold thieu la loi bat bien he thong (IllegalStateException) CHO RIENG nhanh nay.
     *
     * <p>Addendum (quyet dinh nguoi dung 2026-10-15) - FEE_ONLY_ESCROW (luong "tra tien mat")
     * KHONG BAO GIO co escrow hold (createFromApplication() khong con goi holdInitial() cho
     * payment method nay) - day la binh thuong, KHONG phai loi bat bien, tra heldAmount=0/
     * status=PENDING (dung nghia "chua giu gi ca") thay vi nem IllegalStateException. Goi
     * nay dung cho ca TaskExtraCostService.requireFullEscrow()/buildSummary() - PHAI khong
     * nem loi cho FEE_ONLY_ESCROW de 2 noi do con doc duoc paymentMethod va tu chan tinh nang
     * chi phi phat sinh dung cach, thay vi crash 500 truoc khi kip tu choi.
     */
    @Override
    @Transactional(readOnly = true)
    public Optional<BookingEscrowSummary> getEscrowBreakdown(UUID applicationId) {
        return findEffectiveByApplicationId(applicationId).map(booking -> {
            if (booking.getPaymentMethod() == PaymentMethod.FEE_ONLY_ESCROW) {
                return new BookingEscrowSummary(booking.getId(), booking.getFeeBaseAmount(),
                        booking.getPaymentMethod(), 0L, EscrowHoldStatus.PENDING, null, false, null);
            }
            EscrowHoldSummary hold = paymentFacade.findEscrowSummary(booking.getId())
                    .orElseThrow(() -> new IllegalStateException(
                            "Booking " + booking.getId() + " chưa từng được giữ tiền."));
            String pendingTopupCheckoutUrl = paymentFacade.findPendingTopupCheckoutUrl(booking.getId()).orElse(null);
            boolean latestTopupExpired = paymentFacade.latestTopupExpired(booking.getId());
            Instant pendingTopupExpiresAt = paymentFacade.findPendingTopupExpiresAt(booking.getId()).orElse(null);
            return new BookingEscrowSummary(booking.getId(), booking.getFeeBaseAmount(), booking.getPaymentMethod(),
                    hold.heldAmount(), hold.status(), pendingTopupCheckoutUrl, latestTopupExpired,
                    pendingTopupExpiresAt);
        });
    }

    /** Buoc 1 cua "Nap" chi phi phat sinh - xem Javadoc BookingFacade.topUpEscrow(), uy quyen cho PaymentFacade. */
    @Override
    @Transactional
    public BookingEscrowSummary topUpEscrow(UUID applicationId, long targetHeldAmount) {
        Booking booking = requireBooking(applicationId);
        Optional<EscrowTopupSummary> topup = paymentFacade.topUpToTarget(booking.getId(), targetHeldAmount);
        EscrowHoldSummary hold = paymentFacade.findEscrowSummary(booking.getId())
                .orElseThrow(() -> new IllegalStateException(
                        "Booking " + booking.getId() + " chưa từng được giữ tiền."));
        Instant pendingTopupExpiresAt = paymentFacade.findPendingTopupExpiresAt(booking.getId()).orElse(null);
        return new BookingEscrowSummary(booking.getId(), booking.getFeeBaseAmount(), booking.getPaymentMethod(),
                hold.heldAmount(), hold.status(), topup.map(EscrowTopupSummary::checkoutUrl).orElse(null), false,
                pendingTopupExpiresAt);
    }

    /** Buoc 2 cua "Nap" chi phi phat sinh - xem Javadoc BookingFacade.requestTopupCheckoutLink(), uy quyen cho PaymentFacade. KHONG @Transactional - goi PayOS. */
    @Override
    public void requestTopupCheckoutLink(UUID applicationId) {
        Booking booking = requireBooking(applicationId);
        paymentFacade.requestTopupCheckoutLink(booking.getId());
    }

    /**
     * Gate doc thuan tuy cho UC16 muc 9 (doi lich) - booking phai ton tai cho application nay
     * va task cua no phai dang ASSIGNED (chua COMPLETED). Khong ghi gi vao DB - xem Javadoc
     * BookingFacade.proposeReschedule().
     */
    @Override
    @Transactional(readOnly = true)
    public void proposeReschedule(UUID applicationId, Instant proposedTime) {
        Booking booking = requireBooking(applicationId);
        TaskStatus taskStatus = taskFacade.findTask(booking.getTaskId())
                .orElseThrow(() -> new BusinessException(ErrorCode.RESCHEDULE_NOT_ALLOWED))
                .status();
        if (taskStatus != TaskStatus.ASSIGNED) {
            throw new BusinessException(ErrorCode.RESCHEDULE_NOT_ALLOWED);
        }
        requireRescheduleWindowOpen(booking);
        requireNoTaskerScheduleConflict(booking, proposedTime);
    }

    /**
     * Doi lich chi co nghia khi Tasker chua xuat phat (booking con CONFIRMED). Tu luc MOVING tro di
     * gio hen da thanh su that dang dien ra - de xuat/dong y doi gio luc nay chi gay lech (phat hien
     * 2026-11-16: de xuat con treo trong khi viec da Dang thuc hien va da bao xong).
     */
    private void requireRescheduleWindowOpen(Booking booking) {
        if (booking.getStatus() != BookingStatus.CONFIRMED) {
            throw new BusinessException(ErrorCode.RESCHEDULE_NOT_ALLOWED);
        }
        // Gan sat gio hen (qua moc gio hen tru reschedule_proposal_expiry_lead_minutes) thi het han doi lich - cung moc voi
        // ChatService.sweepExpiredRescheduleProposals(), tranh de xuat vua tao da bi dong ngay o lan quet ke tiep.
        Duration lead = Duration.ofMinutes(adminFacade.getRescheduleProposalExpiryLeadMinutes());
        if (booking.getScheduledAt() != null && clock.instant().isAfter(booking.getScheduledAt().minus(lead))) {
            throw new BusinessException(ErrorCode.RESCHEDULE_NOT_ALLOWED,
                    "Đã quá sát giờ hẹn nên không thể đổi lịch nữa.");
        }
    }

    /**
     * Chan cung neu gio moi trung voi 1 viec KHAC cua Tasker cua booking nay (cung cua so voi
     * findScheduleConflicts(); chinh viec dang doi lich duoc loai tru). Dung chung cho luc de xuat va
     * luc Dong y doi lich.
     */
    private void requireNoTaskerScheduleConflict(Booking booking, Instant newTime) {
        if (!findScheduleConflicts(booking.getTaskerId(), newTime, booking.getTaskId()).isEmpty()) {
            throw new BusinessException(ErrorCode.RESCHEDULE_TASKER_SCHEDULE_CONFLICT);
        }
    }

    /**
     * Cap nhat scheduled_at cua booking sau khi 1 RESCHEDULE_PROPOSAL duoc Dong y - khong dung
     * den escrow/phi. Dong bo luon sang Task.scheduledAt qua TaskFacade (bao cao nguoi dung
     * 2026-09-30: FE moi cho hien "gio dang hen" deu doc tu Task, khong biet gi ve Booking - thieu
     * buoc nay se lam moi noi hien thi ngoai chinh RESCHEDULE_PROPOSAL bi ket qua gio CU sau khi
     * da Dong y doi lich).
     */
    @Override
    @Transactional
    public BookingSummary acceptReschedule(UUID applicationId, Instant proposedTime) {
        Booking booking = requireBooking(applicationId);
        requireRescheduleWindowOpen(booking);
        requireNoTaskerScheduleConflict(booking, proposedTime);
        booking.updateScheduledAt(proposedTime, clock.instant());
        taskFacade.syncScheduledAt(booking.getTaskId(), proposedTime);
        return toSummary(booking);
    }

    /**
     * Tasker bam "Bat dau di chuyen" (2026-10-07) - xem Javadoc BookingFacade.startMoving().
     * Kiem tra quyen TRUOC khi kiem tra trang thai, cung thu tu voi reportCompleted()/
     * confirmCompletion().
     */
    @Override
    @Transactional
    public BookingSummary startMoving(UUID applicationId, UUID actingTaskerId) {
        Booking booking = requireBooking(applicationId);
        if (!booking.getTaskerId().equals(actingTaskerId)) {
            throw new BusinessException(ErrorCode.FORBIDDEN);
        }
        if (booking.getStatus() != BookingStatus.CONFIRMED) {
            throw new BusinessException(ErrorCode.INVALID_TRAVEL_STAGE);
        }
        Instant now = clock.instant();
        // Chi chan SOM (2026-11-16): con nhieu hon booking_start_moving_lead_minutes toi gio hen thi chua cho xuat phat; qua gio hen van bam duoc.
        Duration startLead = Duration.ofMinutes(adminFacade.getBookingStartMovingLeadMinutes());
        if (booking.getScheduledAt() != null && now.isBefore(booking.getScheduledAt().minus(startLead))) {
            throw new BusinessException(ErrorCode.TOO_EARLY_TO_START);
        }
        booking.startMoving(now);
        realtimePublisher.publishStatusChange(applicationId, booking.getStatus(), now);
        // Bao Poster biet qua chuong thong bao (2026-10-28) - tin SYSTEM trong chat khong con tinh chua doc.
        eventPublisher.publishEvent(
                new BookingTaskerStartedMovingEvent(applicationId, booking.getTaskId(), booking.getPosterId()));
        return toSummary(booking);
    }

    /** Tasker bam "Toi da den noi" (2026-10-07) - xem Javadoc BookingFacade.markArrived(). */
    @Override
    @Transactional
    public BookingSummary markArrived(UUID applicationId, UUID actingTaskerId) {
        Booking booking = requireBooking(applicationId);
        if (!booking.getTaskerId().equals(actingTaskerId)) {
            throw new BusinessException(ErrorCode.FORBIDDEN);
        }
        if (booking.getStatus() != BookingStatus.MOVING) {
            throw new BusinessException(ErrorCode.INVALID_TRAVEL_STAGE);
        }
        Instant now = clock.instant();
        booking.markArrived(now);
        realtimePublisher.publishStatusChange(applicationId, booking.getStatus(), now);
        // Bao Poster biet qua chuong thong bao (2026-10-28) - tin SYSTEM trong chat khong con tinh chua doc.
        eventPublisher.publishEvent(
                new BookingTaskerArrivedEvent(applicationId, booking.getTaskId(), booking.getPosterId()));
        return toSummary(booking);
    }

    /** Tasker bam "Bat dau lam" (2026-10-07) - xem Javadoc BookingFacade.startWorking(). */
    @Override
    @Transactional
    public BookingSummary startWorking(UUID applicationId, UUID actingTaskerId) {
        Booking booking = requireBooking(applicationId);
        if (!booking.getTaskerId().equals(actingTaskerId)) {
            throw new BusinessException(ErrorCode.FORBIDDEN);
        }
        if (booking.getStatus() != BookingStatus.ARRIVED) {
            throw new BusinessException(ErrorCode.INVALID_TRAVEL_STAGE);
        }
        Instant now = clock.instant();
        booking.startWorking(now);
        realtimePublisher.publishStatusChange(applicationId, booking.getStatus(), now);
        return toSummary(booking);
    }

    /**
     * Tasker gui vi tri hien tai (2026-10-07) - xem Javadoc BookingFacade.updateTaskerLocation().
     * Sau khi luu thanh cong, publish len WebSocket de Poster thay marker di chuyen live (xem
     * BookingRealtimePublisher) - publish NGOAI transaction nay (afterCommit, cung nguyen tac voi
     * ChatService.publish()) de khong gui WS truoc khi du lieu da commit.
     */
    @Override
    @Transactional
    public BookingSummary updateTaskerLocation(UUID applicationId, UUID actingTaskerId, BigDecimal lat,
            BigDecimal lng) {
        Booking booking = requireBooking(applicationId);
        if (!booking.getTaskerId().equals(actingTaskerId)) {
            throw new BusinessException(ErrorCode.FORBIDDEN);
        }
        Instant now = clock.instant();
        booking.updateLocation(lat, lng, now);
        realtimePublisher.publishLocation(applicationId, lat, lng, now);
        return toSummary(booking);
    }

    /**
     * Tasker bao da xong - xem Javadoc BookingFacade.reportCompleted(). Kiem tra quyen (dung
     * tasker cua booking) TRUOC khi kiem tra trang thai, cung thu tu voi cac gate khac trong
     * class nay (TASK_ALREADY_ASSIGNED kieu truoc, quyen sau trong TaskApplicationService.confirm()).
     */
    @Override
    @Transactional
    public BookingSummary reportCompleted(UUID applicationId, UUID actingTaskerId) {
        Booking booking = requireBooking(applicationId);
        if (!booking.getTaskerId().equals(actingTaskerId)) {
            throw new BusinessException(ErrorCode.FORBIDDEN);
        }
        if (booking.getStatus() != BookingStatus.WORKING) {
            throw new BusinessException(ErrorCode.BOOKING_NOT_CONFIRMED);
        }
        Instant now = clock.instant();
        booking.reportCompleted(now);
        realtimePublisher.publishStatusChange(applicationId, booking.getStatus(), now);
        // Bao Poster biet Tasker vua bao da xong, dang cho nghiem thu (UC17, xem ADR-005).
        eventPublisher.publishEvent(
                new BookingReportedCompletedEvent(applicationId, booking.getTaskId(), booking.getPosterId()));
        return toSummary(booking);
    }

    /**
     * Poster xac nhan hoan tat - xem Javadoc BookingFacade.confirmCompletion(). Goi
     * taskFacade.completeTask() NGAY SAU khi booking chuyen COMPLETED, trong cung transaction -
     * khong duoc de Booking COMPLETED ma Task con ASSIGNED (GUARDRAIL 2 CLAUDE.md). Tu
     * 2026-10-07 (quyet dinh nguoi dung) giai ngan THAT ngay trong cung transaction cho FULL_ESCROW:
     * tinh phi nen tang tren SO TIEN DANG GIU THAT (paymentFacade.findEscrowSummary().heldAmount(),
     * KHONG phai feeBaseAmount - 2 so nay khac nhau neu co chi phi phat sinh da duyet), lam tron
     * XUONG ve dong nguyen, phan con lai cong het vao vi Tasker qua paymentFacade.release().
     *
     * <p>Addendum (quyet dinh nguoi dung 2026-10-15) - FEE_ONLY_ESCROW (luong "tra tien mat") RE
     * NHANH HOAN TOAN KHAC o day: khong co escrow hold nao de doc/giai ngan (booking tao thang
     * CONFIRMED, khong qua holdInitial() - xem createFromApplication()), nen KHONG goi
     * paymentFacade.findEscrowSummary()/release() - thay vao do tao 1 nghia vu nop phi nen tang
     * (paymentFacade.createFeeObligation()) = (feeBaseAmount + approvedExtraTotal) x ty le phi,
     * lam tron XUONG, Tasker tu thanh toan khoan nay SAU, ngoai pham vi method nay (xem
     * TaskApplicationService, endpoint rieng cho Tasker xin checkoutUrl). taskerNetAmount tra ve
     * null - khong co gi duoc giai ngan ngay luc nay. approvedExtraTotal (tham so moi, xem Javadoc
     * BookingFacade.confirmCompletion()) chi dung o nhanh nay - FULL_ESCROW bo qua, da co
     * heldAmount THAT gom san phan phat sinh.
     *
     * <p>Addendum (bao cao nguoi dung - "tien 20.000 bien mat") - truoc day FULL_ESCROW khong he
     * doi chieu heldAmount THAT voi requiredTotal (feeBaseAmount + approvedExtraTotal) truoc khi
     * cho nghiem thu: Poster duyet 1 khoan phat sinh nhung KHONG bao gio bam "Nap" (topup van
     * PENDING/FAILED, khong doi het han PaymentEscrowTopupExpiryJob) van xac nhan hoan tat binh
     * thuong duoc, giai ngan tren heldAmount CU (chua gom phan phat sinh) - Tasker mat trang phan
     * chua nap, khong con cach nao doi lai vi booking da COMPLETED. Them gate MOI: tu choi
     * EXTRA_COST_NOT_FULLY_PAID neu heldAmount < requiredTotal, THUC HIEN TRUOC khi doi trang thai
     * (booking.confirmCompletion()/taskFacade.completeTask()) de khong hoan tat nua voi mot booking
     * con no tien.
     *
     * <p>Addendum (quyet dinh nguoi dung 2026-11-13) - KHONG con doc AdminFacade.getPlatformFeeRate()
     * song o day nua, dung booking.getPlatformFeeRate() (chot san luc tao, xem createFromApplication()
     * o tren) de tinh obligationAmount/platformFee - dam bao 1 booking da dat luc phi X% thi van
     * tra dung X% du luc nay tham so da doi sang Y%.
     */
    @Override
    @Transactional
    public BookingSummary confirmCompletion(UUID applicationId, UUID actingPosterId, long approvedExtraTotal) {
        Booking booking = requireBooking(applicationId);
        if (!booking.getPosterId().equals(actingPosterId)) {
            throw new BusinessException(ErrorCode.FORBIDDEN);
        }
        return doConfirmCompletion(booking, approvedExtraTotal, false);
    }

    /**
     * He thong tu dong xac nhan thay Poster - xem Javadoc BookingFacade.autoConfirmCompletion().
     * KHONG kiem tra actingPosterId (khong co nguoi dang nhap, goi tu BookingAutoConfirmJob).
     */
    @Override
    @Transactional
    public BookingSummary autoConfirmCompletion(UUID applicationId, long approvedExtraTotal) {
        Booking booking = requireBooking(applicationId);
        return doConfirmCompletion(booking, approvedExtraTotal, true);
    }

    /**
     * Logic chung cho Poster tu bam "Xac nhan hoan tat" va he thong tu dong xac nhan thay (V150) -
     * tach ra tu confirmCompletion() khi them autoConfirmCompletion() (quyet dinh nguoi dung
     * 2026-11-28) de khong lap lai doi chieu EXTRA_COST_NOT_FULLY_PAID/giai ngan. applicationId lay
     * tu chinh booking (khong truyen rieng) vi 2 nhanh goi vao day deu da co booking trong tay.
     */
    private BookingSummary doConfirmCompletion(Booking booking, long approvedExtraTotal, boolean autoConfirmed) {
        if (booking.getStatus() != BookingStatus.AWAITING_CONFIRMATION) {
            throw new BusinessException(ErrorCode.BOOKING_NOT_AWAITING_CONFIRMATION);
        }
        UUID applicationId = booking.getApplicationId();

        Long heldAmount = null;
        if (booking.getPaymentMethod() != PaymentMethod.FEE_ONLY_ESCROW) {
            heldAmount = paymentFacade.findEscrowSummary(booking.getId())
                    .orElseThrow(() -> new IllegalStateException("Booking " + booking.getId() + " chưa từng được giữ tiền."))
                    .heldAmount();
            long requiredTotal = booking.getFeeBaseAmount() + approvedExtraTotal;
            if (heldAmount < requiredTotal) {
                throw new BusinessException(ErrorCode.EXTRA_COST_NOT_FULLY_PAID);
            }
        }

        Instant now = clock.instant();
        Instant complaintDeadlineAt = now.plus(java.time.Duration.ofHours(adminFacade.getComplaintWindowHours()));
        booking.confirmCompletion(now, complaintDeadlineAt, autoConfirmed);
        taskFacade.completeTask(booking.getTaskId());

        if (booking.getPaymentMethod() == PaymentMethod.FEE_ONLY_ESCROW) {
            long cashTotal = booking.getFeeBaseAmount() + approvedExtraTotal;
            long obligationAmount = BigDecimal.valueOf(cashTotal)
                    .multiply(booking.getPlatformFeeRate()).setScale(0, RoundingMode.DOWN).longValueExact();
            PlatformFeeObligationSummary obligation = paymentFacade.createFeeObligation(booking.getId(),
                    booking.getTaskerId(), obligationAmount);
            realtimePublisher.publishStatusChange(applicationId, booking.getStatus(), now);
            // 2026-11-08: don tien mat cung phat su kien (truoc day return som nen Tasker/Poster khong nhan thong bao nao).
            eventPublisher.publishEvent(new BookingCompletedEvent(applicationId, booking.getTaskId(),
                    booking.getPosterId(), booking.getTaskerId(), 0L, true, obligationAmount, obligation.dueAt()));
            return toSummary(booking, obligationAmount, null);
        }

        long platformFee = BigDecimal.valueOf(heldAmount).multiply(booking.getPlatformFeeRate())
                .setScale(0, RoundingMode.DOWN).longValueExact();
        long taskerNetAmount = heldAmount - platformFee;
        paymentFacade.release(booking.getId(), taskerNetAmount);
        realtimePublisher.publishStatusChange(applicationId, booking.getStatus(), now);
        // Bao Tasker "da nghiem thu" + "nhan tien", va ca hai ben "duoc moi danh gia" (UC17, xem
        // ADR-005) - 1 su kien, Notification tu quat ra nhieu thong bao (xem BookingCompletedListener).
        eventPublisher.publishEvent(new BookingCompletedEvent(applicationId, booking.getTaskId(),
                booking.getPosterId(), booking.getTaskerId(), taskerNetAmount, false, null, null));

        return toSummary(booking, platformFee, taskerNetAmount);
    }

    /**
     * Cac booking dang AWAITING_CONFIRMATION qua han tu dong xac nhan - xem Javadoc
     * BookingFacade.findAwaitingConfirmationDue().
     */
    @Override
    @Transactional(readOnly = true)
    public List<BookingSummary> findAwaitingConfirmationDue(int limit) {
        Instant cutoff = clock.instant().minus(Duration.ofHours(adminFacade.getBookingAutoConfirmWindowHours()));
        return bookingRepository
                .findByStatusAndAwaitingConfirmationAtIsNotNullAndAwaitingConfirmationAtLessThanOrderByAwaitingConfirmationAtAsc(
                        BookingStatus.AWAITING_CONFIRMATION, cutoff, PageRequest.of(0, limit))
                .stream().map(this::toSummary).toList();
    }

    /**
     * Buoc 2 cua "Xac nhan hoan tat" (Checkpoint 8) - xem Javadoc BookingFacade.payoutReleasedEarnings().
     * KHONG @Transactional - goi PayOS. Addendum (2026-10-15) - KHONG lam gi (return som) neu
     * booking la FEE_ONLY_ESCROW (luong tien mat): confirmCompletion() o tren khong bao gio goi
     * paymentFacade.release() cho payment method nay, nen goi payoutReleasedEarnings() se nem
     * IllegalStateException ("release() chua tung duoc goi") - loi ky thuat, KHONG phai
     * BusinessException, se KHONG bi bat boi try/catch o TaskApplicationController, lam hong
     * response "da xac nhan hoan tat" von da thanh cong that su.
     */
    @Override
    public void payoutReleasedEarnings(UUID applicationId) {
        Booking booking = requireBooking(applicationId);
        if (booking.getPaymentMethod() == PaymentMethod.FEE_ONLY_ESCROW) {
            return;
        }
        paymentFacade.payoutReleasedEarnings(booking.getId());
    }

    /** Thanh toan THAT da hoan tat chua - xem Javadoc BookingFacade.isSettlementComplete(). */
    @Override
    @Transactional(readOnly = true)
    public boolean isSettlementComplete(UUID applicationId) {
        Booking booking = requireBooking(applicationId);
        if (booking.getPaymentMethod() == PaymentMethod.FEE_ONLY_ESCROW) {
            return paymentFacade.findFeeObligation(booking.getId())
                    .map(obligation -> obligation.status() == PlatformFeeObligationStatus.PAID)
                    .orElse(false);
        }
        return paymentFacade.findPayoutStatus(booking.getId())
                .map(withdraw -> withdraw.status() == WithdrawRequestStatus.COMPLETED)
                .orElse(false);
    }

    /**
     * Cac booking da het cua so danh gia nhung chua chot - xem Javadoc BookingFacade.findReviewWindowExpired().
     * Moc het han = bay gio tru review_window_days, khop voi reviewWindowEndsAt cua toSummary().
     */
    @Override
    @Transactional(readOnly = true)
    public List<BookingSummary> findReviewWindowExpired(int limit) {
        Instant cutoff = clock.instant().minus(Duration.ofDays(adminFacade.getReviewWindowDays()));
        return bookingRepository
                .findByStatusAndReviewWindowClosedAtIsNullAndCompletedAtLessThanOrderByCompletedAtAsc(
                        BookingStatus.COMPLETED, cutoff, PageRequest.of(0, limit))
                .stream().map(this::toSummary).toList();
    }

    /**
     * Dong Task gan voi application nay - xem Javadoc BookingFacade.closeTaskAfterReviews(). Idempotent: booking da
     * chot cua so danh gia (reviewWindowClosedAt khac null) thi bo qua, KHONG dong Task / gui TaskClosedEvent lan hai
     * (nhanh "ca hai da danh gia" va nhanh het han cua ReviewWindowExpiryJob cung dan toi day).
     */
    @Override
    @Transactional
    public void closeTaskAfterReviews(UUID applicationId) {
        Booking booking = requireBooking(applicationId);
        if (booking.getReviewWindowClosedAt() != null) {
            return;
        }
        booking.closeReviewWindow(clock.instant());
        taskFacade.closeTask(booking.getTaskId());
        // Bao CA HAI ben cong viec vua dong (UC17, xem ADR-005).
        eventPublisher.publishEvent(new TaskClosedEvent(applicationId, booking.getTaskId(), booking.getPosterId(),
                booking.getTaskerId()));
    }

    /**
     * COMPLETED -> IN_REWORK (them 2026-11-09) - goi tu ComplaintFacadeImpl, chi biet bookingId
     * (khong phai applicationId) nen tra cuu truc tiep qua bookingRepository.findById(). KHONG
     * goi nguoc lai ComplaintFacade o day (xem Javadoc BookingFacade.startRework()).
     */
    @Override
    @Transactional
    public BookingSummary startRework(UUID bookingId, int reworkDeadlineDays) {
        Booking booking = bookingRepository.findById(bookingId)
                .orElseThrow(() -> new BusinessException(ErrorCode.BOOKING_NOT_FOUND));
        if (booking.getStatus() != BookingStatus.COMPLETED || booking.getReworkCount() != 0) {
            throw new BusinessException(ErrorCode.BOOKING_NOT_IN_REWORK);
        }
        Instant now = clock.instant();
        booking.startRework(now.plus(java.time.Duration.ofDays(reworkDeadlineDays)), now);
        realtimePublisher.publishStatusChange(booking.getApplicationId(), booking.getStatus(), now);
        return toSummary(booking);
    }

    /** Tasker nop ket qua lam lai (2026-11-09) - xem Javadoc BookingFacade.submitRework(). */
    @Override
    @Transactional
    public BookingSummary submitRework(UUID applicationId, UUID actingTaskerId) {
        Booking booking = requireBooking(applicationId);
        if (!booking.getTaskerId().equals(actingTaskerId)) {
            throw new BusinessException(ErrorCode.FORBIDDEN);
        }
        if (booking.getStatus() != BookingStatus.IN_REWORK || booking.getReworkSubmittedAt() != null) {
            throw new BusinessException(ErrorCode.BOOKING_NOT_IN_REWORK);
        }
        Instant now = clock.instant();
        booking.submitRework(now.plus(java.time.Duration.ofHours(48)), now);
        realtimePublisher.publishStatusChange(applicationId, booking.getStatus(), now);
        return toSummary(booking);
    }

    /** Poster xac nhan lam lai dat yeu cau (2026-11-09) - xem Javadoc BookingFacade.confirmRework(). */
    @Override
    @Transactional
    public BookingSummary confirmRework(UUID applicationId, UUID actingPosterId) {
        Booking booking = requireBooking(applicationId);
        if (!booking.getPosterId().equals(actingPosterId)) {
            throw new BusinessException(ErrorCode.FORBIDDEN);
        }
        if (booking.getStatus() != BookingStatus.IN_REWORK || booking.getReworkSubmittedAt() == null) {
            throw new BusinessException(ErrorCode.BOOKING_NOT_IN_REWORK);
        }
        Instant now = clock.instant();
        booking.confirmRework(now);
        realtimePublisher.publishStatusChange(applicationId, booking.getStatus(), now);
        return toSummary(booking);
    }

    /** Dong booking sau vong phan xu thu 2 (2026-11-09) - xem Javadoc BookingFacade.closeReworkAfterArbitration(). */
    @Override
    @Transactional
    public void closeReworkAfterArbitration(UUID bookingId) {
        Booking booking = bookingRepository.findById(bookingId)
                .orElseThrow(() -> new BusinessException(ErrorCode.BOOKING_NOT_FOUND));
        Instant now = clock.instant();
        booking.closeReworkAfterArbitration(now);
        realtimePublisher.publishStatusChange(booking.getApplicationId(), booking.getStatus(), now);
    }

    /** Tasker bo lo han lam lai, co hoan tien tu dong (2026-11-09) - xem Javadoc BookingFacade.failRework(). */
    @Override
    @Transactional
    public void failRework(UUID bookingId) {
        Booking booking = bookingRepository.findById(bookingId)
                .orElseThrow(() -> new BusinessException(ErrorCode.BOOKING_NOT_FOUND));
        Instant now = clock.instant();
        booking.failRework(now);
        realtimePublisher.publishStatusChange(booking.getApplicationId(), booking.getStatus(), now);
    }

    /**
     * Poster huy lich hen - xem Javadoc BookingFacade.cancelByPoster(). Kiem tra quyen TRUOC,
     * roi trang thai, roi cua so gio - cung thu tu voi startMoving()/reportCompleted(). Goi
     * taskFacade.cancelAfterBookingCancelled() CUNG transaction (khong de Booking CANCELLED ma
     * Task con ASSIGNED - cung tinh than GUARDRAIL 2 CLAUDE.md voi confirmCompletion()) - Task
     * huy han thang (ASSIGNED -> CANCELLED), KHONG quay lai OPEN tim Tasker khac (SUA LAI
     * 2026-11-11, yeu cau nguoi dung). Luong co giu escrow thuc (khac FEE_ONLY_ESCROW) goi
     * paymentFacade.refund() CUNG transaction - method do chi doi trang thai escrow, KHONG goi
     * PayOS (xem Javadoc PaymentFacadeImpl.refund()).
     *
     * <p>Addendum (quyet dinh nguoi dung 2026-11-13) - cua so gio toi thieu so sanh voi
     * booking.getBookingCancellationWindowHours() (chot san luc tao, xem createFromApplication())
     * thay vi doc AdminFacade.getBookingCancellationWindowHours() song - doi tham so sau khi
     * booking da tao khong con anh huong booking nay nua, cung ly do voi platform_fee_rate.
     */
    @Override
    @Transactional
    public BookingSummary cancelByPoster(UUID applicationId, UUID actingPosterId) {
        Booking booking = requireBooking(applicationId);
        if (!booking.getPosterId().equals(actingPosterId)) {
            throw new BusinessException(ErrorCode.FORBIDDEN);
        }
        if (booking.getStatus() != BookingStatus.CONFIRMED) {
            throw new BusinessException(ErrorCode.BOOKING_NOT_CONFIRMED);
        }
        Instant now = clock.instant();
        long remainingHours = java.time.Duration.between(now, booking.getScheduledAt()).toHours();
        if (remainingHours < booking.getBookingCancellationWindowHours()) {
            throw new BusinessException(ErrorCode.BOOKING_CANCELLATION_WINDOW_EXPIRED);
        }
        booking.cancelByPoster(now);
        if (booking.getPaymentMethod() != PaymentMethod.FEE_ONLY_ESCROW) {
            paymentFacade.refund(booking.getId());
        }
        taskFacade.cancelAfterBookingCancelled(booking.getTaskId());
        realtimePublisher.publishStatusChange(applicationId, booking.getStatus(), now);
        // Bao Tasker biet Poster vua huy lich hen (UC17, xem ADR-005).
        eventPublisher.publishEvent(
                new BookingCancelledByPosterEvent(applicationId, booking.getTaskId(), booking.getTaskerId()));
        return toSummary(booking);
    }

    /**
     * Buoc 2 cua huy lich hen - xem Javadoc BookingFacade.payoutCancellationRefund(). KHONG
     * @Transactional - goi PayOS. Khong lam gi (return som) neu booking la FEE_ONLY_ESCROW, cung
     * convention voi payoutReleasedEarnings() (luong tien mat chua tung giu tien thuc).
     */
    @Override
    public void payoutCancellationRefund(UUID applicationId) {
        Booking booking = requireBooking(applicationId);
        if (booking.getPaymentMethod() == PaymentMethod.FEE_ONLY_ESCROW) {
            return;
        }
        paymentFacade.payoutEscrowRefund(booking.getId());
    }

    /**
     * Ung vien tu dong huy "khong den gio hen" - xem Javadoc BookingFacade.findNoShowCancelDue().
     */
    @Override
    @Transactional(readOnly = true)
    public List<BookingSummary> findNoShowCancelDue(int limit) {
        Instant cutoff = clock.instant().minus(Duration.ofHours(adminFacade.getBookingNoShowCancelHours()));
        return bookingRepository
                .findByStatusInAndScheduledAtLessThanOrderByScheduledAtAsc(NO_SHOW_OCCUPYING_STATUSES, cutoff,
                        PageRequest.of(0, limit))
                .stream().map(this::toSummary).toList();
    }

    /** He thong tu dong huy vi khong den gio hen - xem Javadoc BookingFacade.cancelNoShowAutomatically(). */
    @Override
    @Transactional
    public BookingSummary cancelNoShowAutomatically(UUID bookingId) {
        Booking booking = bookingRepository.findById(bookingId)
                .orElseThrow(() -> new BusinessException(ErrorCode.BOOKING_NOT_FOUND));
        doCancelForNoShow(booking);
        return toSummary(booking);
    }

    /** Poster chu dong bam huy vi khong den gio hen - xem Javadoc BookingFacade.cancelForNoShowByPoster(). */
    @Override
    @Transactional
    public BookingSummary cancelForNoShowByPoster(UUID applicationId, UUID actingPosterId) {
        Booking booking = requireBooking(applicationId);
        if (!booking.getPosterId().equals(actingPosterId)) {
            throw new BusinessException(ErrorCode.FORBIDDEN);
        }
        // Quyet dinh nguoi dung (2026-12-17): cho bam NGAY sau khi qua scheduledAt, KHONG cho den
        // het booking_no_show_cancel_hours - cua so do chi danh cho tu dong huy cua he thong.
        if (!clock.instant().isAfter(booking.getScheduledAt())) {
            throw new BusinessException(ErrorCode.BOOKING_NOT_YET_DUE_FOR_NO_SHOW);
        }
        doCancelForNoShow(booking);
        return toSummary(booking);
    }

    /**
     * Logic chung cho tu dong huy va Poster tu bam huy vi khong den gio hen (V152, 2026-12-17) -
     * doi trang thai, hoan tien (khong phai FEE_ONLY_ESCROW), huy han Task, ghi nhan vi pham cho
     * Tasker (Booking -> User, dong bo) va bao CA HAI ben (1 su kien, Notification tu quat ra 2
     * thong bao - xem BookingCancelledNoShowListener). Nem BOOKING_NOT_IN_NO_SHOW_STAGE neu booking
     * khong con dang CONFIRMED/MOVING (race giua job va Poster tu bam, hoac Poster bam 2 lan).
     */
    private void doCancelForNoShow(Booking booking) {
        if (!NO_SHOW_OCCUPYING_STATUSES.contains(booking.getStatus())) {
            throw new BusinessException(ErrorCode.BOOKING_NOT_IN_NO_SHOW_STAGE);
        }
        Instant now = clock.instant();
        booking.cancelForNoShow(now);
        if (booking.getPaymentMethod() != PaymentMethod.FEE_ONLY_ESCROW) {
            paymentFacade.refund(booking.getId());
        }
        taskFacade.cancelAfterBookingCancelled(booking.getTaskId());
        ViolationOutcome violation = userFacade.recordViolation(booking.getTaskerId(), now);
        realtimePublisher.publishStatusChange(booking.getApplicationId(), booking.getStatus(), now);
        eventPublisher.publishEvent(new BookingCancelledNoShowEvent(booking.getApplicationId(), booking.getTaskId(),
                booking.getPosterId(), booking.getTaskerId(), violation.sanctioned(), violation.sanctionedUntil()));
    }

    /** Tasker tu huy giua chung - xem Javadoc BookingFacade.cancelMidJobByTasker(). */
    @Override
    @Transactional
    public BookingSummary cancelMidJobByTasker(UUID applicationId, UUID actingTaskerId) {
        Booking booking = requireBooking(applicationId);
        if (!booking.getTaskerId().equals(actingTaskerId)) {
            throw new BusinessException(ErrorCode.FORBIDDEN);
        }
        if (booking.getStatus() != BookingStatus.MOVING && booking.getStatus() != BookingStatus.ARRIVED
                && booking.getStatus() != BookingStatus.WORKING) {
            throw new BusinessException(ErrorCode.BOOKING_NOT_IN_MID_JOB_STAGE);
        }
        Instant now = clock.instant();
        booking.cancelMidJobByTasker(now);
        if (booking.getPaymentMethod() != PaymentMethod.FEE_ONLY_ESCROW) {
            paymentFacade.refund(booking.getId());
        }
        taskFacade.cancelAfterBookingCancelled(booking.getTaskId());
        ViolationOutcome violation = userFacade.recordViolation(booking.getTaskerId(), now);
        realtimePublisher.publishStatusChange(applicationId, booking.getStatus(), now);
        // Bao CA HAI ben (1 su kien, Notification tu quat ra 2 thong bao - xem BookingCancelledMidJobListener).
        eventPublisher.publishEvent(new BookingCancelledMidJobEvent(applicationId, booking.getTaskId(),
                booking.getPosterId(), booking.getTaskerId(), violation.sanctioned(), violation.sanctionedUntil()));
        return toSummary(booking);
    }

    /** Dem so booking theo tung trang thai, tra du moi gia tri enum ke ca 0 - xem Javadoc BookingFacade.countBookingsByStatus(). */
    @Override
    public Map<BookingStatus, Long> countBookingsByStatus() {
        Map<BookingStatus, Long> result = new EnumMap<>(BookingStatus.class);
        for (BookingStatus status : BookingStatus.values()) {
            result.put(status, 0L);
        }
        for (BookingRepository.BookingStatusCount row : bookingRepository.countByStatusGrouped()) {
            result.put(row.getStatus(), row.getCnt());
        }
        return result;
    }

    /** Thoi diem tao cua moi booking trong [from, to) - xem Javadoc BookingFacade.listBookingCreatedTimestamps(). */
    @Override
    public List<Instant> listBookingCreatedTimestamps(Instant from, Instant to) {
        return bookingRepository.findCreatedAtByCreatedAtBetween(from, to);
    }

    /** Booking COMPLETED trong [from, to) - xem Javadoc BookingFacade.listCompletedBookingRevenuePoints(). */
    @Override
    public List<BookingRevenuePoint> listCompletedBookingRevenuePoints(Instant from, Instant to) {
        return bookingRepository.findCompletedRevenueRows(from, to).stream()
                .map(row -> new BookingRevenuePoint(row.getCompletedAt(), row.getFeeBaseAmount(),
                        row.getPlatformFeeRate()))
                .toList();
    }

    /**
     * Booking phai ton tai cho application nay - BOOKING_NOT_FOUND neu UC11 chua tung chon ung
     * vien nay. Tra ve booking HIEN HANH (xem findEffective()), nen khi lan dat lich truoc da
     * CANCELLED vi het han thanh toan thi tra chinh dong CANCELLED do - cac method goi tiep theo
     * tu chan bang state machine cua Booking (vd cancelByPoster() tren 1 booking CANCELLED nem loi
     * dung nghia), KHONG duoc tu loc ra o day roi bao "khong tim thay".
     */
    private Booking requireBooking(UUID applicationId) {
        return findEffectiveByApplicationId(applicationId)
                .orElseThrow(() -> new BusinessException(ErrorCode.BOOKING_NOT_FOUND));
    }

    /** Anh xa entity Booking sang DTO cong khai BookingSummary - platformFee/taskerNetAmount/checkoutUrl null (khong co gi de tra). */
    private BookingSummary toSummary(Booking booking) {
        return toSummary(booking, null, null, null);
    }

    /** Nhu toSummary(Booking) nhung kem ket qua giai ngan THAT - CHI confirmCompletion() dung ban nay. */
    private BookingSummary toSummary(Booking booking, Long platformFee, Long taskerNetAmount) {
        return toSummary(booking, platformFee, taskerNetAmount, null);
    }

    /**
     * Day du nhat - CHI requestEscrowCheckoutLink() dung checkoutUrl khac null. escrowExpiresAt
     * (bao cao nguoi dung - dem nguoc FE khong hien) va escrowStatus (bao cao nguoi dung
     * 2026-11-14 - FE phai phan biet CANCELLED do het han voi CANCELLED do Poster huy lich hen,
     * xem Javadoc BookingSummary.escrowStatus) tra cuu CHUNG 1 LAN, chi khi booking dang
     * PENDING_ESCROW hoac CANCELLED - 2 trang thai duy nhat FE can 2 truong nay. escrowExpiresAt
     * van chi co nghia khi con PENDING_ESCROW (han chot da qua thi khong con gi de dem), de null
     * cho CANCELLED nhu cu.
     */
    private BookingSummary toSummary(Booking booking, Long platformFee, Long taskerNetAmount, String checkoutUrl) {
        boolean needsEscrowLookup = booking.getStatus() == BookingStatus.PENDING_ESCROW
                || booking.getStatus() == BookingStatus.CANCELLED;
        Optional<EscrowHoldSummary> hold = needsEscrowLookup
                ? paymentFacade.findEscrowSummary(booking.getId())
                : Optional.empty();
        Instant escrowExpiresAt = booking.getStatus() == BookingStatus.PENDING_ESCROW
                ? hold.map(EscrowHoldSummary::expiresAt).orElse(null)
                : null;
        EscrowHoldStatus escrowStatus = hold.map(EscrowHoldSummary::status).orElse(null);
        Instant refundCompletedAt = hold.map(EscrowHoldSummary::refundCompletedAt).orElse(null);
        // Han chot danh gia chi co nghia khi booking da COMPLETED (completedAt khac null) - doc tham so moi lan, re.
        Instant reviewWindowEndsAt = booking.getCompletedAt() != null
                ? booking.getCompletedAt().plus(Duration.ofDays(adminFacade.getReviewWindowDays()))
                : null;
        return new BookingSummary(booking.getId(), booking.getApplicationId(), booking.getTaskId(),
                booking.getPosterId(), booking.getTaskerId(), booking.getFeeBaseAmount(),
                booking.getPaymentMethod(), booking.getStatus(), booking.getScheduledAt(), platformFee,
                taskerNetAmount, booking.getCreatedAt(), booking.getCompletedAt(), checkoutUrl, escrowExpiresAt,
                escrowStatus, booking.getCompletedAt(), booking.getComplaintDeadlineAt(), booking.getReworkDueAt(),
                booking.getReworkSubmittedAt(), booking.getReworkReviewDueAt(), booking.getReworkCount(),
                reviewWindowEndsAt, refundCompletedAt, booking.getCancellationReason());
    }
}
