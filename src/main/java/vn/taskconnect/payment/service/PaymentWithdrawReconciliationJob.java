package vn.taskconnect.payment.service;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import vn.taskconnect.payment.api.WithdrawRequestStatus;
import vn.taskconnect.payment.entity.PaymentWallet;
import vn.taskconnect.payment.entity.PaymentWalletTransaction;
import vn.taskconnect.payment.entity.PaymentWithdrawRequest;
import vn.taskconnect.payment.infrastructure.PayOsApiException;
import vn.taskconnect.payment.infrastructure.PayOsClient;
import vn.taskconnect.payment.repository.PaymentWalletRepository;
import vn.taskconnect.payment.repository.PaymentWalletTransactionRepository;
import vn.taskconnect.payment.repository.PaymentWithdrawRequestRepository;

/**
 * Quet dinh ky cac yeu cau rut tien con PROCESSING (da goi PayOS thanh cong, chua co ket qua
 * cuoi) - PayOS payout khong tra ve ket qua hoan tat ngay trong response tao payout (chi tra ve
 * trang thai ban dau), nen can doi soat lai qua GET /v1/payouts/{id} (xem PayOsClient.getPayout())
 * cho toi khi approvalState ve trang thai cuoi (COMPLETED/REJECTED/CANCELLED/FAILED), cung tinh
 * than voi PaymentEscrowExpiryJob doi soat PayOS cho lan giu tien dau (khong tu doan, khong tu
 * danh dau thanh cong/that bai khi chua chac chan - PayOS khong phan hoi duoc thi GIU NGUYEN
 * PROCESSING, thu lai lan sau).
 */
@Component
class PaymentWithdrawReconciliationJob {

    private final PaymentWithdrawRequestRepository withdrawRequestRepository;
    private final PaymentWalletRepository walletRepository;
    private final PaymentWalletTransactionRepository transactionRepository;
    private final PayOsClient payOsClient;
    private final PlatformTransactionManager transactionManager;
    private final Clock clock;

    PaymentWithdrawReconciliationJob(PaymentWithdrawRequestRepository withdrawRequestRepository,
            PaymentWalletRepository walletRepository, PaymentWalletTransactionRepository transactionRepository,
            PayOsClient payOsClient, PlatformTransactionManager transactionManager, Clock clock) {
        this.withdrawRequestRepository = withdrawRequestRepository;
        this.walletRepository = walletRepository;
        this.transactionRepository = transactionRepository;
        this.payOsClient = payOsClient;
        this.transactionManager = transactionManager;
        this.clock = clock;
    }

    /** Chay moi phut - danh sach doc o 1 truy van rieng, moi yeu cau xu ly doc lap (xem processOne()). */
    @Scheduled(fixedDelay = 60_000)
    public void reconcileProcessing() {
        List<PaymentWithdrawRequest> processing = withdrawRequestRepository.findByStatus(
                WithdrawRequestStatus.PROCESSING);
        for (PaymentWithdrawRequest request : processing) {
            processOne(request.getId(), request.getPayosPayoutId(), request.getAccountId(), request.getAmount());
        }
    }

    /** Hoi lai PayOS (NGOAI transaction DB) roi ghi ket qua trong 1 transaction NGAN RIENG cho dung yeu cau nay. */
    private void processOne(UUID requestId, String payosPayoutId, UUID accountId, long amount) {
        PayOsClient.Payout payout;
        try {
            payout = payOsClient.getPayout(payosPayoutId);
        } catch (PayOsApiException e) {
            return; // PayOS khong phan hoi duoc/loi tam thoi - giu nguyen PROCESSING, thu lai lan sau.
        }
        String state = payout.approvalState();
        if ("COMPLETED".equalsIgnoreCase(state)) {
            markCompletedSafely(requestId);
        } else if (isTerminalFailure(state)) {
            reverseSafely(requestId, accountId, amount, state);
        }
        // Cac trang thai trung gian khac (DRAFTING/SUBMITTED/SCHEDULED) - giu nguyen PROCESSING, cho lan quet sau.
    }

    /** PayOS tu choi/huy payout - mot trong cac trang thai cuoi KHONG thanh cong, xem PayoutApprovalState cua SDK chinh thuc. */
    private boolean isTerminalFailure(String state) {
        return "REJECTED".equalsIgnoreCase(state) || "CANCELLED".equalsIgnoreCase(state)
                || "FAILED".equalsIgnoreCase(state) || "PARTIAL_COMPLETED".equalsIgnoreCase(state);
    }

    /** PayOS xac nhan payout hoan tat thanh cong - PROCESSING -> COMPLETED, ghi dau WITHDRAW_SETTLED (khong doi balance). */
    private void markCompletedSafely(UUID requestId) {
        new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
            PaymentWithdrawRequest request = withdrawRequestRepository.findById(requestId).orElse(null);
            if (request == null || request.getStatus() != WithdrawRequestStatus.PROCESSING) {
                return;
            }
            Instant now = clock.instant();
            request.markCompleted(now);
            transactionRepository.save(PaymentWalletTransaction.withdrawSettled(UUID.randomUUID(),
                    request.getWalletId(), requestId, now));
        });
    }

    /** PayOS tu choi/huy payout - hoan lai balance (WITHDRAW_REVERSED) va danh dau FAILED. */
    private void reverseSafely(UUID requestId, UUID accountId, long amount, String payosState) {
        new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
            PaymentWithdrawRequest request = withdrawRequestRepository.findById(requestId).orElse(null);
            if (request == null || request.getStatus() != WithdrawRequestStatus.PROCESSING) {
                return;
            }
            PaymentWallet wallet = walletRepository.findByAccountIdForUpdate(accountId)
                    .orElseThrow(() -> new IllegalStateException(
                            "Vi " + accountId + " khong ton tai luc hoan lai rut tien."));
            Instant now = clock.instant();
            wallet.deposit(amount, now);
            transactionRepository.save(PaymentWalletTransaction.withdrawReversed(UUID.randomUUID(), wallet.getId(),
                    amount, requestId, now));
            request.markFailed("PayOS tu choi/huy payout: " + payosState, now);
        });
    }
}
