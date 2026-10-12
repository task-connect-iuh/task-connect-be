package vn.taskconnect.payment.api;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import vn.taskconnect.payment.api.dto.BankAccountSummary;
import vn.taskconnect.payment.api.dto.EscrowHoldSummary;
import vn.taskconnect.payment.api.dto.EscrowTopupSummary;
import vn.taskconnect.payment.api.dto.WalletSummary;
import vn.taskconnect.payment.api.dto.WalletTransactionSummary;
import vn.taskconnect.payment.api.dto.WithdrawRequestSummary;

/**
 * Be mat cong khai duy nhat cua module Payment. Module khac chi duoc goi qua day, cam import
 * entity trong {@code payment.entity} hoac inject repository cua module Payment. Dot nay
 * ("escrow-lite", quyet dinh nguoi dung 2026-10-02) chi du de UC11 giu tien that (gia lap, chua
 * Sepay) - khong co giai ngan/hoan tien, xem Javadoc EscrowHoldStatus. Chi duoc goi tu module
 * Booking (Booking -> Payment, dong bo, da cho phep san trong 10-module-boundary.md) - khong
 * module nao khac duoc inject truc tiep PaymentFacade.
 */
public interface PaymentFacade {

    /**
     * Giu tien lan dau cho 1 booking vua tao - gia lap nap du holdAmount vao vi cua posterId
     * roi chuyen thang vao tam giu (2 dong so giao dich trong CUNG 1 transaction, xem
     * PaymentFacadeImpl). Vi duoc tao lazy neu posterId chua tung co vi. Chi duoc goi dung 1 lan
     * cho moi bookingId (UNIQUE(booking_id), xem V48) - goi lai se vi pham constraint.
     */
    EscrowHoldSummary holdInitial(UUID bookingId, UUID posterId, UUID taskerId, long holdAmount);

    /**
     * Buoc 2 (moi) cua giu tien lan dau - goi PayOS tao payment link that cho ban ghi PENDING da
     * co, gan checkoutUrl. An toan goi lai nhieu lan (idempotent) - da co checkoutUrl thi tra ve
     * nguyen, khong tao link moi. Nem BusinessException(PAY-404-ESCROW_NOT_FOUND) neu bookingId
     * khong ton tai, BusinessException(PAY-409-ESCROW_NOT_HELD) neu hold khong con PENDING,
     * BusinessException(PAY-503-PAYOS_UNAVAILABLE) neu goi PayOS that bai (ban ghi PENDING van
     * giu nguyen, goi lai duoc).
     */
    EscrowHoldSummary requestCheckoutLink(UUID bookingId);

    /** Doc ban ghi tam giu theo bookingId, rong neu booking do chua tung duoc giu tien. */
    Optional<EscrowHoldSummary> findEscrowSummary(UUID bookingId);

    /**
     * checkoutUrl cua phien topup chi phi phat sinh dang PENDING gan nhat cua booking nay, rong
     * neu khong co phien nao dang cho thanh toan (da PAID het, hoac chua tung "Nap") - dung de
     * GET lai hien thi QR sau khi load lai trang, cung tinh than voi EscrowHoldSummary.checkoutUrl.
     */
    Optional<String> findPendingTopupCheckoutUrl(UUID bookingId);

    /**
     * Buoc 1 (tich hop PayOS thuc) cua "Nap" chi phi phat sinh - tao (hoac tra lai, idempotent)
     * 1 phien PaymentEscrowTopup PENDING cho dung phan chenh lech con thieu so voi targetHeldAmount.
     * CHUA goi PayOS o day (buoc 2 rieng, xem requestTopupCheckoutLink - cung ly do tach voi
     * holdInitial/requestCheckoutLink: cam goi API ben ngoai trong transaction dang mo). held_amount
     * CHUA tang - chi tang that khi webhook PayOS xac nhan phien nay PAID. Rong neu
     * targetHeldAmount khong lon hon so dang giu hien tai (da du, khong tao phien moi - tranh nap
     * am/nap trung khi goi lai). Nem IllegalStateException neu bookingId chua tung duoc giu tien
     * lan dau (bat bien he thong, khong nen xay ra).
     */
    Optional<EscrowTopupSummary> topUpToTarget(UUID bookingId, long targetHeldAmount);

    /**
     * Buoc 2 cua "Nap" chi phi phat sinh - goi PayOsClient.createPaymentLink() NGOAI transaction
     * cho phien PENDING gan nhat (neu co) cua booking nay, gan checkoutUrl. An toan goi lai
     * nhieu lan (idempotent) - da co checkoutUrl thi tra ve nguyen. Rong neu booking nay hien
     * khong co phien topup nao dang PENDING. Nem BusinessException(PAY-503-PAYOS_UNAVAILABLE)
     * neu goi PayOS that bai (phien PENDING van giu nguyen, goi lai duoc).
     */
    Optional<EscrowTopupSummary> requestTopupCheckoutLink(UUID bookingId);

    /**
     * Giai ngan (2026-10-07, quyet dinh nguoi dung) - cong taskerNetAmount (gia lap) vao vi
     * Tasker cua booking nay, roi chuyen ban ghi tam giu sang RELEASED. taskerNetAmount da duoc
     * tinh san boi phia goi (BookingFacadeImpl, tru phi nen tang theo system_parameters) - method
     * nay KHONG tu tinh phi, chi thuc hien buoc tien. Nem BusinessException(PAY-404-ESCROW_NOT_FOUND)
     * neu booking chua tung duoc giu tien, BusinessException(PAY-409-ESCROW_NOT_HELD) neu da
     * giai ngan roi (goi lai lan 2).
     */
    EscrowHoldSummary release(UUID bookingId, long taskerNetAmount);

    /**
     * Hoan tien (moi) - dung khi huy 1 booking con dang CONFIRMED (truoc khi Tasker bam "Bat dau
     * di chuyen" - quy tac huy ngoai pham vi module Payment, Booking tu quyet dinh khi nao duoc
     * goi method nay). Cong lai TOAN BO heldAmount hien tai vao vi Poster (khong tru phi - khac
     * release(), huy truoc khi lam viec thi hoan du 100%), ghi 1 dong payment_wallet_transactions
     * loai ESCROW_REFUND, chuyen payment_escrow_holds.status sang REFUNDED. Nem
     * BusinessException(PAY-404-ESCROW_NOT_FOUND) neu booking chua tung duoc giu tien,
     * BusinessException(PAY-409-ESCROW_NOT_HELD) neu da giai ngan hoac hoan tien roi (goi lai lan 2).
     */
    EscrowHoldSummary refund(UUID bookingId);

    /**
     * So du vi hien tai cua 1 tai khoan (Checkpoint 7 - rut tien Tasker). Tra ve balance = 0 (KHONG
     * tao ban ghi moi) neu tai khoan chua tung co vi - method nay thuan doc, khong duoc co tac
     * dung phu tao du lieu.
     */
    WalletSummary findWallet(UUID accountId);

    /** Lich su giao dich vi cua 1 tai khoan, moi nhat truoc - rong neu chua tung co vi. */
    List<WalletTransactionSummary> listWalletTransactions(UUID accountId);

    /**
     * Lien ket 1 tai khoan ngan hang moi de rut tien (chi Tasker dung, Checkpoint 7). Xac thuc
     * NGAY accountHolderName nhap vao khop (khong phan biet hoa/thuong, khong phan biet dau)
     * voi fullNameOnId cua lan KYC VERIFIED gan nhat (qua UserFacade.findVerifiedIdentity()) -
     * khop thi luu VERIFIED, KHONG khop thi nem loi va KHONG luu gi ca (tranh ban ghi REJECTED
     * choan mai khoa UNIQUE(account_id, bank_bin, bank_account_number_hash), nguoi dung chi can
     * go lai dung ten va thu lai). Nem BusinessException(PAY-409-KYC_NOT_VERIFIED) neu tai khoan
     * chua tung co KYC VERIFIED, BusinessException(PAY-400-BANK_ACCOUNT_NAME_MISMATCH) neu ten
     * khong khop, BusinessException(PAY-409-BANK_ACCOUNT_ALREADY_LINKED) neu da lien ket dung so
     * tai khoan + ngan hang nay truoc do.
     */
    BankAccountSummary linkBankAccount(UUID accountId, String bankBin, String bankAccountNumber,
            String accountHolderName);

    /** Danh sach tai khoan ngan hang da lien ket cua 1 tai khoan, moi nhat truoc. */
    List<BankAccountSummary> listBankAccounts(UUID accountId);

    /**
     * Tao 1 yeu cau rut tien va goi PayOS payout API that (Checkpoint 7). Giu cho (tru balance)
     * NGAY trong 1 transaction DB truoc khi goi PayOS (cam goi API ben ngoai trong transaction
     * dang mo) - goi PayOS that bai thi hoan lai ngay trong 1 transaction NGAN rieng va nem lai
     * loi cho FE biet; goi thanh cong thi chuyen PROCESSING, cho
     * PaymentWithdrawReconciliationJob xac nhan hoan tat sau (PayOS khong tra ve ket qua cuoi
     * cung ngay trong response tao payout). idempotencyKey UNIQUE theo accountId - goi lai dung
     * key (double-click/mat mang) tra ve NGUYEN ket qua lan dau, khong tru tien lan 2. Nem
     * BusinessException(PAY-404-BANK_ACCOUNT_NOT_FOUND) neu bankAccountId khong ton tai hoac
     * khong thuoc ve accountId nay, BusinessException(PAY-409-BANK_ACCOUNT_NOT_VERIFIED) neu tai
     * khoan ngan hang do chua VERIFIED, BusinessException(PAY-402-INSUFFICIENT_BALANCE) neu
     * balance hien tai khong du, BusinessException(PAY-503-PAYOS_UNAVAILABLE) neu goi PayOS loi.
     */
    WithdrawRequestSummary requestWithdrawal(UUID accountId, UUID bankAccountId, long amount, String idempotencyKey);

    /** Danh sach yeu cau rut tien cua 1 tai khoan, moi nhat truoc. */
    List<WithdrawRequestSummary> listWithdrawals(UUID accountId);
}
