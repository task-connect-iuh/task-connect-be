package vn.taskconnect.booking.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;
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
import vn.taskconnect.booking.api.dto.BookingSummary;
import vn.taskconnect.booking.api.dto.PosterPerformance;
import vn.taskconnect.booking.api.dto.TaskerPerformance;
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
import vn.taskconnect.payment.api.dto.EscrowHoldSummary;
import vn.taskconnect.payment.api.dto.EscrowTopupSummary;
import vn.taskconnect.payment.api.dto.PlatformFeeObligationSummary;
import vn.taskconnect.task.api.TaskFacade;
import vn.taskconnect.task.api.TaskStatus;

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
    private final BookingRealtimePublisher realtimePublisher;
    private final ApplicationEventPublisher eventPublisher;
    private final Clock clock;

    BookingFacadeImpl(BookingRepository bookingRepository, TaskFacade taskFacade, PaymentFacade paymentFacade,
            AdminFacade adminFacade, BookingRealtimePublisher realtimePublisher,
            ApplicationEventPublisher eventPublisher, Clock clock) {
        this.bookingRepository = bookingRepository;
        this.taskFacade = taskFacade;
        this.paymentFacade = paymentFacade;
        this.adminFacade = adminFacade;
        this.realtimePublisher = realtimePublisher;
        this.eventPublisher = eventPublisher;
        this.clock = clock;
    }

    /** Doc booking theo applicationId va anh xa sang BookingSummary de tra cho module khac. */
    @Override
    public Optional<BookingSummary> findByApplicationId(UUID applicationId) {
        return bookingRepository.findByApplicationId(applicationId).map(this::toSummary);
    }

    /** Doc booking theo taskId va anh xa sang BookingSummary - dung de Task tra winningApplicationId cho FE. */
    @Override
    public Optional<BookingSummary> findByTaskId(UUID taskId) {
        return bookingRepository.findByTaskId(taskId).map(this::toSummary);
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

    /**
     * Tinh so viec hoan tat, % hoan tat va % dung gio cua Tasker - dinh nghia xem Javadoc TaskerPerformance.
     * % hoan tat chi tinh viec da xong (2026-11-15, yeu cau nguoi dung): viec dang lam do khong vao mau so de khong
     * lam Tasker mat % oan; chua co trang thai that bai nao cua Tasker nen mau so = tu so (100% khi co viec xong).
     */
    @Override
    @Transactional(readOnly = true)
    public TaskerPerformance getTaskerPerformance(UUID taskerId) {
        long completed = bookingRepository.countByTaskerIdAndStatus(taskerId, BookingStatus.COMPLETED);
        long arrivals = bookingRepository.countArrivalsWithSchedule(taskerId);
        long onTime = arrivals == 0 ? 0 : bookingRepository.countOnTimeArrivals(taskerId);
        return new TaskerPerformance(completed, percent(completed, completed), percent(onTime, arrivals));
    }

    /** Dem so viec Poster da xac nhan hoan tat (booking COMPLETED cua Poster) cho ho so cong khai. */
    @Override
    @Transactional(readOnly = true)
    public PosterPerformance getPosterPerformance(UUID posterId) {
        return new PosterPerformance(bookingRepository.countByPosterIdAndStatus(posterId, BookingStatus.COMPLETED));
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
     * Tao booking-lite moi - UNIQUE(application_id) o V31 tu chan tao trung neu bi goi lai
     * nham cho cung 1 application. Khong goi nguoc lai Task/Chat o day (tranh circular bean
     * dependency da gap va sua o Round B3, xem docs/PROGRESS-CHAT-MODULE.md) - moi thong tin
     * can thiet do TaskApplicationService truyen vao san.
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
        Instant now = clock.instant();
        UUID bookingId = UUID.randomUUID();
        if (paymentMethod == PaymentMethod.FEE_ONLY_ESCROW) {
            Booking cashBooking = Booking.createConfirmedForCashPayment(bookingId, applicationId, taskId, posterId,
                    taskerId, feeBaseAmount, initialScheduledAt, now);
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
                feeBaseAmount, paymentMethod, initialScheduledAt, now);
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
        return bookingRepository.findByApplicationId(applicationId).map(booking -> {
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
     */
    @Override
    @Transactional
    public BookingSummary confirmCompletion(UUID applicationId, UUID actingPosterId, long approvedExtraTotal) {
        Booking booking = requireBooking(applicationId);
        if (!booking.getPosterId().equals(actingPosterId)) {
            throw new BusinessException(ErrorCode.FORBIDDEN);
        }
        if (booking.getStatus() != BookingStatus.AWAITING_CONFIRMATION) {
            throw new BusinessException(ErrorCode.BOOKING_NOT_AWAITING_CONFIRMATION);
        }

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
        booking.confirmCompletion(now);
        taskFacade.completeTask(booking.getTaskId());

        if (booking.getPaymentMethod() == PaymentMethod.FEE_ONLY_ESCROW) {
            long cashTotal = booking.getFeeBaseAmount() + approvedExtraTotal;
            long obligationAmount = BigDecimal.valueOf(cashTotal)
                    .multiply(adminFacade.getPlatformFeeRate()).setScale(0, RoundingMode.DOWN).longValueExact();
            PlatformFeeObligationSummary obligation = paymentFacade.createFeeObligation(booking.getId(),
                    booking.getTaskerId(), obligationAmount);
            realtimePublisher.publishStatusChange(applicationId, booking.getStatus(), now);
            // 2026-11-08: don tien mat cung phat su kien (truoc day return som nen Tasker/Poster khong nhan thong bao nao).
            eventPublisher.publishEvent(new BookingCompletedEvent(applicationId, booking.getTaskId(),
                    booking.getPosterId(), booking.getTaskerId(), 0L, true, obligationAmount, obligation.dueAt()));
            return toSummary(booking, obligationAmount, null);
        }

        long platformFee = BigDecimal.valueOf(heldAmount).multiply(adminFacade.getPlatformFeeRate())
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

    /** Booking phai ton tai cho application nay - BOOKING_NOT_FOUND neu UC11 chua tung chon ung vien nay. */
    private Booking requireBooking(UUID applicationId) {
        return bookingRepository.findByApplicationId(applicationId)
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
     * (bao cao nguoi dung - dem nguoc FE khong hien) chi tra cuu them khi booking con
     * PENDING_ESCROW (cua so ngan, 1 lan tra cuu re khong dang lo cho cac trang thai khac).
     */
    private BookingSummary toSummary(Booking booking, Long platformFee, Long taskerNetAmount, String checkoutUrl) {
        Instant escrowExpiresAt = booking.getStatus() == BookingStatus.PENDING_ESCROW
                ? paymentFacade.findEscrowSummary(booking.getId()).map(EscrowHoldSummary::expiresAt).orElse(null)
                : null;
        // Han chot danh gia chi co nghia khi booking da COMPLETED (completedAt khac null) - doc tham so moi lan, re.
        Instant reviewWindowEndsAt = booking.getCompletedAt() != null
                ? booking.getCompletedAt().plus(Duration.ofDays(adminFacade.getReviewWindowDays()))
                : null;
        return new BookingSummary(booking.getId(), booking.getApplicationId(), booking.getTaskId(),
                booking.getPosterId(), booking.getTaskerId(), booking.getFeeBaseAmount(),
                booking.getPaymentMethod(), booking.getStatus(), booking.getScheduledAt(), platformFee,
                taskerNetAmount, booking.getCreatedAt(), booking.getCompletedAt(), checkoutUrl, escrowExpiresAt,
                reviewWindowEndsAt);
    }
}
