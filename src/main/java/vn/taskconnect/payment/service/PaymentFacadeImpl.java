package vn.taskconnect.payment.service;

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
import vn.taskconnect.payment.api.dto.BankAccountSummary;
import vn.taskconnect.payment.api.dto.EscrowHoldSummary;
import vn.taskconnect.payment.api.dto.EscrowTopupSummary;
import vn.taskconnect.payment.api.dto.WalletSummary;
import vn.taskconnect.payment.api.dto.WalletTransactionSummary;
import vn.taskconnect.payment.api.dto.WithdrawRequestSummary;
import vn.taskconnect.payment.entity.PaymentBankAccount;
import vn.taskconnect.payment.entity.PaymentEscrowHold;
import vn.taskconnect.payment.entity.PaymentEscrowTopup;
import vn.taskconnect.payment.entity.PaymentWallet;
import vn.taskconnect.payment.entity.PaymentWalletTransaction;
import vn.taskconnect.payment.entity.PaymentWithdrawRequest;
import vn.taskconnect.payment.infrastructure.PayOsApiException;
import vn.taskconnect.payment.infrastructure.PayOsClient;
import vn.taskconnect.payment.repository.PaymentBankAccountRepository;
import vn.taskconnect.payment.repository.PaymentEscrowHoldRepository;
import vn.taskconnect.payment.repository.PaymentEscrowTopupRepository;
import vn.taskconnect.payment.repository.PaymentWalletRepository;
import vn.taskconnect.payment.repository.PaymentWalletTransactionRepository;
import vn.taskconnect.payment.repository.PaymentWithdrawRequestRepository;
import vn.taskconnect.user.api.UserFacade;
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

    private final PaymentWalletRepository walletRepository;
    private final PaymentWalletTransactionRepository transactionRepository;
    private final PaymentEscrowHoldRepository escrowHoldRepository;
    private final PaymentEscrowTopupRepository escrowTopupRepository;
    private final PaymentBankAccountRepository bankAccountRepository;
    private final PaymentWithdrawRequestRepository withdrawRequestRepository;
    private final PayOsClient payOsClient;
    private final AdminFacade adminFacade;
    private final UserFacade userFacade;
    private final AesEncryptionService encryptionService;
    private final AppFrontendProperties frontendProperties;
    private final PlatformTransactionManager transactionManager;
    private final Clock clock;

    PaymentFacadeImpl(PaymentWalletRepository walletRepository,
            PaymentWalletTransactionRepository transactionRepository,
            PaymentEscrowHoldRepository escrowHoldRepository, PaymentEscrowTopupRepository escrowTopupRepository,
            PaymentBankAccountRepository bankAccountRepository,
            PaymentWithdrawRequestRepository withdrawRequestRepository, PayOsClient payOsClient,
            AdminFacade adminFacade, UserFacade userFacade, AesEncryptionService encryptionService,
            AppFrontendProperties frontendProperties, PlatformTransactionManager transactionManager, Clock clock) {
        this.walletRepository = walletRepository;
        this.transactionRepository = transactionRepository;
        this.escrowHoldRepository = escrowHoldRepository;
        this.escrowTopupRepository = escrowTopupRepository;
        this.bankAccountRepository = bankAccountRepository;
        this.withdrawRequestRepository = withdrawRequestRepository;
        this.payOsClient = payOsClient;
        this.adminFacade = adminFacade;
        this.userFacade = userFacade;
        this.encryptionService = encryptionService;
        this.frontendProperties = frontendProperties;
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
            link = payOsClient.createPaymentLink(orderCode, hold.getHeldAmount(), "TC" + orderCode, cancelUrl,
                    returnUrl);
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

    /** Doc ban ghi tam giu theo bookingId, rong neu booking do chua tung duoc giu tien. */
    @Override
    @Transactional(readOnly = true)
    public Optional<EscrowHoldSummary> findEscrowSummary(UUID bookingId) {
        return escrowHoldRepository.findByBookingId(bookingId).map(this::toSummary);
    }

    /**
     * Buoc 1 cua "Nap" chi phi phat sinh - xem Javadoc PaymentFacade.topUpToTarget(). Da co phien
     * PENDING cho hold nay thi tra ve nguyen (idempotent - Poster bam "Nap" nhieu lan chi tao
     * dung 1 phien). Khong lam gi neu targetHeldAmount khong lon hon so hien tai. Ban ghi tam giu
     * PHAI da ton tai (tao boi holdInitial luc confirm) - thieu la loi bat bien he thong
     * (IllegalStateException).
     */
    @Override
    @Transactional
    public Optional<EscrowTopupSummary> topUpToTarget(UUID bookingId, long targetHeldAmount) {
        PaymentEscrowHold hold = escrowHoldRepository.findByBookingId(bookingId)
                .orElseThrow(() -> new IllegalStateException(
                        "Booking " + bookingId + " chưa từng được giữ tiền lần đầu, không thể nạp thêm."));
        Optional<PaymentEscrowTopup> existingPending = escrowTopupRepository
                .findFirstByEscrowHoldIdAndStatusOrderByCreatedAtDesc(hold.getId(), EscrowTopupStatus.PENDING);
        if (existingPending.isPresent()) {
            return Optional.of(toTopupSummary(existingPending.get()));
        }
        long delta = targetHeldAmount - hold.getHeldAmount();
        if (delta <= 0) {
            return Optional.empty();
        }
        PaymentEscrowTopup topup = PaymentEscrowTopup.pending(UUID.randomUUID(), hold.getId(), delta, clock.instant());
        try {
            escrowTopupRepository.saveAndFlush(topup);
        } catch (DataIntegrityViolationException e) {
            // Da co 1 phien PENDING khac duoc tao gan dong thoi (vd double-click) - thua UNIQUE
            // constraint uq_payment_escrow_topups_pending (V79), doc lai dung phien da thang.
            return escrowTopupRepository
                    .findFirstByEscrowHoldIdAndStatusOrderByCreatedAtDesc(hold.getId(), EscrowTopupStatus.PENDING)
                    .map(this::toTopupSummary);
        }
        return Optional.of(toTopupSummary(topup));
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
            link = payOsClient.createPaymentLink(orderCode, topup.getDeltaAmount(), "TCX" + orderCode, cancelUrl,
                    returnUrl);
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

    /**
     * Giai ngan (2026-10-07) - xem Javadoc PaymentFacade.release(). Cong taskerNetAmount (gia
     * lap) vao vi Tasker roi ghi 1 dong ESCROW_RELEASE, cuoi cung chuyen ban ghi tam giu sang
     * RELEASED - CUNG 1 transaction, dung thu tu voi holdInitial() (deposit truoc, doi trang
     * thai sau).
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
        return toSummary(hold);
    }

    /**
     * Hoan tien (moi) - xem Javadoc PaymentFacade.refund(). Cong lai TOAN BO heldAmount vao vi
     * Poster roi ghi 1 dong ESCROW_REFUND, cuoi cung chuyen ban ghi tam giu sang REFUNDED - CUNG
     * 1 transaction, dung thu tu voi release() (deposit truoc, doi trang thai sau).
     *
     * <p>Addendum - tich hop PayOS thuc: dot nay VAN cong vao PaymentWallet gia lap cua Poster
     * (Poster thuc ra KHONG con vi trong mo hinh moi) - hoan tien TRA THANG ve tai khoan ngan
     * hang nguon qua PayOS payout (payer_bank_bin/payer_account_number_enc da luu luc HELD) la
     * viec CHUA lam dot nay, de lai co chu dich (can nguoi goi - Booking - cung voi quy tac huy
     * booking, ngoai pham vi hom nay). Xem docs/PROGRESS-PAYMENT-MODULE.md.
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
        PaymentWallet posterWallet = findOrCreateWallet(hold.getPosterId());
        posterWallet.deposit(hold.getHeldAmount(), now);
        transactionRepository.save(
                PaymentWalletTransaction.escrowRefund(UUID.randomUUID(), posterWallet.getId(), hold.getHeldAmount(),
                        bookingId, now));
        hold.markRefunded(now);
        return toSummary(hold);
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
     * Rut tien qua PayOS payout - xem Javadoc PaymentFacade.requestWithdrawal(). KHONG
     * @Transactional ca method (goi PayOS giua 2 buoc DB) - xem debitWalletAndCreateRequest()/
     * reverseWithdrawal()/markProcessing() tu mo transaction RIENG, NGAN cho tung buoc.
     */
    @Override
    public WithdrawRequestSummary requestWithdrawal(UUID accountId, UUID bankAccountId, long amount,
            String idempotencyKey) {
        Optional<PaymentWithdrawRequest> existing = withdrawRequestRepository
                .findByAccountIdAndIdempotencyKey(accountId, idempotencyKey);
        if (existing.isPresent()) {
            return toWithdrawSummary(existing.get());
        }
        PaymentBankAccount bankAccount = bankAccountRepository.findByIdAndAccountId(bankAccountId, accountId)
                .orElseThrow(() -> new BusinessException(ErrorCode.BANK_ACCOUNT_NOT_FOUND));
        if (bankAccount.getStatus() != BankAccountStatus.VERIFIED) {
            throw new BusinessException(ErrorCode.BANK_ACCOUNT_NOT_VERIFIED);
        }
        WithdrawCreationResult creation = debitWalletAndCreateRequest(accountId, bankAccount.getId(), amount,
                idempotencyKey);
        if (!creation.created()) {
            // Thua dua tao yeu cau (2 request CUNG idempotencyKey toi gan dong thoi) - KHONG goi
            // PayOS lan 2 cho dung 1 yeu cau, tra ve nguyen trang thai hien tai cua ben da thang.
            return toWithdrawSummary(creation.request());
        }
        PaymentWithdrawRequest request = creation.request();
        String bankAccountNumber = encryptionService.decrypt(bankAccount.getBankAccountNumberEnc());
        PayOsClient.Payout payout;
        try {
            payout = payOsClient.createPayout(request.getId().toString(), amount, "Rut tien TaskConnect",
                    bankAccount.getBankBin(), bankAccountNumber, idempotencyKey);
        } catch (PayOsApiException e) {
            reverseWithdrawal(request.getId(), accountId, amount, truncateFailureReason(e.getMessage()));
            throw new BusinessException(ErrorCode.PAYOS_UNAVAILABLE);
        }
        return markProcessing(request.getId(), payout.id());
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
     * Buoc 1 cua rut tien - khoa dong vi (PESSIMISTIC_WRITE, chong TOCTOU khi 2 yeu cau rut gan
     * dong thoi), kiem tra du so du, tru balance NGAY (WITHDRAW_HOLD) va tao ban ghi PENDING -
     * tat ca trong 1 transaction NGAN rieng, TRUOC khi goi PayOS (cam goi API ben ngoai trong
     * transaction dang mo). Thua UNIQUE(account_id, idempotency_key) thi TOAN BO transaction nay
     * (ke ca tru balance) tu dong ROLLBACK (TransactionTemplate lan truyen exception), khong mat
     * tien oan - doc lai dung ban ghi cua ben da thang.
     */
    private WithdrawCreationResult debitWalletAndCreateRequest(UUID accountId, UUID bankAccountId, long amount,
            String idempotencyKey) {
        try {
            PaymentWithdrawRequest request = new TransactionTemplate(transactionManager).execute(status -> {
                PaymentWallet wallet = walletRepository.findByAccountIdForUpdate(accountId)
                        .orElseThrow(() -> new BusinessException(ErrorCode.INSUFFICIENT_BALANCE));
                if (wallet.getBalance() < amount) {
                    throw new BusinessException(ErrorCode.INSUFFICIENT_BALANCE);
                }
                Instant now = clock.instant();
                wallet.withdraw(amount, now);
                PaymentWithdrawRequest newRequest = PaymentWithdrawRequest.pending(UUID.randomUUID(), wallet.getId(),
                        bankAccountId, accountId, amount, idempotencyKey, now);
                withdrawRequestRepository.saveAndFlush(newRequest);
                transactionRepository.save(PaymentWalletTransaction.withdrawHold(UUID.randomUUID(), wallet.getId(),
                        amount, newRequest.getId(), now));
                return newRequest;
            });
            return new WithdrawCreationResult(true, request);
        } catch (DataIntegrityViolationException e) {
            return withdrawRequestRepository.findByAccountIdAndIdempotencyKey(accountId, idempotencyKey)
                    .map(request -> new WithdrawCreationResult(false, request))
                    .orElseThrow(() -> e);
        }
    }

    /** Goi PayOS that bai - hoan lai balance (WITHDRAW_REVERSED) va danh dau FAILED, trong 1 transaction NGAN rieng. */
    private void reverseWithdrawal(UUID requestId, UUID accountId, long amount, String failureReason) {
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

    /** Ket qua debitWalletAndCreateRequest() - created=false nghia la thua dua, request la ban ghi cua ben thang. */
    private record WithdrawCreationResult(boolean created, PaymentWithdrawRequest request) {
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

    /** Anh xa entity PaymentWithdrawRequest sang DTO cong khai WithdrawRequestSummary. */
    private WithdrawRequestSummary toWithdrawSummary(PaymentWithdrawRequest request) {
        return new WithdrawRequestSummary(request.getId(), request.getAmount(), request.getStatus(),
                request.getFailureReason(), request.getCreatedAt(), request.getCompletedAt());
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
                hold.getUpdatedAt(), hold.getCheckoutUrl());
    }

    /** Anh xa entity PaymentEscrowTopup sang DTO cong khai EscrowTopupSummary. */
    private EscrowTopupSummary toTopupSummary(PaymentEscrowTopup topup) {
        return new EscrowTopupSummary(topup.getId(), topup.getEscrowHoldId(), topup.getDeltaAmount(),
                topup.getStatus(), topup.getCheckoutUrl());
    }
}
