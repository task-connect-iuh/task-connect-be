package vn.taskconnect.payment.controller;

import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import vn.taskconnect.common.response.ApiResponse;
import vn.taskconnect.payment.api.PaymentFacade;
import vn.taskconnect.payment.api.dto.BankAccountSummary;
import vn.taskconnect.payment.api.dto.OverviewSummary;
import vn.taskconnect.payment.api.dto.WalletSummary;
import vn.taskconnect.payment.api.dto.WalletTransactionSummary;
import vn.taskconnect.payment.api.dto.WithdrawRequestSummary;
import vn.taskconnect.payment.dto.request.LinkBankAccountRequest;
import vn.taskconnect.security.jwt.AuthenticatedPrincipal;

/**
 * UC12/UC13 phia Tasker - xem vi, lich su giao dich, lien ket tai khoan ngan hang. Chi Tasker
 * dung ({@code hasRole('TASKER')}) - Poster khong co khai niem vi/rut tien trong mo hinh thanh
 * toan theo tung giao dich (xem Javadoc PaymentFacadeImpl).
 *
 * <p>Addendum (Checkpoint 9, quyet dinh nguoi dung - BREAKING CHANGE) - endpoint
 * {@code POST /withdrawals} (Checkpoint 7, rut tien tu do: Tasker tu chon so tien + tai khoan,
 * goi bat cu luc nao) DA XOA. Checkpoint 8 doi sang mo hinh he thong tu dong chi tra ngay khi
 * Poster xac nhan hoan tat (xem BookingFacadeImpl.payoutReleasedEarnings()), nen khong con can
 * Tasker tu "rut" nua - endpoint cu de lai se la 1 lo compliance (rut tien tu do, dung dinh
 * nghia vi dien tu). Thay bang {@code POST /withdrawals/{withdrawRequestId}/retry} - CHI cho
 * phep kich hoat lai DUNG 1 yeu cau da FAILED han (het 6 lan retry tu dong, xem PayoutRetryPolicy),
 * Tasker KHONG duoc chon lai so tien/tai khoan.
 *
 * <p>Addendum (2026-10-20, yeu cau nguoi dung) - them {@code GET /overview} tong hop tam giu/giai
 * ngan/vi cho trang Overview FE (CHI 1 endpoint thay vi goi rieng).
 */
@RestController
@RequestMapping("/api/v1/payment")
public class WalletController {

    private final PaymentFacade paymentFacade;

    public WalletController(PaymentFacade paymentFacade) {
        this.paymentFacade = paymentFacade;
    }

    /** So du vi hien tai cua chinh Tasker dang goi. */
    @GetMapping("/wallet")
    @PreAuthorize("hasRole('TASKER')")
    public ApiResponse<WalletSummary> getWallet(@AuthenticationPrincipal AuthenticatedPrincipal principal) {
        return ApiResponse.ok(paymentFacade.findWallet(principal.accountId()));
    }

    /** Lich su giao dich vi cua chinh Tasker dang goi, moi nhat truoc. */
    @GetMapping("/wallet/transactions")
    @PreAuthorize("hasRole('TASKER')")
    public ApiResponse<List<WalletTransactionSummary>> getWalletTransactions(
            @AuthenticationPrincipal AuthenticatedPrincipal principal) {
        return ApiResponse.ok(paymentFacade.listWalletTransactions(principal.accountId()));
    }

    /** Lien ket 1 tai khoan ngan hang moi - xem Javadoc PaymentFacade.linkBankAccount(). */
    @PostMapping("/bank-accounts")
    @PreAuthorize("hasRole('TASKER')")
    public ApiResponse<BankAccountSummary> linkBankAccount(@AuthenticationPrincipal AuthenticatedPrincipal principal,
            @Valid @RequestBody LinkBankAccountRequest request) {
        BankAccountSummary summary = paymentFacade.linkBankAccount(principal.accountId(), request.bankBin(),
                request.bankAccountNumber(), request.accountHolderName());
        return ApiResponse.ok(summary, "Liên kết tài khoản ngân hàng thành công.");
    }

    /** Danh sach tai khoan ngan hang da lien ket cua chinh Tasker dang goi. */
    @GetMapping("/bank-accounts")
    @PreAuthorize("hasRole('TASKER')")
    public ApiResponse<List<BankAccountSummary>> listBankAccounts(
            @AuthenticationPrincipal AuthenticatedPrincipal principal) {
        return ApiResponse.ok(paymentFacade.listBankAccounts(principal.accountId()));
    }

    /**
     * Lien ket tai khoan ngan hang nhan hoan tien cho Poster (module Complaint) - xem Javadoc
     * PaymentFacade.linkBankAccountForRefund(). Endpoint nay bi thieu khi dung facade method da
     * co san tu doan code BE cua chuc nang khieu nai (chi co method, chua co controller goi toi),
     * phat hien va vien khi dung FE man "Gui khieu nai" (man 02). Tach route rieng
     * "/bank-accounts/refund" (khac "/bank-accounts" cua Tasker) de khong doi dieu kien PreAuthorize
     * cua endpoint Tasker dang dung.
     */
    @PostMapping("/bank-accounts/refund")
    @PreAuthorize("hasRole('TASK_POSTER')")
    public ApiResponse<BankAccountSummary> linkBankAccountForRefund(@AuthenticationPrincipal AuthenticatedPrincipal principal,
            @Valid @RequestBody LinkBankAccountRequest request) {
        BankAccountSummary summary = paymentFacade.linkBankAccountForRefund(principal.accountId(), request.bankBin(),
                request.bankAccountNumber(), request.accountHolderName());
        return ApiResponse.ok(summary, "Liên kết tài khoản ngân hàng thành công.");
    }

    /** Danh sach tai khoan ngan hang da lien ket cua chinh Poster dang goi (nhan hoan tien khieu nai). */
    @GetMapping("/bank-accounts/refund")
    @PreAuthorize("hasRole('TASK_POSTER')")
    public ApiResponse<List<BankAccountSummary>> listBankAccountsForRefund(
            @AuthenticationPrincipal AuthenticatedPrincipal principal) {
        return ApiResponse.ok(paymentFacade.listBankAccounts(principal.accountId()));
    }

    /** Kich hoat lai DUNG 1 yeu cau chi tra da FAILED han - xem Javadoc class va PaymentFacade.retryFailedPayout(). */
    @PostMapping("/withdrawals/{withdrawRequestId}/retry")
    @PreAuthorize("hasRole('TASKER')")
    public ApiResponse<WithdrawRequestSummary> retryFailedPayout(
            @AuthenticationPrincipal AuthenticatedPrincipal principal, @PathVariable UUID withdrawRequestId) {
        WithdrawRequestSummary summary = paymentFacade.retryFailedPayout(principal.accountId(), withdrawRequestId);
        return ApiResponse.ok(summary, "Đã thử chi trả lại.");
    }

    /** Lich su yeu cau rut tien cua chinh Tasker dang goi, moi nhat truoc. */
    @GetMapping("/withdrawals")
    @PreAuthorize("hasRole('TASKER')")
    public ApiResponse<List<WithdrawRequestSummary>> listWithdrawals(
            @AuthenticationPrincipal AuthenticatedPrincipal principal) {
        return ApiResponse.ok(paymentFacade.listWithdrawals(principal.accountId()));
    }

    /**
     * Tong hop tam giu/giai ngan/vi cho trang Overview (yeu cau nguoi dung 2026-10-20) - tra ve
     * OverviewSummary chua 4 truong: heldAsPoster, releasedAsPoster, heldAsTasker, completedPayouts.
     * Dung chung cho ca Poster va Tasker (deu goi duoc) - vai tro nao thi chi lay truong lien quan
     * (Poster bo qua completedPayouts/heldAsTasker, Tasker bo qua heldAsPoster/releasedAsPoster).
     */
    @GetMapping("/overview")
    public ApiResponse<OverviewSummary> getOverview(@AuthenticationPrincipal AuthenticatedPrincipal principal) {
        UUID accountId = principal.accountId();
        long heldAsPoster = paymentFacade.sumHeldAmountAsPost(accountId);
        long releasedAsPoster = paymentFacade.sumReleasedAmountAsPoster(accountId);
        long heldAsTasker = paymentFacade.sumHeldAmountAsTasker(accountId);
        long completedPayouts = paymentFacade.sumCompletedPayouts(accountId);
        return ApiResponse.ok(new OverviewSummary(heldAsPoster, releasedAsPoster, heldAsTasker, completedPayouts));
    }
}
