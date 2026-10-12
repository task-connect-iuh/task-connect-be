package vn.taskconnect.payment.service;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import vn.taskconnect.admin.api.AdminFacade;
import vn.taskconnect.common.config.AppFrontendProperties;
import vn.taskconnect.common.exception.BusinessException;
import vn.taskconnect.common.exception.ErrorCode;
import vn.taskconnect.payment.api.EscrowHoldStatus;
import vn.taskconnect.payment.api.PaymentFacade;
import vn.taskconnect.payment.api.dto.EscrowHoldSummary;
import vn.taskconnect.payment.entity.PaymentEscrowHold;
import vn.taskconnect.payment.entity.PaymentWallet;
import vn.taskconnect.payment.entity.PaymentWalletTransaction;
import vn.taskconnect.payment.infrastructure.PayOsApiException;
import vn.taskconnect.payment.infrastructure.PayOsClient;
import vn.taskconnect.payment.repository.PaymentEscrowHoldRepository;
import vn.taskconnect.payment.repository.PaymentWalletRepository;
import vn.taskconnect.payment.repository.PaymentWalletTransactionRepository;

/**
 * Trien khai duy nhat cua PaymentFacade - khong module nao khac trong payment duoc implements
 * interface nay.
 *
 * <p>Addendum (quyet dinh nguoi dung) - tich hop PayOS thuc: {@link #holdInitial} khong con
 * "nap tien gia lap" nua - chi tao 1 ban ghi PENDING (chua gui PayOS), cho Poster thanh toan
 * that qua {@link #requestCheckoutLink}. Poster KHONG con vi (mo hinh thanh toan theo tung giao
 * dich, giong checkout e-commerce) - {@link #release}/{@link #refund} van dung PaymentWallet
 * nhung CHI cho Tasker (tien da giai ngan, chua rut). {@link #topUpToTarget} TAM THOI GIU NGUYEN
 * hanh vi gia lap cu (chua tich hop PayOS cho chi phi phat sinh dot nay - de lai co chu dich, xem
 * docs/PROGRESS-PAYMENT-MODULE.md) - vi vay van goi findOrCreateWallet/depositSimulated cho
 * Poster trong nhanh do, KHONG con dung trong holdInitial() nua.
 */
@Service
class PaymentFacadeImpl implements PaymentFacade {

    private final PaymentWalletRepository walletRepository;
    private final PaymentWalletTransactionRepository transactionRepository;
    private final PaymentEscrowHoldRepository escrowHoldRepository;
    private final PayOsClient payOsClient;
    private final AdminFacade adminFacade;
    private final AppFrontendProperties frontendProperties;
    private final PlatformTransactionManager transactionManager;
    private final Clock clock;

    PaymentFacadeImpl(PaymentWalletRepository walletRepository,
            PaymentWalletTransactionRepository transactionRepository,
            PaymentEscrowHoldRepository escrowHoldRepository, PayOsClient payOsClient, AdminFacade adminFacade,
            AppFrontendProperties frontendProperties, PlatformTransactionManager transactionManager, Clock clock) {
        this.walletRepository = walletRepository;
        this.transactionRepository = transactionRepository;
        this.escrowHoldRepository = escrowHoldRepository;
        this.payOsClient = payOsClient;
        this.adminFacade = adminFacade;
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
     * Nap them (gia lap) phan chenh lech de so dang giu dat dung targetHeldAmount - TAM THOI GIU
     * NGUYEN hanh vi gia lap cu (xem Javadoc class, chua tich hop PayOS cho chi phi phat sinh dot
     * nay). Khong lam gi neu targetHeldAmount khong lon hon so hien tai (tranh nap am/nap trung
     * khi goi lai). Ban ghi tam giu PHAI da ton tai (tao boi holdInitial luc confirm) - thieu la
     * loi bat bien he thong (IllegalStateException).
     */
    @Override
    @Transactional
    public EscrowHoldSummary topUpToTarget(UUID bookingId, long targetHeldAmount) {
        PaymentEscrowHold hold = escrowHoldRepository.findByBookingId(bookingId)
                .orElseThrow(() -> new IllegalStateException(
                        "Booking " + bookingId + " chưa từng được giữ tiền lần đầu, không thể nạp thêm."));
        long delta = targetHeldAmount - hold.getHeldAmount();
        if (delta <= 0) {
            return toSummary(hold);
        }
        PaymentWallet wallet = findOrCreateWallet(hold.getPosterId());
        depositSimulated(wallet, delta, bookingId, "Nạp thêm giả lập cho chi phí phát sinh đã được duyệt.");
        moveToTopUpHold(wallet, delta, bookingId);
        hold.increaseHeldAmount(delta, clock.instant());
        return toSummary(hold);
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

    /** Lay vi hien co cua 1 tai khoan, hoac tao moi (so du 0) neu day la lan dau can toi vi. */
    private PaymentWallet findOrCreateWallet(UUID accountId) {
        return walletRepository.findByAccountId(accountId)
                .orElseGet(() -> walletRepository.save(PaymentWallet.createEmpty(UUID.randomUUID(), accountId,
                        clock.instant())));
    }

    /** Ghi nhan tien gia lap "nap vao" vi - chi con dung boi topUpToTarget() (xem Javadoc class). */
    private void depositSimulated(PaymentWallet wallet, long amount, UUID bookingId, String note) {
        Instant now = clock.instant();
        wallet.deposit(amount, now);
        transactionRepository.save(PaymentWalletTransaction.depositSimulated(UUID.randomUUID(), wallet.getId(),
                amount, bookingId, note, now));
    }

    /** Chuyen tien tu vi sang tam giu do NAP THEM - dung trong topUpToTarget(). */
    private void moveToTopUpHold(PaymentWallet wallet, long amount, UUID bookingId) {
        Instant now = clock.instant();
        wallet.withdraw(amount, now);
        transactionRepository.save(
                PaymentWalletTransaction.escrowTopUp(UUID.randomUUID(), wallet.getId(), amount, bookingId, now));
    }

    /** Anh xa entity PaymentEscrowHold sang DTO cong khai EscrowHoldSummary. */
    private EscrowHoldSummary toSummary(PaymentEscrowHold hold) {
        return new EscrowHoldSummary(hold.getId(), hold.getBookingId(), hold.getHeldAmount(), hold.getStatus(),
                hold.getUpdatedAt(), hold.getCheckoutUrl());
    }
}
