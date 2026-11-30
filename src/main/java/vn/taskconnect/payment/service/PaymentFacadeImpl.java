package vn.taskconnect.payment.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.text.Normalizer;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Lazy;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import vn.taskconnect.admin.api.AdminFacade;
import vn.taskconnect.common.config.AppFrontendProperties;
import vn.taskconnect.common.crypto.AesEncryptionService;
import vn.taskconnect.common.exception.BusinessException;
import vn.taskconnect.common.exception.ErrorCode;
import vn.taskconnect.payment.api.BankAccountStatus;
import vn.taskconnect.payment.api.EscrowHoldStatus;
import vn.taskconnect.payment.api.EscrowTopupStatus;
import vn.taskconnect.payment.api.PaymentFacade;
import vn.taskconnect.payment.api.WithdrawRequestStatus;
import vn.taskconnect.payment.api.PlatformFeeObligationStatus;
import vn.taskconnect.payment.api.dto.BankAccountSummary;
import vn.taskconnect.payment.api.dto.EscrowHoldSummary;
import vn.taskconnect.payment.api.dto.EscrowTopupSummary;
import vn.taskconnect.payment.api.dto.PaymentCheckoutLinkResult;
import vn.taskconnect.payment.api.dto.PendingEscrowEvent;
import vn.taskconnect.payment.api.dto.PlatformFeeObligationSummary;
import vn.taskconnect.payment.api.dto.WalletSummary;
import vn.taskconnect.payment.api.dto.WalletTransactionSummary;
import vn.taskconnect.payment.api.dto.WithdrawRequestSummary;
import vn.taskconnect.payment.entity.PaymentBankAccount;
import vn.taskconnect.payment.entity.PaymentEscrowHold;
import vn.taskconnect.payment.entity.PaymentEscrowTopup;
import vn.taskconnect.payment.entity.PaymentWallet;
import vn.taskconnect.payment.entity.PaymentWalletTransaction;
import vn.taskconnect.payment.entity.PaymentWithdrawRequest;
import vn.taskconnect.payment.entity.PlatformFeeObligation;
import vn.taskconnect.payment.infrastructure.OutboxPublisher;
import vn.taskconnect.payment.infrastructure.PayOsApiException;
import vn.taskconnect.payment.infrastructure.PayOsClient;
import vn.taskconnect.payment.repository.PaymentBankAccountRepository;
import vn.taskconnect.payment.repository.PaymentEscrowHoldRepository;
import vn.taskconnect.payment.repository.PaymentEscrowTopupRepository;
import vn.taskconnect.payment.repository.PaymentWalletRepository;
import vn.taskconnect.payment.repository.PaymentWalletTransactionRepository;
import vn.taskconnect.payment.repository.PaymentWithdrawRequestRepository;
import vn.taskconnect.payment.repository.PlatformFeeObligationRepository;
import vn.taskconnect.complaint.api.ComplaintFacade;
import vn.taskconnect.user.api.UserFacade;
import vn.taskconnect.user.api.dto.UserProfileSummary;
import vn.taskconnect.user.api.dto.VerifiedIdentitySummary;

/**
 * Trien khai duy nhat cua PaymentFacade - khong module nao khac trong payment duoc implements
 * interface nay.
 *
 * <p>Addendum (quyet dinh nguoi dung) - tich hop PayOS thuc: {@link #holdInitial} khong con
 * "nap tien gia lap" nua - chi tao 1 ban ghi PENDING (chua gui PayOS), cho Poster thanh toan
 * that qua {@link #requestCheckoutLink}. Poster KHONG con vi (mo hinh thanh toan theo tung giao
 * dich, giong checkout e-commerce) - {@link #release}/{@link #refund} van dung PaymentWallet
 * nhung CHI cho Tasker (tien da giai ngan, chua rut).
 *
 * <p>Addendum - tich hop PayOS thuc cho chi phi phat sinh: {@link #topUpToTarget} cung doi tu
 * "nap tien gia lap ngay" sang 2 buoc giong {@link #holdInitial}/{@link #requestCheckoutLink} -
 * tao {@code PaymentEscrowTopup} PENDING truoc (khong dung PaymentWallet/depositSimulated cua
 * Poster nua), {@link #requestTopupCheckoutLink} goi PayOS gan checkoutUrl sau, webhook
 * (PaymentWebhookService) moi thuc su cong delta_amount vao held_amount khi PAID.
 */
@Service
class PaymentFacadeImpl implements PaymentFacade {

    // Them 2026-10-15 (bao cao nguoi dung: retry payout im lang, khong tim duoc log loi o dau) -
    // truoc do KHONG co Logger nao trong ca module Payment, failureReason CHI duoc ghi vao cot DB
    // payment_withdraw_requests.failure_reason, khong bao gio in ra console/log file. Log o day
    // (khong phai o PayOsClient) vi day la noi DUY NHAT biet du ngu canh nghiep vu (requestId,
    // attemptNumber, so tien) de log co ich, PayOsClient chi biet loi HTTP/signature tho.
    private static final Logger log = LoggerFactory.getLogger(PaymentFacadeImpl.class);

    private final PaymentWalletRepository walletRepository;
    private final PaymentWalletTransactionRepository transactionRepository;
    private final PaymentEscrowHoldRepository escrowHoldRepository;
    private final PaymentEscrowTopupRepository escrowTopupRepository;
    private final PaymentBankAccountRepository bankAccountRepository;
    private final PaymentWithdrawRequestRepository withdrawRequestRepository;
    private final PlatformFeeObligationRepository feeObligationRepository;
    private final PayOsClient payOsClient;
    private final AdminFacade adminFacade;
    private final UserFacade userFacade;
    private final ComplaintFacade complaintFacade;
    private final AesEncryptionService encryptionService;
    private final AppFrontendProperties frontendProperties;
    private final OutboxPublisher outboxPublisher;
    private final PlatformTransactionManager transactionManager;
    private final Clock clock;

    /** Han nop phi nen tang (luong tien mat) - co dinh, chua lam cau hinh duoc qua admin.system_parameters (xem Javadoc PlatformFeeObligation). */
    private static final Duration PLATFORM_FEE_PAYMENT_DEADLINE = Duration.ofDays(3);

    PaymentFacadeImpl(PaymentWalletRepository walletRepository,
            PaymentWalletTransactionRepository transactionRepository,
            PaymentEscrowHoldRepository escrowHoldRepository, PaymentEscrowTopupRepository escrowTopupRepository,
            PaymentBankAccountRepository bankAccountRepository,
            PaymentWithdrawRequestRepository withdrawRequestRepository,
            PlatformFeeObligationRepository feeObligationRepository, PayOsClient payOsClient,
            AdminFacade adminFacade, UserFacade userFacade, @Lazy ComplaintFacade complaintFacade,
            AesEncryptionService encryptionService,
            AppFrontendProperties frontendProperties, OutboxPublisher outboxPublisher,
            PlatformTransactionManager transactionManager, Clock clock) {
        this.walletRepository = walletRepository;
        this.transactionRepository = transactionRepository;
        this.escrowHoldRepository = escrowHoldRepository;
        this.escrowTopupRepository = escrowTopupRepository;
        this.bankAccountRepository = bankAccountRepository;
        this.withdrawRequestRepository = withdrawRequestRepository;
        this.feeObligationRepository = feeObligationRepository;
        this.payOsClient = payOsClient;
        this.adminFacade = adminFacade;
        this.userFacade = userFacade;
        this.complaintFacade = complaintFacade;
        this.encryptionService = encryptionService;
        this.frontendProperties = frontendProperties;
        this.outboxPublisher = outboxPublisher;
        this.transactionManager = transactionManager;
        this.clock = clock;
    }

    /**
     * Giu tien lan dau cho 1 booking vua tao - CHI tao 1 ban ghi PENDING (xem Javadoc class),
     * KHONG goi PayOS o day (goi PayOS la buoc rieng qua {@link #requestCheckoutLink}, tach khoi
     * transaction nay theo .claude/rules/14-payment-escrow.md "cam goi API ben ngoai trong
     * transaction dang mo"). CUNG transaction voi Booking.save() cua caller (BookingFacadeImpl) -
     * dam bao Booking va PaymentEscrowHold PENDING luon ton tai cung nhau hoac khong ton tai gi
     * ca, du chua co checkoutUrl ngay.
     */
    @Override
    @Transactional
    public EscrowHoldSummary holdInitial(UUID bookingId, UUID posterId, UUID taskerId, long holdAmount) {
        Instant now = clock.instant();
        Instant expiresAt = now.plus(Duration.ofMinutes(adminFacade.getEscrowPaymentTimeoutMinutes()));
        PaymentEscrowHold hold = PaymentEscrowHold.pendingPayment(UUID.randomUUID(), bookingId, posterId, taskerId,
                holdAmount, expiresAt, now);
        escrowHoldRepository.save(hold);
        return toSummary(hold);
    }

    /**
     * Buoc 2 cua giu tien lan dau (moi) - goi PayOsClient.createPaymentLink() NGOAI transaction
     * roi gan checkoutUrl vao ban ghi PENDING da co (transaction RIENG, ngan, chi ghi 1 cot). An
     * toan goi lai nhieu lan: da co checkoutUrl thi tra ve nguyen, khong goi PayOS them (idempotent
     * - FE co the goi lai khi load lai trang). Nem BusinessException(PAY-404-ESCROW_NOT_FOUND)
     * neu bookingId khong ton tai, BusinessException(PAY-409-ESCROW_NOT_HELD) tai su dung cho
     * truong hop hold khong con PENDING (da HELD/FAILED/REFUNDED - khong con y nghia tao link
     * moi). Loi goi PayOS (PayOsApiException) duoc BOC lai thanh BusinessException(PAY-503-
     * PAYOS_UNAVAILABLE) - ban ghi PENDING VAN GIU NGUYEN (chua co checkoutUrl), FE/nguoi dung co
     * the thu goi lai method nay, hoac job quet het han se tu chuyen FAILED neu qua lau.
     */
    @Override
    public EscrowHoldSummary requestCheckoutLink(UUID bookingId) {
        PaymentEscrowHold hold = escrowHoldRepository.findByBookingId(bookingId)
                .orElseThrow(() -> new BusinessException(ErrorCode.ESCROW_NOT_FOUND));
        if (hold.getCheckoutUrl() != null) {
            return toSummary(hold);
        }
        if (hold.getStatus() != EscrowHoldStatus.PENDING) {
            throw new BusinessException(ErrorCode.ESCROW_NOT_HELD);
        }
        long orderCode = payOsClient.generateOrderCode();
        String cancelUrl = frontendProperties.frontendBaseUrl() + "/payment/cancel?bookingId=" + bookingId;
        String returnUrl = frontendProperties.frontendBaseUrl() + "/payment/return?bookingId=" + bookingId;
        PayOsClient.PaymentLink link;
        try {
            // expiredAt = DUNG han cua hold nay (khong tre hon) - PayOS tu dong dong link cung
            // luc PaymentEscrowExpiryJob ket luan het han, nen khong con cua so "Poster chuyen
            // khoan sau khi he thong da huy" (xem Javadoc PayOsClient.createPaymentLink() 6 tham so).
            link = payOsClient.createPaymentLink(orderCode, hold.getHeldAmount(), "TC" + orderCode, cancelUrl,
                    returnUrl, toPayOsExpiredAt(hold.getExpiresAt()));
        } catch (PayOsApiException e) {
            throw new BusinessException(ErrorCode.PAYOS_UNAVAILABLE);
        }
        return new TransactionTemplate(transactionManager).execute(status -> {
            PaymentEscrowHold reloaded = escrowHoldRepository.findByBookingId(bookingId)
                    .orElseThrow(() -> new BusinessException(ErrorCode.ESCROW_NOT_FOUND));
            reloaded.attachCheckoutUrl(String.valueOf(orderCode), link.checkoutUrl(), clock.instant());
            return toSummary(reloaded);
        });
    }

    /**
     * Doi han cua minh sang {@code expiredAt} PayOS cho (unix epoch GIAY). Tra null khi ban ghi
     * khong co han - chi xay ra voi du lieu tao TRUOC V72 (hold) / V82 (topup), luc do cot
     * expires_at con NULL; gui null thi link khong tu dong dong, dung hanh vi cu, khong NPE giua
     * luong tien.
     */
    private Long toPayOsExpiredAt(Instant expiresAt) {
        return expiresAt == null ? null : expiresAt.getEpochSecond();
    }

    /** Doc ban ghi tam giu theo bookingId, rong neu booking do chua tung duoc giu tien. */
    @Override
    @Transactional(readOnly = true)
    public Optional<EscrowHoldSummary> findEscrowSummary(UUID bookingId) {
        return escrowHoldRepository.findByBookingId(bookingId).map(this::toSummary);
    }

    /**
     * Buoc 1 cua "Nap" chi phi phat sinh - xem Javadoc PaymentFacade.topUpToTarget(). Da co phien
     * PENDING cho hold nay VA deltaAmount cua no VAN khop voi phan con thieu hien tai thi tra ve
     * nguyen (idempotent - Poster bam "Nap" nhieu lan chi tao dung 1 phien). Khong lam gi neu
     * targetHeldAmount khong lon hon so hien tai. Ban ghi tam giu PHAI da ton tai (tao boi
     * holdInitial luc confirm) - thieu la loi bat bien he thong (IllegalStateException).
     *
     * <p>Addendum (bao cao nguoi dung - "duyet 20k roi 10k, trang thanh toan chi doi 20k") -
     * truoc day CHI kiem tra existingPending.isPresent() ma khong doi chieu deltaAmount: Poster
     * duyet batch1 (20k) -> tao topup PENDING delta=20000, mo link PayOS cho 20.000d -> CHUA tra
     * -> duyet them batch2 (10k) -> targetHeldAmount tang len 30k nhung topUpToTarget() thay da co
     * 1 PENDING roi nen tra NGUYEN ban ghi delta=20000 cu, link PayOS van la 20.000d - lech voi
     * so "Can nap them 30.000d" FE dang hien (tinh tuoi tu buildSummary(), luon dung vi doc lai
     * approvedExtraTotal tu DB). Sua: neu deltaAmount cu KHAC voi phan con thieu MOI, sieu (FAILED)
     * ban ghi cu roi tao ban ghi PENDING moi dung so - xem supersedeStalePendingTopup().
     */
    @Override
    @Transactional
    public Optional<EscrowTopupSummary> topUpToTarget(UUID bookingId, long targetHeldAmount) {
        PaymentEscrowHold hold = escrowHoldRepository.findByBookingId(bookingId)
                .orElseThrow(() -> new IllegalStateException(
                        "Booking " + bookingId + " chưa từng được giữ tiền lần đầu, không thể thanh toán thêm."));
        Optional<PaymentEscrowTopup> existingPending = escrowTopupRepository
                .findFirstByEscrowHoldIdAndStatusOrderByCreatedAtDesc(hold.getId(), EscrowTopupStatus.PENDING);
        long delta = targetHeldAmount - hold.getHeldAmount();
        if (existingPending.isPresent()) {
            PaymentEscrowTopup pending = existingPending.get();
            if (pending.getDeltaAmount() == delta) {
                return Optional.of(toTopupSummary(pending));
            }
            // Phien PENDING cu khong con khop so thieu hien tai (co them batch duoc duyet trong
            // luc no van cho thanh toan) - sieu no, link PayOS cu coi nhu bo (webhook den tre cho
            // link cu van duoc cong tien an toan, xem Javadoc PaymentWebhookService.handleTopupPayment()).
            Instant now = clock.instant();
            pending.markFailed(now);
            escrowTopupRepository.saveAndFlush(pending);
            if (delta <= 0) {
                return Optional.empty();
            }
            return Optional.of(createPendingTopup(hold.getId(), delta, now));
        }
        if (delta <= 0) {
            return Optional.empty();
        }
        return Optional.of(createPendingTopup(hold.getId(), delta, clock.instant()));
    }

    /**
     * Tao 1 ban ghi PaymentEscrowTopup PENDING moi cho dung so delta - tach rieng tu
     * topUpToTarget() de dung lai duoc o ca 2 nhanh (chua co PENDING nao / vua sieu 1 PENDING cu).
     */
    private EscrowTopupSummary createPendingTopup(UUID holdId, long delta, Instant now) {
        Instant expiresAt = now.plus(Duration.ofMinutes(adminFacade.getEscrowPaymentTimeoutMinutes()));
        PaymentEscrowTopup topup = PaymentEscrowTopup.pending(UUID.randomUUID(), holdId, delta, expiresAt, now);
        try {
            escrowTopupRepository.saveAndFlush(topup);
        } catch (DataIntegrityViolationException e) {
            // Da co 1 phien PENDING khac duoc tao gan dong thoi (vd double-click) - thua UNIQUE
            // constraint uq_payment_escrow_topups_pending (V79), doc lai dung phien da thang.
            return escrowTopupRepository
                    .findFirstByEscrowHoldIdAndStatusOrderByCreatedAtDesc(holdId, EscrowTopupStatus.PENDING)
                    .map(this::toTopupSummary)
                    .orElseThrow(() -> new IllegalStateException(
                            "Escrow hold " + holdId + " vua thua UNIQUE pending topup nhung khong doc lai duoc."));
        }
        return toTopupSummary(topup);
    }

    /**
     * Buoc 2 cua "Nap" chi phi phat sinh - xem Javadoc PaymentFacade.requestTopupCheckoutLink().
     * Cung pattern voi requestCheckoutLink(): goi PayOS NGOAI transaction, gan ket qua trong 1
     * transaction NGAN RIENG.
     */
    @Override
    public Optional<EscrowTopupSummary> requestTopupCheckoutLink(UUID bookingId) {
        PaymentEscrowHold hold = escrowHoldRepository.findByBookingId(bookingId)
                .orElseThrow(() -> new BusinessException(ErrorCode.ESCROW_NOT_FOUND));
        Optional<PaymentEscrowTopup> maybeTopup = escrowTopupRepository
                .findFirstByEscrowHoldIdAndStatusOrderByCreatedAtDesc(hold.getId(), EscrowTopupStatus.PENDING);
        if (maybeTopup.isEmpty()) {
            return Optional.empty();
        }
        PaymentEscrowTopup topup = maybeTopup.get();
        if (topup.getCheckoutUrl() != null) {
            return Optional.of(toTopupSummary(topup));
        }
        long orderCode = payOsClient.generateOrderCode();
        String cancelUrl = frontendProperties.frontendBaseUrl() + "/payment/topup-cancel?bookingId=" + bookingId;
        String returnUrl = frontendProperties.frontendBaseUrl() + "/payment/topup-return?bookingId=" + bookingId;
        PayOsClient.PaymentLink link;
        try {
            // expiredAt = dung han cua phien topup nay - cung ly do voi requestCheckoutLink() o
            // tren. Tien ve muon o luong topup KHONG mat (handleTopupPayment() co nhanh FAILED
            // cong thang vao held_amount), nhung dong link dung han van tot hon: Poster khong
            // chuyen vao 1 phien da bi sieu roi phai doi soat lai bang mat.
            link = payOsClient.createPaymentLink(orderCode, topup.getDeltaAmount(), "TCX" + orderCode, cancelUrl,
                    returnUrl, toPayOsExpiredAt(topup.getExpiresAt()));
        } catch (PayOsApiException e) {
            throw new BusinessException(ErrorCode.PAYOS_UNAVAILABLE);
        }
        UUID topupId = topup.getId();
        return new TransactionTemplate(transactionManager).execute(status -> {
            PaymentEscrowTopup reloaded = escrowTopupRepository.findById(topupId)
                    .orElseThrow(() -> new BusinessException(ErrorCode.ESCROW_NOT_FOUND));
            reloaded.attachCheckoutUrl(String.valueOf(orderCode), link.checkoutUrl());
            return Optional.of(toTopupSummary(reloaded));
        });
    }

    /** checkoutUrl cua phien topup PENDING gan nhat, rong neu khong co hold hoac khong co phien nao dang cho - xem Javadoc PaymentFacade. */
    @Override
    @Transactional(readOnly = true)
    public Optional<String> findPendingTopupCheckoutUrl(UUID bookingId) {
        return escrowHoldRepository.findByBookingId(bookingId)
                .flatMap(hold -> escrowTopupRepository.findFirstByEscrowHoldIdAndStatusOrderByCreatedAtDesc(
                        hold.getId(), EscrowTopupStatus.PENDING))
                .map(PaymentEscrowTopup::getCheckoutUrl);
    }

    /** Han chot phien topup PENDING gan nhat - xem Javadoc PaymentFacade.findPendingTopupExpiresAt(). */
    @Override
    @Transactional(readOnly = true)
    public Optional<Instant> findPendingTopupExpiresAt(UUID bookingId) {
        return escrowHoldRepository.findByBookingId(bookingId)
                .flatMap(hold -> escrowTopupRepository.findFirstByEscrowHoldIdAndStatusOrderByCreatedAtDesc(
                        hold.getId(), EscrowTopupStatus.PENDING))
                .map(PaymentEscrowTopup::getExpiresAt);
    }

    /** Phien "Nap" moi nhat da FAILED han chua - xem Javadoc PaymentFacade.latestTopupExpired(). */
    @Override
    @Transactional(readOnly = true)
    public boolean latestTopupExpired(UUID bookingId) {
        return escrowHoldRepository.findByBookingId(bookingId)
                .flatMap(hold -> escrowTopupRepository.findFirstByEscrowHoldIdOrderByCreatedAtDesc(hold.getId()))
                .map(topup -> topup.getStatus() == EscrowTopupStatus.FAILED)
                .orElse(false);
    }

    /**
     * Giai ngan (2026-10-07) - xem Javadoc PaymentFacade.release(). Cong taskerNetAmount vao vi
     * Tasker (ESCROW_RELEASE) roi chuyen ban ghi tam giu sang RELEASED - CUNG 1 transaction,
     * dung thu tu voi holdInitial() (deposit truoc, doi trang thai sau).
     *
     * <p>Addendum (Checkpoint 8, quyet dinh nguoi dung) - tu dong chi tra NGAY, khong con cho
     * Tasker tu bam "Rut tien": NGAY sau khi cong vao vi, tao luon 1 {@code PaymentWithdrawRequest}
     * PENDING + ghi WITHDRAW_HOLD (tru lai dung so tien do) trong CUNG transaction nay - dung
     * tai khoan ngan hang VERIFIED cua Tasker (BAT BUOC phai co san tu luc nhan viec, xem
     * hasVerifiedBankAccount() va 3 gate o Task/Matching/Booking). Khong goi PayOS o day - buoc
     * do tach rieng o {@link #payoutReleasedEarnings}, cam goi API ben ngoai trong transaction
     * dang mo. idempotencyKey = "release:" + bookingId (deterministic) de payoutReleasedEarnings()
     * doc lai dung 1 yeu cau duy nhat cho booking nay, khong tao trung neu goi lai.
     */
    @Override
    @Transactional
    public EscrowHoldSummary release(UUID bookingId, long taskerNetAmount) {
        PaymentEscrowHold hold = escrowHoldRepository.findByBookingId(bookingId)
                .orElseThrow(() -> new BusinessException(ErrorCode.ESCROW_NOT_FOUND));
        if (hold.getStatus() != EscrowHoldStatus.HELD) {
            throw new BusinessException(ErrorCode.ESCROW_NOT_HELD);
        }
        Instant now = clock.instant();
        PaymentWallet taskerWallet = findOrCreateWallet(hold.getTaskerId());
        taskerWallet.deposit(taskerNetAmount, now);
        transactionRepository.save(
                PaymentWalletTransaction.escrowRelease(UUID.randomUUID(), taskerWallet.getId(), taskerNetAmount,
                        bookingId, now));
        hold.markReleased(now);

        PaymentBankAccount bankAccount = bankAccountRepository.findByAccountIdOrderByCreatedAtDesc(hold.getTaskerId())
                .stream()
                .filter(account -> account.getStatus() == BankAccountStatus.VERIFIED)
                .findFirst()
                .orElseThrow(() -> new IllegalStateException("Tasker " + hold.getTaskerId()
                        + " khong co tai khoan ngan hang VERIFIED luc giai ngan - vi pham bat bien he thong "
                        + "(gate bat buoc lien ket tai khoan da chan tu luc nhan viec)."));
        taskerWallet.withdraw(taskerNetAmount, now);
        PaymentWithdrawRequest payoutRequest = PaymentWithdrawRequest.pending(UUID.randomUUID(), taskerWallet.getId(),
                bankAccount.getId(), hold.getTaskerId(), taskerNetAmount, releaseIdempotencyKey(bookingId), now);
        withdrawRequestRepository.save(payoutRequest);
        transactionRepository.save(PaymentWalletTransaction.withdrawHold(UUID.randomUUID(), taskerWallet.getId(),
                taskerNetAmount, payoutRequest.getId(), now));

        return toSummary(hold);
    }

    /**
     * Buoc 2 cua tu dong chi tra ngay (Checkpoint 8) - xem Javadoc PaymentFacade.payoutReleasedEarnings().
     * Goi PayOS payout THAT NGOAI transaction cho yeu cau PENDING da tao trong release(). Goi lai
     * (idempotent) tren 1 yeu cau da qua lan dau (retryCount > 0) hoac khong con PENDING chi tra
     * ve nguyen trang thai hien tai, KHONG goi PayOS lan 2 - de PaymentPayoutRetryJob toan quyen
     * phu trach cac lan thu sau (Checkpoint 9).
     */
    @Override
    public WithdrawRequestSummary payoutReleasedEarnings(UUID bookingId) {
        PaymentEscrowHold hold = escrowHoldRepository.findByBookingId(bookingId)
                .orElseThrow(() -> new BusinessException(ErrorCode.ESCROW_NOT_FOUND));
        PaymentWithdrawRequest request = withdrawRequestRepository
                .findByAccountIdAndIdempotencyKey(hold.getTaskerId(), releaseIdempotencyKey(bookingId))
                .orElseThrow(() -> new IllegalStateException("Booking " + bookingId
                        + " chua tung tao yeu cau chi tra tu dong - release() chua duoc goi truoc do."));
        if (request.getStatus() != WithdrawRequestStatus.PENDING || request.getRetryCount() > 0) {
            return toWithdrawSummary(request);
        }
        long netAmount = deductRefundDebtOnce(request.getId(), hold.getTaskerId(), request.getAmount());
        PaymentWithdrawRequest reloaded = withdrawRequestRepository.findById(request.getId())
                .orElseThrow(() -> new IllegalStateException("Yeu cau rut tien " + request.getId() + " khong ton tai."));
        if (netAmount <= 0) {
            return toWithdrawSummary(reloaded);
        }
        return attemptPayout(reloaded, hold.getTaskerId(), 0);
    }

    /**
     * Tru no hoan tien khieu nai qua han cua Tasker vao dung 1 withdrawRequest nay NGAY TRUOC lan
     * goi PayOS dau tien (xem Javadoc payoutReleasedEarnings(), chi goi tu 1 cho duy nhat nen chi
     * chay dung 1 lan/booking). Giam amount cua request neu con lai < amount ban dau, hoac danh
     * dau COMPLETED truc tiep neu con lai 0 (het sach vao no, Tasker khong nhan gi ky nay). Tra ve
     * so tien con lai THAT SU Tasker duoc nhan (>= 0).
     */
    private long deductRefundDebtOnce(UUID requestId, UUID taskerId, long originalAmount) {
        return new TransactionTemplate(transactionManager).execute(status -> {
            PaymentWithdrawRequest request = withdrawRequestRepository.findById(requestId)
                    .orElseThrow(() -> new IllegalStateException("Yeu cau rut tien " + requestId + " khong ton tai."));
            long remaining = complaintFacade.applyPayoutTowardRefundDebt(taskerId, originalAmount);
            if (remaining != originalAmount) {
                request.reduceForRefundDebt(remaining);
            }
            if (remaining <= 0) {
                request.markCompletedWithoutPayout(clock.instant());
            }
            return remaining;
        });
    }

    /**
     * Thuc hien 1 lan goi PayOS payout that cho 1 yeu cau PENDING - package-private (khong
     * private) de PaymentPayoutRetryJob (cung package payment.service) tai su dung TRUC TIEP cho
     * cac lan thu sau, tranh lap lai y nguyen logic goi PayOS/xu ly ket qua o 2 noi (chi
     * payoutReleasedEarnings() goi voi attemptsSoFar=0, job goi voi attemptsSoFar=request.getRetryCount()).
     * Goi PayOS thanh cong thi chuyen PROCESSING; that bai thi uy quyen PayoutRetryPolicy quyet
     * dinh hen gio thu lai hay FAILED han (xem recordFailedAttempt()).
     */
    WithdrawRequestSummary attemptPayout(PaymentWithdrawRequest request, UUID taskerId, int attemptsSoFar) {
        PaymentBankAccount bankAccount = bankAccountRepository
                .findByIdAndAccountId(request.getBankAccountId(), taskerId)
                .orElseThrow(() -> new IllegalStateException(
                        "Tai khoan ngan hang " + request.getBankAccountId() + " khong ton tai."));
        String bankAccountNumber = encryptionService.decrypt(bankAccount.getBankAccountNumberEnc());
        PayOsClient.Payout payout;
        try {
            // BUG DA SUA (bao cao nguoi dung 2026-10-15, PayOS tra ve code=605 "Idempotency key
            // khong dung dinh dang") - truoc day truyen THANG request.getIdempotencyKey() (dang
            // "release:{bookingId}", chi la khoa tra cuu NOI BO de payoutReleasedEarnings() tim
            // lai dung 1 yeu cau, xem Javadoc releaseIdempotencyKey()) lam header x-idempotency-key
            // gui cho PayOS - PayOS BAT BUOC gia tri nay phai dung dinh dang UUID.
            // BUG DA SUA (bao cao nguoi dung - retry 6/6 lan deu loi 606 "Idempotency key da ton
            // tai") - sau do doi sang request.getId() (dung dinh dang UUID that), nhung id la
            // CO DINH SUOT DOI ban ghi, trong khi reopenForRetry() (Tasker bam "Thu lai" sau khi
            // FAILED han) tai su dung dung 1 ban ghi cho 1 chu ky retry HOAN TOAN MOI - neu key do
            // da tung "chay" o PayOS tu chu ky truoc, moi lan thu o chu ky moi se bi tu choi 606
            // vinh vien. Dung request.getPayosAttemptKey() thay the - on dinh qua 6 lan thu TU DONG
            // trong CUNG 1 chu ky (dung y nghia idempotent that), nhung duoc regenerate rieng moi
            // lan reopenForRetry() mo chu ky moi (xem Javadoc entity).
            // BUG DA SUA (bao cao nguoi dung 2026-10-15, PayOS tra ve code=20 "Mo ta toi da 25 ky
            // tu") - chuoi mo ta cu "TaskConnect tra cong hoan thanh cong viec" dai 41 ky tu, vuot
            // gioi han PayOS. Rut gon con 20 ky tu, van du ro nghia.
            payout = payOsClient.createPayout(request.getId().toString(), request.getAmount(),
                    "TaskConnect tra cong", bankAccount.getBankBin(), bankAccountNumber,
                    request.getPayosAttemptKey());
        } catch (PayOsApiException e) {
            log.warn("PayOS payout that bai (lan thu {}/{}) cho withdrawRequestId={}, accountId={}, amount={}: {}",
                    attemptsSoFar + 1, PayoutRetryPolicy.MAX_ATTEMPTS, request.getId(), taskerId, request.getAmount(),
                    e.getMessage());
            return recordFailedAttempt(request.getId(), taskerId, request.getAmount(), attemptsSoFar + 1,
                    truncateFailureReason(e.getMessage()));
        }
        return markProcessing(request.getId(), payout.id());
    }

    /**
     * Ghi nhan 1 lan thu payout PayOS that bai, lan thu thu attemptNumber (1-based) vua xong -
     * xem Javadoc PayoutRetryPolicy. Con duoi nguong thi hen gio thu lai (PaymentPayoutRetryJob se
     * nhat len dung luc, KHONG hoan lai balance - van "trong qua trinh thu"); het nguong thi hoan
     * lai balance THAT SU va chuyen FAILED han.
     */
    private WithdrawRequestSummary recordFailedAttempt(UUID requestId, UUID accountId, long amount,
            int attemptNumber, String failureReason) {
        if (PayoutRetryPolicy.isExhausted(attemptNumber)) {
            reverseWithdrawal(requestId, accountId, amount, failureReason);
            return toWithdrawSummary(withdrawRequestRepository.findById(requestId)
                    .orElseThrow(() -> new IllegalStateException("Yeu cau rut tien " + requestId + " khong ton tai.")));
        }
        Instant nextRetryAt = clock.instant().plus(PayoutRetryPolicy.delayAfter(attemptNumber));
        return new TransactionTemplate(transactionManager).execute(status -> {
            PaymentWithdrawRequest request = withdrawRequestRepository.findById(requestId)
                    .orElseThrow(() -> new IllegalStateException("Yeu cau rut tien " + requestId + " khong ton tai."));
            request.scheduleRetry(failureReason, attemptNumber, nextRetryAt);
            return toWithdrawSummary(request);
        });
    }

    /** Co it nhat 1 tai khoan ngan hang VERIFIED khong - xem Javadoc PaymentFacade.hasVerifiedBankAccount(). */
    @Override
    @Transactional(readOnly = true)
    public boolean hasVerifiedBankAccount(UUID accountId) {
        return bankAccountRepository.existsByAccountIdAndStatus(accountId, BankAccountStatus.VERIFIED);
    }

    /** Trang thai payout gan voi 1 booking - xem Javadoc PaymentFacade.findPayoutStatus(). */
    @Override
    @Transactional(readOnly = true)
    public Optional<WithdrawRequestSummary> findPayoutStatus(UUID bookingId) {
        return escrowHoldRepository.findByBookingId(bookingId)
                .flatMap(hold -> withdrawRequestRepository.findByAccountIdAndIdempotencyKey(hold.getTaskerId(),
                        releaseIdempotencyKey(bookingId)))
                .map(this::toWithdrawSummary);
    }

    /** Khoa idempotency DETERMINISTIC cho yeu cau chi tra tu dong gan voi 1 bookingId - dung chung giua release()/payoutReleasedEarnings(). */
    private String releaseIdempotencyKey(UUID bookingId) {
        return "release:" + bookingId;
    }

    /**
     * Hoan tien (xem Javadoc PaymentFacade.refund()) - dung khi Booking.cancelByPoster() huy 1
     * booking con dang CONFIRMED. Chi doi trang thai ban ghi tam giu HELD -> REFUNDED trong
     * transaction nay - KHONG goi PayOS o day (.claude/rules/14-payment-escrow.md "cam goi API
     * ben ngoai trong transaction dang mo"). Tien that duoc chi tra ve dung tai khoan nguon
     * (payer_bank_bin/payer_account_number_enc) ngay sau, qua buoc rieng non-transactional
     * payoutEscrowRefund() - goi tu BookingFacadeImpl/controller SAU khi transaction nay da
     * commit, co EscrowRefundPayoutJob tu dong retry neu PayOS loi tam thoi.
     *
     * <p>Addendum 2026-11-11: TRUOC day method nay cong tien vao 1 PaymentWallet gia lap cua
     * Poster (Poster thuc ra khong con vi trong mo hinh moi) - da bo hoan toan, thay bang payout
     * PayOS thuc nhu tren (quyet dinh nguoi dung).
     */
    @Override
    @Transactional
    public EscrowHoldSummary refund(UUID bookingId) {
        PaymentEscrowHold hold = escrowHoldRepository.findByBookingId(bookingId)
                .orElseThrow(() -> new BusinessException(ErrorCode.ESCROW_NOT_FOUND));
        if (hold.getStatus() != EscrowHoldStatus.HELD) {
            throw new BusinessException(ErrorCode.ESCROW_NOT_HELD);
        }
        Instant now = clock.instant();
        hold.markRefunded(now);
        return toSummary(hold);
    }

    /**
     * Chi ho PayOS thuc hoan tien ve dung tai khoan nguon Poster da dung de chuyen khoan - xem
     * Javadoc PaymentFacade.payoutEscrowRefund(). KHONG @Transactional (goi PayOsClient ben trong)
     * - mirror cau truc attemptPayout()/payoutToBankAccount(). Idempotent qua kiem tra
     * refundPayosPayoutId: goi lai nhieu lan (vd EscrowRefundPayoutJob retry) chi thuc su payout
     * 1 lan duy nhat.
     */
    @Override
    public void payoutEscrowRefund(UUID bookingId) {
        PaymentEscrowHold hold = escrowHoldRepository.findByBookingId(bookingId)
                .orElseThrow(() -> new BusinessException(ErrorCode.ESCROW_NOT_FOUND));
        if (hold.getStatus() != EscrowHoldStatus.REFUNDED || hold.getRefundPayosPayoutId() != null) {
            return;
        }
        String accountNumber = encryptionService.decrypt(hold.getPayerAccountNumberEnc());
        PayOsClient.Payout payout;
        try {
            payout = payOsClient.createPayout(hold.getBookingId().toString(), hold.getHeldAmount(),
                    "TaskConnect hoan tien", hold.getPayerBankBin(), accountNumber, hold.getRefundIdempotencyKey());
        } catch (PayOsApiException e) {
            log.warn("PayOS payoutEscrowRefund that bai cho bookingId={}: {}", bookingId, e.getMessage());
            throw new BusinessException(ErrorCode.PAYOS_UNAVAILABLE);
        }
        UUID holdId = hold.getId();
        new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
            PaymentEscrowHold reloaded = escrowHoldRepository.findById(holdId)
                    .orElseThrow(() -> new BusinessException(ErrorCode.ESCROW_NOT_FOUND));
            if (reloaded.getRefundPayosPayoutId() == null) {
                reloaded.attachRefundPayoutId(payout.id(), clock.instant());
            }
        });
    }

    /** So du vi hien tai - xem Javadoc PaymentFacade.findWallet(). KHONG tao vi moi chi vi 1 lenh doc. */
    @Override
    @Transactional(readOnly = true)
    public WalletSummary findWallet(UUID accountId) {
        long balance = walletRepository.findByAccountId(accountId).map(PaymentWallet::getBalance).orElse(0L);
        return new WalletSummary(accountId, balance);
    }

    /** Lich su giao dich vi - xem Javadoc PaymentFacade.listWalletTransactions(). */
    @Override
    @Transactional(readOnly = true)
    public List<WalletTransactionSummary> listWalletTransactions(UUID accountId) {
        return walletRepository.findByAccountId(accountId)
                .map(wallet -> transactionRepository.findByWalletIdOrderByCreatedAtDesc(wallet.getId()).stream()
                        .map(this::toTransactionSummary)
                        .toList())
                .orElse(List.of());
    }

    /**
     * Lien ket tai khoan ngan hang rut tien - xem Javadoc PaymentFacade.linkBankAccount(). Xac
     * thuc ten NGAY (so sanh da chuan hoa - bo dau, viet hoa, gom khoang trang) voi fullNameOnId
     * cua lan KYC VERIFIED gan nhat qua UserFacade - day la lan dau module Payment goi module
     * User (Payment -> User, dong bo, xem addendum 10-module-boundary.md). Khong khop thi KHONG
     * luu gi ca (nem loi ngay) - tranh ban ghi REJECTED choan mai 1 cho trong UNIQUE(account_id,
     * bank_bin, bank_account_number_hash), nguoi dung chi can go lai dung ten va thu lai ngay.
     */
    @Override
    @Transactional
    public BankAccountSummary linkBankAccount(UUID accountId, String bankBin, String bankAccountNumber,
            String accountHolderName) {
        VerifiedIdentitySummary identity = userFacade.findVerifiedIdentity(accountId)
                .orElseThrow(() -> new BusinessException(ErrorCode.BANK_ACCOUNT_KYC_NOT_VERIFIED));
        if (!normalizeName(identity.fullNameOnId()).equals(normalizeName(accountHolderName))) {
            throw new BusinessException(ErrorCode.BANK_ACCOUNT_NAME_MISMATCH);
        }
        Instant now = clock.instant();
        String hash = sha256Hex(bankBin + ":" + bankAccountNumber);
        byte[] enc = encryptionService.encrypt(bankAccountNumber);
        PaymentBankAccount account = PaymentBankAccount.pendingVerification(UUID.randomUUID(), accountId, bankBin,
                enc, hash, accountHolderName, now);
        account.verify(now);
        try {
            bankAccountRepository.saveAndFlush(account);
        } catch (DataIntegrityViolationException e) {
            throw new BusinessException(ErrorCode.BANK_ACCOUNT_ALREADY_LINKED);
        }
        return toBankAccountSummary(account, bankAccountNumber);
    }

    /**
     * Lien ket tai khoan ngan hang nhan hoan tien cho Poster - xem Javadoc
     * PaymentFacade.linkBankAccountForRefund(). KHAC linkBankAccount(): so ten voi
     * UserFacade.findProfile().fullName() (ho so thuong, khong yeu cau KYC) vi Poster khong bat
     * buoc phai KYC day du.
     */
    @Override
    @Transactional
    public BankAccountSummary linkBankAccountForRefund(UUID posterId, String bankBin, String bankAccountNumber,
            String accountHolderName) {
        UserProfileSummary profile = userFacade.findProfile(posterId)
                .orElseThrow(() -> new BusinessException(ErrorCode.BANK_ACCOUNT_KYC_NOT_VERIFIED));
        if (!normalizeName(profile.fullName()).equals(normalizeName(accountHolderName))) {
            throw new BusinessException(ErrorCode.BANK_ACCOUNT_NAME_MISMATCH);
        }
        Instant now = clock.instant();
        String hash = sha256Hex(bankBin + ":" + bankAccountNumber);
        byte[] enc = encryptionService.encrypt(bankAccountNumber);
        PaymentBankAccount account = PaymentBankAccount.pendingVerification(UUID.randomUUID(), posterId, bankBin,
                enc, hash, accountHolderName, now);
        account.verify(now);
        try {
            bankAccountRepository.saveAndFlush(account);
        } catch (DataIntegrityViolationException e) {
            throw new BusinessException(ErrorCode.BANK_ACCOUNT_ALREADY_LINKED);
        }
        return toBankAccountSummary(account, bankAccountNumber);
    }

    /** Danh sach tai khoan ngan hang da lien ket - xem Javadoc PaymentFacade.listBankAccounts(). */
    @Override
    @Transactional(readOnly = true)
    public List<BankAccountSummary> listBankAccounts(UUID accountId) {
        return bankAccountRepository.findByAccountIdOrderByCreatedAtDesc(accountId).stream()
                .map(account -> toBankAccountSummary(account,
                        encryptionService.decrypt(account.getBankAccountNumberEnc())))
                .toList();
    }

    /**
     * Checkpoint 9 - thay the hoan toan requestWithdrawal() cu (Checkpoint 7, DA XOA - xem
     * Javadoc PaymentFacade.retryFailedPayout()). Giu cho lai balance (reholdForRetry(), cung
     * transaction rieng) roi goi lai dung PaymentFacadeImpl.attemptPayout() - TAI SU DUNG y
     * nguyen logic goi PayOS/xu ly ket qua voi lan dau tien, khac la attemptsSoFar=0 (coi nhu
     * mot chu ky retry MOI, khong tiep tuc dem tu lan truoc).
     */
    @Override
    public WithdrawRequestSummary retryFailedPayout(UUID accountId, UUID withdrawRequestId) {
        PaymentWithdrawRequest request = withdrawRequestRepository.findByIdAndAccountId(withdrawRequestId, accountId)
                .orElseThrow(() -> new BusinessException(ErrorCode.WITHDRAW_REQUEST_NOT_FOUND));
        if (request.getStatus() != WithdrawRequestStatus.FAILED) {
            throw new BusinessException(ErrorCode.WITHDRAW_REQUEST_NOT_FAILED);
        }
        reholdForRetry(request.getId(), accountId, request.getAmount());
        PaymentWithdrawRequest reloaded = withdrawRequestRepository.findById(withdrawRequestId)
                .orElseThrow(() -> new IllegalStateException(
                        "Yeu cau rut tien " + withdrawRequestId + " khong ton tai."));
        return attemptPayout(reloaded, accountId, 0);
    }

    /** Danh sach yeu cau rut tien - xem Javadoc PaymentFacade.listWithdrawals(). */
    @Override
    @Transactional(readOnly = true)
    public List<WithdrawRequestSummary> listWithdrawals(UUID accountId) {
        return withdrawRequestRepository.findByAccountIdOrderByCreatedAtDesc(accountId).stream()
                .map(this::toWithdrawSummary)
                .toList();
    }

    /**
     * Giu cho lai balance (tru lan 2, giong luc tao yeu cau lan dau) va dua yeu cau tu FAILED ve
     * lai PENDING (xem PaymentWithdrawRequest.reopenForRetry()) - trong 1 transaction rieng,
     * TRUOC khi goi PayOS (cam goi API ben ngoai trong transaction dang mo). Khoa dong vi
     * (PESSIMISTIC_WRITE) cung ly do voi luc tao yeu cau rut lan dau - chong TOCTOU neu Tasker
     * bam "Thu lai" ngay luc balance dang bi dong khac.
     */
    private void reholdForRetry(UUID requestId, UUID accountId, long amount) {
        new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
            PaymentWallet wallet = walletRepository.findByAccountIdForUpdate(accountId)
                    .orElseThrow(() -> new BusinessException(ErrorCode.INSUFFICIENT_BALANCE));
            if (wallet.getBalance() < amount) {
                throw new BusinessException(ErrorCode.INSUFFICIENT_BALANCE);
            }
            Instant now = clock.instant();
            wallet.withdraw(amount, now);
            transactionRepository.save(PaymentWalletTransaction.withdrawHold(UUID.randomUUID(), wallet.getId(),
                    amount, requestId, now));
            PaymentWithdrawRequest request = withdrawRequestRepository.findById(requestId)
                    .orElseThrow(() -> new IllegalStateException("Yeu cau rut tien " + requestId + " khong ton tai."));
            request.reopenForRetry(now);
        });
    }

    /** Goi PayOS that bai - hoan lai balance (WITHDRAW_REVERSED) va danh dau FAILED, trong 1 transaction NGAN rieng. */
    private void reverseWithdrawal(UUID requestId, UUID accountId, long amount, String failureReason) {
        log.error("PayOS payout that bai HAN ({} lan) withdrawRequestId={}, accountId={}, amount={} - da hoan lai "
                + "vao vi, Tasker can tu kich hoat lai qua retryFailedPayout(). Ly do lan cuoi: {}",
                PayoutRetryPolicy.MAX_ATTEMPTS, requestId, accountId, amount, failureReason);
        new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
            PaymentWallet wallet = walletRepository.findByAccountIdForUpdate(accountId)
                    .orElseThrow(() -> new IllegalStateException(
                            "Vi " + accountId + " khong ton tai luc hoan lai rut tien."));
            Instant now = clock.instant();
            wallet.deposit(amount, now);
            transactionRepository.save(PaymentWalletTransaction.withdrawReversed(UUID.randomUUID(), wallet.getId(),
                    amount, requestId, now));
            PaymentWithdrawRequest request = withdrawRequestRepository.findById(requestId)
                    .orElseThrow(() -> new IllegalStateException("Yeu cau rut tien " + requestId + " khong ton tai."));
            request.markFailed(failureReason, now);
        });
    }

    /** Goi PayOS thanh cong - gan payosPayoutId, chuyen PENDING -> PROCESSING, trong 1 transaction NGAN rieng. */
    private WithdrawRequestSummary markProcessing(UUID requestId, String payosPayoutId) {
        return new TransactionTemplate(transactionManager).execute(status -> {
            PaymentWithdrawRequest request = withdrawRequestRepository.findById(requestId)
                    .orElseThrow(() -> new IllegalStateException("Yeu cau rut tien " + requestId + " khong ton tai."));
            request.markProcessing(payosPayoutId, clock.instant());
            return toWithdrawSummary(request);
        });
    }

    /** Cat gon ly do loi PayOS cho vua cot failure_reason (VARCHAR(255)). */
    private String truncateFailureReason(String message) {
        if (message == null) {
            return null;
        }
        return message.length() <= 255 ? message : message.substring(0, 255);
    }

    /** Chuan hoa ten de so sanh khong phan biet hoa/thuong, khong phan biet dau, khong phan biet khoang trang thua. */
    private String normalizeName(String name) {
        String decomposed = Normalizer.normalize(name, Normalizer.Form.NFD);
        String withoutDiacritics = decomposed.replaceAll("\\p{M}", "")
                .replace('Đ', 'D').replace('đ', 'd');
        return withoutDiacritics.toUpperCase(Locale.ROOT).replaceAll("\\s+", " ").trim();
    }

    /** Che bot so tai khoan, chi lo 4 so cuoi (vd "******1234") - KHONG bao gio tra so day du ra ngoai module. */
    private String mask(String accountNumber) {
        if (accountNumber.length() <= 4) {
            return "*".repeat(accountNumber.length());
        }
        return "*".repeat(accountNumber.length() - 4) + accountNumber.substring(accountNumber.length() - 4);
    }

    private String sha256Hex(String input) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(input.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 luon san co tren JVM chuan, khong bao gio xay ra.", e);
        }
    }

    /** Anh xa entity PaymentWalletTransaction sang DTO cong khai WalletTransactionSummary. */
    private WalletTransactionSummary toTransactionSummary(PaymentWalletTransaction transaction) {
        return new WalletTransactionSummary(transaction.getId(), transaction.getTypeName(), transaction.getAmount(),
                transaction.getNote(), transaction.getCreatedAt());
    }

    /** Anh xa entity PaymentBankAccount sang DTO cong khai BankAccountSummary (che so tai khoan). */
    private BankAccountSummary toBankAccountSummary(PaymentBankAccount account, String rawAccountNumber) {
        return new BankAccountSummary(account.getId(), account.getBankBin(), mask(rawAccountNumber),
                account.getAccountHolderName(), account.getStatus(), account.getCreatedAt());
    }

    /** Tien to idempotencyKey cua yeu cau chi tra tu dong tao boi payoutReleasedEarnings() - xem releaseIdempotencyKey(). */
    private static final String RELEASE_IDEMPOTENCY_PREFIX = "release:";

    /** Anh xa entity PaymentWithdrawRequest sang DTO cong khai WithdrawRequestSummary. */
    private WithdrawRequestSummary toWithdrawSummary(PaymentWithdrawRequest request) {
        return new WithdrawRequestSummary(request.getId(), parseBookingId(request.getIdempotencyKey()),
                request.getBankAccountId(), request.getAmount(), request.getStatus(), request.getFailureReason(),
                request.getRetryCount(), request.getNextRetryAt(), request.getCreatedAt(), request.getCompletedAt());
    }

    /** Suy bookingId tu idempotencyKey dang "release:{uuid}", null neu khong dung dinh dang nay. */
    private UUID parseBookingId(String idempotencyKey) {
        if (idempotencyKey == null || !idempotencyKey.startsWith(RELEASE_IDEMPOTENCY_PREFIX)) {
            return null;
        }
        try {
            return UUID.fromString(idempotencyKey.substring(RELEASE_IDEMPOTENCY_PREFIX.length()));
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    /** Lay vi hien co cua 1 tai khoan, hoac tao moi (so du 0) neu day la lan dau can toi vi. */
    private PaymentWallet findOrCreateWallet(UUID accountId) {
        return walletRepository.findByAccountId(accountId)
                .orElseGet(() -> walletRepository.save(PaymentWallet.createEmpty(UUID.randomUUID(), accountId,
                        clock.instant())));
    }

    /** Anh xa entity PaymentEscrowHold sang DTO cong khai EscrowHoldSummary. */
    private EscrowHoldSummary toSummary(PaymentEscrowHold hold) {
        return new EscrowHoldSummary(hold.getId(), hold.getBookingId(), hold.getHeldAmount(), hold.getStatus(),
                hold.getUpdatedAt(), hold.getCheckoutUrl(), hold.getExpiresAt(), hold.getRefundCompletedAt());
    }

    /** Anh xa entity PaymentEscrowTopup sang DTO cong khai EscrowTopupSummary. */
    private EscrowTopupSummary toTopupSummary(PaymentEscrowTopup topup) {
        return new EscrowTopupSummary(topup.getId(), topup.getEscrowHoldId(), topup.getDeltaAmount(),
                topup.getStatus(), topup.getCheckoutUrl());
    }

    /**
     * Tao nghia vu nop phi nen tang cho luong tien mat - xem Javadoc PaymentFacade.createFeeObligation().
     * Idempotent qua UNIQUE(booking_id): da co nghia vu cho bookingId nay thi tra ve nguyen (tranh
     * tao trung neu confirmCompletion() vo tinh duoc goi lai).
     */
    @Override
    @Transactional
    public PlatformFeeObligationSummary createFeeObligation(UUID bookingId, UUID taskerId, long amount) {
        Optional<PlatformFeeObligation> existing = feeObligationRepository.findByBookingId(bookingId);
        if (existing.isPresent()) {
            return toFeeObligationSummary(existing.get());
        }
        Instant now = clock.instant();
        PlatformFeeObligation obligation = PlatformFeeObligation.pending(UUID.randomUUID(), bookingId, taskerId,
                amount, now.plus(PLATFORM_FEE_PAYMENT_DEADLINE), now);
        try {
            feeObligationRepository.saveAndFlush(obligation);
        } catch (DataIntegrityViolationException e) {
            // Da co 1 nghia vu khac duoc tao gan dong thoi - doc lai dung ban ghi da thang UNIQUE constraint.
            return feeObligationRepository.findByBookingId(bookingId).map(this::toFeeObligationSummary)
                    .orElseThrow(() -> e);
        }
        return toFeeObligationSummary(obligation);
    }

    /**
     * Buoc 2 cua nop phi nen tang - xem Javadoc PaymentFacade.requestFeeObligationCheckoutLink().
     * Cung pattern voi requestTopupCheckoutLink(): goi PayOS NGOAI transaction, gan ket qua trong
     * 1 transaction NGAN RIENG.
     */
    @Override
    public Optional<PlatformFeeObligationSummary> requestFeeObligationCheckoutLink(UUID bookingId) {
        Optional<PlatformFeeObligation> maybeObligation = feeObligationRepository.findByBookingId(bookingId);
        if (maybeObligation.isEmpty()) {
            return Optional.empty();
        }
        PlatformFeeObligation obligation = maybeObligation.get();
        if (obligation.getCheckoutUrl() != null) {
            return Optional.of(toFeeObligationSummary(obligation));
        }
        long orderCode = payOsClient.generateOrderCode();
        String cancelUrl = frontendProperties.frontendBaseUrl() + "/payment/platform-fee-cancel?bookingId=" + bookingId;
        String returnUrl = frontendProperties.frontendBaseUrl() + "/payment/platform-fee-return?bookingId=" + bookingId;
        PayOsClient.PaymentLink link;
        try {
            link = payOsClient.createPaymentLink(orderCode, obligation.getAmount(), "TCF" + orderCode, cancelUrl,
                    returnUrl);
        } catch (PayOsApiException e) {
            throw new BusinessException(ErrorCode.PAYOS_UNAVAILABLE);
        }
        UUID obligationId = obligation.getId();
        return new TransactionTemplate(transactionManager).execute(status -> {
            PlatformFeeObligation reloaded = feeObligationRepository.findById(obligationId)
                    .orElseThrow(() -> new BusinessException(ErrorCode.ESCROW_NOT_FOUND));
            reloaded.attachCheckoutUrl(String.valueOf(orderCode), link.checkoutUrl());
            return Optional.of(toFeeObligationSummary(reloaded));
        });
    }

    /** Doc nghia vu nop phi nen tang theo bookingId - xem Javadoc PaymentFacade.findFeeObligation(). */
    @Override
    @Transactional(readOnly = true)
    public Optional<PlatformFeeObligationSummary> findFeeObligation(UUID bookingId) {
        return feeObligationRepository.findByBookingId(bookingId).map(this::toFeeObligationSummary);
    }

    /** Tasker co nghia vu phi nen tang nao dang OVERDUE khong - xem Javadoc PaymentFacade.hasOverdueFeeObligation(). */
    @Override
    @Transactional(readOnly = true)
    public boolean hasOverdueFeeObligation(UUID taskerId) {
        return feeObligationRepository.existsByTaskerIdAndStatus(taskerId, PlatformFeeObligationStatus.OVERDUE);
    }

    /** Uy quyen ComplaintFacade - xem Javadoc PaymentFacade.hasOverdueRefundObligation(). */
    @Override
    @Transactional(readOnly = true)
    public boolean hasOverdueRefundObligation(UUID taskerId) {
        return complaintFacade.hasOverdueRefundObligation(taskerId);
    }

    /** Danh sach nghia vu phi nen tang chua tra cua 1 Tasker - xem Javadoc PaymentFacade.findUnpaidFeeObligations(). */
    @Override
    @Transactional(readOnly = true)
    public List<PlatformFeeObligationSummary> findUnpaidFeeObligations(UUID taskerId) {
        return feeObligationRepository
                .findByTaskerIdAndStatusInOrderByDueAtAsc(taskerId,
                        List.of(PlatformFeeObligationStatus.PENDING, PlatformFeeObligationStatus.OVERDUE))
                .stream().map(this::toFeeObligationSummary).toList();
    }

    /** Anh xa entity PlatformFeeObligation sang DTO cong khai PlatformFeeObligationSummary. */
    private PlatformFeeObligationSummary toFeeObligationSummary(PlatformFeeObligation obligation) {
        return new PlatformFeeObligationSummary(obligation.getId(), obligation.getBookingId(),
                obligation.getAmount(), obligation.getStatus(), obligation.getDueAt(), obligation.getCheckoutUrl());
    }

    /** Doc danh sach su kien outbox chua xu ly - xem Javadoc PaymentFacade.pollUnpublishedEscrowEvents(). */
    @Override
    @Transactional(readOnly = true)
    public List<PendingEscrowEvent> pollUnpublishedEscrowEvents(int limit) {
        return outboxPublisher.pollUnpublished(limit);
    }

    /** Danh dau 1 su kien outbox da xu ly xong - xem Javadoc PaymentFacade.markEscrowEventProcessed(). */
    @Override
    @Transactional
    public void markEscrowEventProcessed(UUID eventId) {
        outboxPublisher.markPublished(eventId);
    }

    /** Ghi nhan 1 lan thu xu ly su kien outbox that bai - xem Javadoc PaymentFacade.recordEscrowEventFailure(). */
    @Override
    @Transactional
    public void recordEscrowEventFailure(UUID eventId, String errorMessage) {
        outboxPublisher.recordFailure(eventId, errorMessage);
    }

    /** Tong held_amount dang giu (HELD) cua tat ca booking poster nay tao - xem Javadoc PaymentFacade.sumHeldAmountAsPoster(). */
    @Override
    @Transactional(readOnly = true)
    public long sumHeldAmountAsPost(UUID posterId) {
        return escrowHoldRepository.findByPosterIdAndStatus(posterId, EscrowHoldStatus.HELD).stream()
                .mapToLong(PaymentEscrowHold::getHeldAmount).sum();
    }

    /** Tong held_amount da giai ngan (RELEASED) cua tat ca booking poster nay tao - xem Javadoc PaymentFacade.sumReleasedAmountAsPoster(). */
    @Override
    @Transactional(readOnly = true)
    public long sumReleasedAmountAsPoster(UUID posterId) {
        return escrowHoldRepository.findByPosterIdAndStatus(posterId, EscrowHoldStatus.RELEASED).stream()
                .mapToLong(PaymentEscrowHold::getHeldAmount).sum();
    }

    /** Tong held_amount dang giu (HELD) cua tat ca booking tasker nay nhan - xem Javadoc PaymentFacade.sumHeldAmountAsTasker(). */
    @Override
    @Transactional(readOnly = true)
    public long sumHeldAmountAsTasker(UUID taskerId) {
        // Tasker thay so SAU phi nen tang (yeu cau nguoi dung 2026-11-07) - tinh phi tung hold theo
        // dung cong thuc cua BookingFacadeImpl.confirmCompletion() (lam tron XUONG phi) de so hien
        // thi khop so thuc nhan luc giai ngan. Poster van thay 100% qua sumHeldAmountAsPost().
        BigDecimal feeRate = adminFacade.getPlatformFeeRate();
        return escrowHoldRepository.findByTaskerIdAndStatus(taskerId, EscrowHoldStatus.HELD).stream()
                .mapToLong(hold -> hold.getHeldAmount() - BigDecimal.valueOf(hold.getHeldAmount())
                        .multiply(feeRate).setScale(0, RoundingMode.DOWN).longValueExact())
                .sum();
    }

    /** Tong tien da duoc chi tra thanh cong (COMPLETED) - xem Javadoc PaymentFacade.sumCompletedPayouts(). */
    @Override
    @Transactional(readOnly = true)
    public long sumCompletedPayouts(UUID taskerId) {
        return withdrawRequestRepository.findByAccountIdAndStatus(taskerId, WithdrawRequestStatus.COMPLETED).stream()
                .mapToLong(PaymentWithdrawRequest::getAmount).sum();
    }

    /** Tao payment-request PayOS generic, KHONG dong bo voi entity nao cua Payment - xem Javadoc PaymentFacade.createGenericCheckoutLink(). */
    @Override
    public PaymentCheckoutLinkResult createGenericCheckoutLink(long amount, String description, String cancelUrl,
            String returnUrl) {
        long orderCode = payOsClient.generateOrderCode();
        PayOsClient.PaymentLink link;
        try {
            link = payOsClient.createPaymentLink(orderCode, amount, description, cancelUrl, returnUrl);
        } catch (PayOsApiException e) {
            throw new BusinessException(ErrorCode.PAYOS_UNAVAILABLE);
        }
        return new PaymentCheckoutLinkResult(String.valueOf(orderCode), link.checkoutUrl());
    }

    /**
     * Chi tra 1 lan qua PayOS payout - xem Javadoc PaymentFacade.payoutToBankAccount(). Cung buoc
     * giai ma so tai khoan voi attemptPayout(), nhung KHONG rang buoc theo PaymentWithdrawRequest -
     * caller (ComplaintFacadeImpl/RefundPayoutJob) tu quan ly idempotency/retry cua rieng minh.
     */
    @Override
    @Transactional(readOnly = true)
    public String payoutToBankAccount(UUID bankAccountId, UUID ownerAccountId, long amount, String description,
            String idempotencyKey) {
        PaymentBankAccount bankAccount = bankAccountRepository.findByIdAndAccountId(bankAccountId, ownerAccountId)
                .orElseThrow(() -> new BusinessException(ErrorCode.BANK_ACCOUNT_NOT_FOUND));
        if (bankAccount.getStatus() != BankAccountStatus.VERIFIED) {
            throw new BusinessException(ErrorCode.BANK_ACCOUNT_NOT_VERIFIED);
        }
        String bankAccountNumber = encryptionService.decrypt(bankAccount.getBankAccountNumberEnc());
        PayOsClient.Payout payout;
        try {
            payout = payOsClient.createPayout(idempotencyKey, amount, description, bankAccount.getBankBin(),
                    bankAccountNumber, idempotencyKey);
        } catch (PayOsApiException e) {
            log.warn("PayOS payoutToBankAccount that bai cho bankAccountId={}, ownerAccountId={}, amount={}: {}",
                    bankAccountId, ownerAccountId, amount, e.getMessage());
            throw new BusinessException(ErrorCode.PAYOS_UNAVAILABLE);
        }
        return payout.id();
    }

    /** Doi soat 1 link generic - xem Javadoc PaymentFacade.isGenericCheckoutLinkPaid(). */
    @Override
    public Optional<Boolean> isGenericCheckoutLinkPaid(String payosOrderCode) {
        try {
            long orderCode = Long.parseLong(payosOrderCode);
            PayOsClient.PaymentLink link = payOsClient.getPaymentLinkByOrderCode(orderCode);
            return Optional.of("PAID".equalsIgnoreCase(link.status()));
        } catch (PayOsApiException | NumberFormatException e) {
            return Optional.empty();
        }
    }
}
