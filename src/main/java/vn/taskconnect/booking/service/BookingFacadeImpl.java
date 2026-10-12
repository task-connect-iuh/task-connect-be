package vn.taskconnect.booking.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.taskconnect.admin.api.AdminFacade;
import vn.taskconnect.booking.api.BookingFacade;
import vn.taskconnect.booking.api.BookingStatus;
import vn.taskconnect.booking.api.PaymentMethod;
import vn.taskconnect.booking.api.dto.BookingEscrowSummary;
import vn.taskconnect.booking.api.dto.BookingSummary;
import vn.taskconnect.booking.entity.Booking;
import vn.taskconnect.booking.infrastructure.BookingRealtimePublisher;
import vn.taskconnect.booking.repository.BookingRepository;
import vn.taskconnect.common.exception.BusinessException;
import vn.taskconnect.common.exception.ErrorCode;
import vn.taskconnect.payment.api.PaymentFacade;
import vn.taskconnect.payment.api.dto.EscrowHoldSummary;
import vn.taskconnect.payment.api.dto.EscrowTopupSummary;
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
    private final Clock clock;

    BookingFacadeImpl(BookingRepository bookingRepository, TaskFacade taskFacade, PaymentFacade paymentFacade,
            AdminFacade adminFacade, BookingRealtimePublisher realtimePublisher, Clock clock) {
        this.bookingRepository = bookingRepository;
        this.taskFacade = taskFacade;
        this.paymentFacade = paymentFacade;
        this.adminFacade = adminFacade;
        this.realtimePublisher = realtimePublisher;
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
     * Tao booking-lite moi - UNIQUE(application_id) o V31 tu chan tao trung neu bi goi lai
     * nham cho cung 1 application. Khong goi nguoc lai Task/Chat o day (tranh circular bean
     * dependency da gap va sua o Round B3, xem docs/PROGRESS-CHAT-MODULE.md) - moi thong tin
     * can thiet do TaskApplicationService truyen vao san. Tu 2026-10-02: tinh holdAmount theo
     * paymentMethod (FULL_ESCROW giu nguyen feeBaseAmount, FEE_ONLY_ESCROW chi giu 8% phi nen
     * tang - lam tron XUONG, cung quy tac voi TaskApplicationService.computePlatformFee) roi goi
     * PaymentFacade.holdInitial() giu tien that - neu buoc giu tien loi, @Transactional rollback
     * ca Booking (GUARDRAIL 2 CLAUDE.md). Booking duoc save() (enqueue insert) TRUOC khi goi
     * holdInitial() - PaymentEscrowHold.bookingId la cot UUID thuong, KHONG phai quan he JPA
     * (@ManyToOne) toi Booking, nen Hibernate khong biet thu tu FK phu thuoc va flush insert theo
     * dung thu tu duoc enqueue; neu holdInitial() enqueue truoc, flush se insert payment_escrow_holds
     * truoc booking_bookings va vi pham FK (da gap khi auto-flush boi 1 SELECT sau do trong cung
     * transaction, xem BookingFacadeImpl.getEscrowBreakdown()).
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
        long holdAmount = computeHoldAmount(feeBaseAmount, paymentMethod);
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
        paymentFacade.holdInitial(bookingId, posterId, taskerId, holdAmount);
        return toSummary(booking);
    }

    /**
     * Buoc 2 (moi) cua UC11 - xem Javadoc BookingFacade.requestEscrowCheckoutLink(). Goi
     * PaymentFacade.requestCheckoutLink() NGOAI transaction nay that ra KHONG dung - method nay
     * van @Transactional vi chinh no khong ghi gi ca (paymentFacade.requestCheckoutLink() tu lo
     * viec tach transaction rieng cho buoc goi PayOS, xem Javadoc PaymentFacadeImpl).
     */
    @Override
    @Transactional(readOnly = true)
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
     * neu application chua tung co booking. Khong nen xay ra truong hop co booking ma khong co
     * escrow hold (holdInitial() luon goi truoc khi Booking duoc luu, xem createFromApplication)
     * nen escrow hold thieu la loi bat bien he thong (IllegalStateException).
     */
    @Override
    @Transactional(readOnly = true)
    public Optional<BookingEscrowSummary> getEscrowBreakdown(UUID applicationId) {
        return bookingRepository.findByApplicationId(applicationId).map(booking -> {
            EscrowHoldSummary hold = paymentFacade.findEscrowSummary(booking.getId())
                    .orElseThrow(() -> new IllegalStateException(
                            "Booking " + booking.getId() + " chưa từng được giữ tiền."));
            String pendingTopupCheckoutUrl = paymentFacade.findPendingTopupCheckoutUrl(booking.getId()).orElse(null);
            return new BookingEscrowSummary(booking.getId(), booking.getFeeBaseAmount(), booking.getPaymentMethod(),
                    hold.heldAmount(), hold.status(), pendingTopupCheckoutUrl);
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
        return new BookingEscrowSummary(booking.getId(), booking.getFeeBaseAmount(), booking.getPaymentMethod(),
                hold.heldAmount(), hold.status(), topup.map(EscrowTopupSummary::checkoutUrl).orElse(null));
    }

    /** Buoc 2 cua "Nap" chi phi phat sinh - xem Javadoc BookingFacade.requestTopupCheckoutLink(), uy quyen cho PaymentFacade. KHONG @Transactional - goi PayOS. */
    @Override
    public void requestTopupCheckoutLink(UUID applicationId) {
        Booking booking = requireBooking(applicationId);
        paymentFacade.requestTopupCheckoutLink(booking.getId());
    }

    /**
     * So tien phai giu that luc tao booking, theo phuong thuc thanh toan da chon (quyet dinh
     * nguoi dung 2026-10-02): FULL_ESCROW giu nguyen fee_base; FEE_ONLY_ESCROW chi giu phi nen
     * tang (fee_base x ty le, lam tron XUONG ve dong nguyen - cung quy tac lam tron voi
     * TaskApplicationService.computePlatformFee(), phan du thuoc ve Tasker).
     */
    private long computeHoldAmount(long feeBaseAmount, PaymentMethod paymentMethod) {
        if (paymentMethod == PaymentMethod.FULL_ESCROW) {
            return feeBaseAmount;
        }
        BigDecimal feeRate = adminFacade.getPlatformFeeRate();
        return BigDecimal.valueOf(feeBaseAmount).multiply(feeRate).setScale(0, RoundingMode.DOWN).longValueExact();
    }

    /**
     * Gate doc thuan tuy cho UC16 muc 9 (doi lich) - booking phai ton tai cho application nay
     * va task cua no phai dang ASSIGNED (chua COMPLETED). Khong ghi gi vao DB - xem Javadoc
     * BookingFacade.proposeReschedule().
     */
    @Override
    @Transactional(readOnly = true)
    public void proposeReschedule(UUID applicationId) {
        Booking booking = requireBooking(applicationId);
        TaskStatus taskStatus = taskFacade.findTask(booking.getTaskId())
                .orElseThrow(() -> new BusinessException(ErrorCode.RESCHEDULE_NOT_ALLOWED))
                .status();
        if (taskStatus != TaskStatus.ASSIGNED) {
            throw new BusinessException(ErrorCode.RESCHEDULE_NOT_ALLOWED);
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
        booking.startMoving(now);
        realtimePublisher.publishStatusChange(applicationId, booking.getStatus(), now);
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
        return toSummary(booking);
    }

    /**
     * Poster xac nhan hoan tat - xem Javadoc BookingFacade.confirmCompletion(). Goi
     * taskFacade.completeTask() NGAY SAU khi booking chuyen COMPLETED, trong cung transaction -
     * khong duoc de Booking COMPLETED ma Task con ASSIGNED (GUARDRAIL 2 CLAUDE.md). Tu
     * 2026-10-07 (quyet dinh nguoi dung) giai ngan THAT ngay trong cung transaction: tinh phi
     * nen tang tren SO TIEN DANG GIU THAT (paymentFacade.findEscrowSummary().heldAmount(), KHONG
     * phai feeBaseAmount - 2 so nay khac nhau neu co chi phi phat sinh da duyet), lam tron
     * XUONG ve dong nguyen (cung quy tac voi computeHoldAmount()/TaskApplicationService.
     * computePlatformFee()), phan con lai cong het vao vi Tasker qua paymentFacade.release().
     * Dot nay KHONG tao vi/but toan rieng cho phan phi nen tang - chi tru ra khoi so cong vao
     * vi Tasker, chua co noi "nhan" khoan phi do (gioi han pham vi hop ly cho mo phong giai
     * ngan, xem docs/PROGRESS-BOOKING-MODULE.md).
     */
    @Override
    @Transactional
    public BookingSummary confirmCompletion(UUID applicationId, UUID actingPosterId) {
        Booking booking = requireBooking(applicationId);
        if (!booking.getPosterId().equals(actingPosterId)) {
            throw new BusinessException(ErrorCode.FORBIDDEN);
        }
        if (booking.getStatus() != BookingStatus.AWAITING_CONFIRMATION) {
            throw new BusinessException(ErrorCode.BOOKING_NOT_AWAITING_CONFIRMATION);
        }
        Instant now = clock.instant();
        booking.confirmCompletion(now);
        taskFacade.completeTask(booking.getTaskId());

        long heldAmount = paymentFacade.findEscrowSummary(booking.getId())
                .orElseThrow(() -> new IllegalStateException("Booking " + booking.getId() + " chưa từng được giữ tiền."))
                .heldAmount();
        long platformFee = BigDecimal.valueOf(heldAmount).multiply(adminFacade.getPlatformFeeRate())
                .setScale(0, RoundingMode.DOWN).longValueExact();
        long taskerNetAmount = heldAmount - platformFee;
        paymentFacade.release(booking.getId(), taskerNetAmount);
        realtimePublisher.publishStatusChange(applicationId, booking.getStatus(), now);

        return toSummary(booking, platformFee, taskerNetAmount);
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

    /** Day du nhat - CHI requestEscrowCheckoutLink() dung checkoutUrl khac null. */
    private BookingSummary toSummary(Booking booking, Long platformFee, Long taskerNetAmount, String checkoutUrl) {
        return new BookingSummary(booking.getId(), booking.getApplicationId(), booking.getTaskId(),
                booking.getPosterId(), booking.getTaskerId(), booking.getFeeBaseAmount(),
                booking.getPaymentMethod(), booking.getStatus(), booking.getScheduledAt(), platformFee,
                taskerNetAmount, checkoutUrl);
    }
}
