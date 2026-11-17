package vn.taskconnect.payment.api;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import vn.taskconnect.payment.api.dto.BankAccountSummary;
import vn.taskconnect.payment.api.dto.EscrowHoldSummary;
import vn.taskconnect.payment.api.dto.EscrowTopupSummary;
import vn.taskconnect.payment.api.dto.PaymentCheckoutLinkResult;
import vn.taskconnect.payment.api.dto.PendingEscrowEvent;
import vn.taskconnect.payment.api.dto.PlatformFeeObligationSummary;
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
     * Phien "Nap" chi phi phat sinh moi nhat cua booking nay (bat ke trang thai) da FAILED han
     * chua - dung de Task module tu revert lazy batch APPROVED lien quan ve EXPIRED khi doc lai
     * tong hop tien (xem TaskExtraCostService.buildSummary(), dong OPEN-QUESTIONS.md "Het han
     * thanh toan chi phi phat sinh"). False neu chua tung "Nap" lan nao, hoac lan gan nhat con
     * PENDING/da PAID (khong phai da het han).
     */
    boolean latestTopupExpired(UUID bookingId);

    /**
     * checkoutUrl cua phien topup chi phi phat sinh dang PENDING gan nhat cua booking nay, rong
     * neu khong co phien nao dang cho thanh toan (da PAID het, hoac chua tung "Nap") - dung de
     * GET lai hien thi QR sau khi load lai trang, cung tinh than voi EscrowHoldSummary.checkoutUrl.
     */
    Optional<String> findPendingTopupCheckoutUrl(UUID bookingId);

    /**
     * Han chot thanh toan cua phien topup dang PENDING gan nhat cua booking nay (bao cao nguoi
     * dung - FE khong hien dem nguoc cho man "Nap them" du backend da co han 15 phut, cung tham
     * so escrow_payment_timeout_minutes voi lan giu tien dau) - rong cung dieu kien voi
     * findPendingTopupCheckoutUrl.
     */
    Optional<Instant> findPendingTopupExpiresAt(UUID bookingId);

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
     * Hoan tien - dung khi huy 1 booking con dang CONFIRMED (truoc khi Tasker bam "Bat dau di
     * chuyen" - quy tac huy ngoai pham vi module Payment, Booking tu quyet dinh khi nao duoc goi
     * method nay). Hoan DU 100% heldAmount (khong tru phi - khac release()), CHI doi
     * payment_escrow_holds.status sang REFUNDED trong transaction nay - KHONG goi PayOS (cam goi
     * API ben ngoai trong transaction). Tien that chi thuc su ve tay Poster sau khi caller goi
     * tiep {@link #payoutEscrowRefund(UUID)} (buoc rieng, non-transactional). Nem
     * BusinessException(PAY-404-ESCROW_NOT_FOUND) neu booking chua tung duoc giu tien,
     * BusinessException(PAY-409-ESCROW_NOT_HELD) neu da giai ngan hoac hoan tien roi (goi lai lan 2).
     */
    EscrowHoldSummary refund(UUID bookingId);

    /**
     * Chi ho PayOS thuc hoan tien ve dung tai khoan ngan hang Poster da dung de thanh toan luc
     * tao escrow (payer_bank_bin/payer_account_number_enc capture luc markHeld()) - buoc TIEP
     * THEO cua refund(), goi SAU khi transaction cua refund() da commit (khong @Transactional -
     * co goi PayOsClient). Khong lam gi (no-op) neu hold chua REFUNDED hoac da co
     * refundPayosPayoutId roi (idempotent, an toan goi lai nhieu lan tu EscrowRefundPayoutJob).
     * Nem BusinessException(PAY-503-PAYOS_UNAVAILABLE) neu PayOS loi - caller (controller/job)
     * tu quyet dinh retry, khong duoc chan response chinh cua buoc huy booking.
     */
    void payoutEscrowRefund(UUID bookingId);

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

    /**
     * Lien ket tai khoan ngan hang nhan hoan tien cho Poster (module Complaint, luong khieu nai) -
     * KHAC {@link #linkBankAccount} ve dieu kien xac thuc: Poster khong bat buoc KYC day du (quyet
     * dinh nguoi dung "Poster chi so ten khop ho so, khong yeu cau KYC day du"), nen so sanh ten
     * (chuan hoa giong nhau) voi UserFacade.findProfile().fullName() thay vi VerifiedIdentitySummary.
     * Nem BusinessException(PAY-400-BANK_ACCOUNT_NAME_MISMATCH) neu ten khong khop,
     * BusinessException(PAY-409-BANK_ACCOUNT_ALREADY_LINKED) neu da lien ket dung so tai khoan +
     * ngan hang nay truoc do.
     */
    BankAccountSummary linkBankAccountForRefund(UUID posterId, String bankBin, String bankAccountNumber,
            String accountHolderName);

    /** Danh sach tai khoan ngan hang da lien ket cua 1 tai khoan, moi nhat truoc. */
    List<BankAccountSummary> listBankAccounts(UUID accountId);

    /**
     * Tasker chu dong kich hoat lai 1 yeu cau chi trai da FAILED HAN (het nguong 6 lan tu dong
     * cua PayoutRetryPolicy) - Checkpoint 9, thay the hoan toan {@code requestWithdrawal()} cu
     * (Checkpoint 7, DA XOA - xem ghi chu breaking change trong docs/PROGRESS-PAYMENT-MODULE.md).
     * KHAC BIET MAU CHOT: Tasker KHONG duoc tu chon so tien hay tai khoan ngan hang - luon dung
     * DUNG amount/bankAccountId cua chinh withdrawRequestId do, tranh tro thanh "rut tien tu do
     * theo y muon" (dinh nghia cot loi cua vi dien tu). Giu cho lai balance (tru lan 2) NGAY
     * trong 1 transaction truoc khi goi PayOS (cam goi API ben ngoai trong transaction dang mo).
     * Nem BusinessException(PAY-404-WITHDRAW_REQUEST_NOT_FOUND) neu withdrawRequestId khong ton
     * tai hoac khong thuoc ve accountId nay, BusinessException(PAY-409-WITHDRAW_REQUEST_NOT_FAILED)
     * neu yeu cau do khong con FAILED (dang PENDING/PROCESSING/da COMPLETED), BusinessException
     * (PAY-402-INSUFFICIENT_BALANCE) neu balance hien tai khong du (khong nen xay ra - balance da
     * hoan lai dung so nay luc FAILED han, tru khi balance bi tieu vao viec khac truoc do).
     */
    WithdrawRequestSummary retryFailedPayout(UUID accountId, UUID withdrawRequestId);

    /** Danh sach yeu cau rut tien cua 1 tai khoan, moi nhat truoc. */
    List<WithdrawRequestSummary> listWithdrawals(UUID accountId);

    /**
     * Co it nhat 1 tai khoan ngan hang VERIFIED khong (Checkpoint 8) - dung cho gate "Tasker
     * phai lien ket tai khoan ngan hang dung ten KYC truoc khi duoc nhan viec", goi tu 3 noi:
     * Task (TaskApplicationService.apply(), ung tuyen), Task (acceptInvite(), nhan loi moi truc
     * tiep - truoc 2026-11-16 la TaskerInviteService.accept() cua module Matching, da xoa),
     * Booking (BookingFacadeImpl.createFromApplication(), lop chan phong thu thu 2 ngay truoc khi
     * tao booking that su - bat loi 2 noi tren neu co sai sot).
     */
    boolean hasVerifiedBankAccount(UUID accountId);

    /**
     * Tu dong chi tra NGAY cho Tasker qua PayOS payout sau khi {@link #release} da chuyen hold
     * sang RELEASED (Checkpoint 8 - thay mo hinh "Tasker tu rut tien luc nao thich" bang "he
     * thong tu tra ngay khi Poster xac nhan hoan tat", de khong bao gio ton tai so du Tasker tu
     * quyet dinh giu/rut - tranh bi xem la vi dien tu). Goi SAU khi release() da commit (controller
     * goi 2 buoc lien tiep, KHONG cung 1 transaction - cam goi API ben ngoai trong transaction
     * dang mo, cung ly do voi holdInitial/requestCheckoutLink). Idempotent theo bookingId - goi
     * lai tra ve dung trang thai hien tai, khong goi PayOS/tao yeu cau lan 2. Nem
     * IllegalStateException neu release() chua tung duoc goi cho bookingId nay (bat bien he
     * thong).
     *
     * <p>Addendum (Checkpoint 9, quyet dinh nguoi dung ve lich retry cu the) - lan goi PayOS DAU
     * TIEN that bai (vd PayOS tam thoi khong kha dung) KHONG con nem BusinessException(PAY-503-
     * PAYOS_UNAVAILABLE) ngay nhu truoc nua: balance van GIU NGUYEN (chua hoan lai, dang "trong
     * qua trinh thu lai"), chuyen sang cho {@code PaymentPayoutRetryJob} tu dong thu lai theo
     * {@code PayoutRetryPolicy} (1/5/15/30/60 phut, toi da 6 lan ke ca lan nay). Chi khi het ca
     * 6 lan van loi moi thuc su hoan lai balance va chuyen FAILED han (Tasker tu kich hoat lai
     * qua {@link #retryFailedPayout}) - method nay vi vay KHONG CON nem BusinessException nao o
     * nhanh loi PayOS, chi tra ve WithdrawRequestSummary voi status PENDING + nextRetryAt.
     */
    WithdrawRequestSummary payoutReleasedEarnings(UUID bookingId);

    /**
     * Trang thai yeu cau chi tra tu dong gan voi 1 booking (tao boi {@link #release}) - rong neu
     * booking do chua tung duoc giai ngan (release() chua goi, hoac la FEE_ONLY_ESCROW khong co
     * buoc nay, xem Javadoc BookingFacadeImpl.payoutReleasedEarnings()). Dung de Booking/Task doc
     * xem payout THAT su da COMPLETED (PayOS xac nhan qua PaymentWithdrawReconciliationJob) hay
     * con PENDING/PROCESSING - xem Javadoc BookingFacade.isSettlementComplete().
     */
    Optional<WithdrawRequestSummary> findPayoutStatus(UUID bookingId);

    /**
     * Tao nghia vu nop phi nen tang cho 1 booking tra tien mat (PaymentMethod.FEE_ONLY_ESCROW,
     * quyet dinh nguoi dung 2026-10-15) - goi DUY NHAT tu BookingFacadeImpl.confirmCompletion()
     * ngay sau khi Poster "Xac nhan hoan tat", CUNG transaction (khong goi PayOS o day, xem
     * requestFeeObligationCheckoutLink). An toan goi lai (idempotent) - da co nghia vu cho
     * bookingId nay thi tra ve nguyen, khong tao them (UNIQUE(booking_id)). dueAt = luc tao + 3
     * ngay, co dinh.
     */
    PlatformFeeObligationSummary createFeeObligation(UUID bookingId, UUID taskerId, long amount);

    /**
     * Buoc 2 cua nop phi nen tang - goi PayOsClient.createPaymentLink() NGOAI transaction roi gan
     * checkoutUrl vao ban ghi da co (transaction RIENG, ngan). An toan goi lai nhieu lan - da co
     * checkoutUrl thi tra ve nguyen. Rong neu bookingId chua tung co nghia vu nao (vd booking nay
     * la FULL_ESCROW). Nem BusinessException(PAY-503-PAYOS_UNAVAILABLE) neu goi PayOS that bai.
     */
    Optional<PlatformFeeObligationSummary> requestFeeObligationCheckoutLink(UUID bookingId);

    /** Nghia vu nop phi nen tang cua 1 booking, rong neu booking do khong tra tien mat (khong tung tao nghia vu nao). */
    Optional<PlatformFeeObligationSummary> findFeeObligation(UUID bookingId);

    /**
     * Danh sach nghia vu phi nen tang CHUA tra (PENDING/OVERDUE) cua 1 Tasker, han gan nhat truoc -
     * dung cho banner nhac no o FE (TaskerOverview/TaskerJobsPage, quyet dinh nguoi dung
     * 2026-10-15) de Tasker thay ngay ca khi khong mo dung trang chi tiet cong viec lien quan.
     */
    List<PlatformFeeObligationSummary> findUnpaidFeeObligations(UUID taskerId);

    /**
     * Tasker nay co nghia vu phi nen tang nao dang OVERDUE khong - dung cho gate
     * TaskApplicationService.apply() chan ung tuyen viec moi cho den khi tra xong (quyet dinh
     * nguoi dung 2026-10-15).
     */
    boolean hasOverdueFeeObligation(UUID taskerId);

    /**
     * Tasker nay co nghia vu hoan tien khieu nai nao dang OVERDUE khong (uy quyen
     * ComplaintFacade.hasOverdueRefundObligation(), giu dung convention "cac check nghiep vu
     * thanh toan deu qua PaymentFacade") - dung cho gate TaskApplicationService.apply()/
     * acceptInvite(), cung tinh than voi hasOverdueFeeObligation().
     */
    boolean hasOverdueRefundObligation(UUID taskerId);

    /**
     * Doc toi da {@code limit} dong outbox (payment_outbox_messages) chua xu ly, cu nhat truoc -
     * thay the RabbitMQ (quyet dinh nguoi dung 2026-10-15, bo ha tang broker khong can thiet cho
     * modular monolith chay 1 tien trinh). CHI module Task duoc goi (thay cho
     * PaymentEscrowEventConsumer cu) - doc dinh ky qua @Scheduled roi tu xu ly PaymentHeld/
     * PaymentFailed TRUC TIEP trong cung process, cung co che dedupe (task_processed_messages)
     * nhu truoc, chi khac la "keo" (poll) thay vi "day" (push qua broker).
     */
    List<PendingEscrowEvent> pollUnpublishedEscrowEvents(int limit);

    /**
     * Danh dau 1 su kien outbox da xu ly xong THANH CONG (gan published_at) - CHI goi SAU KHI
     * nghiep vu phia Task da chay xong khong loi. Khong duoc goi neu xu ly that bai - de lan quet
     * sau (2 giay) tu dong thu lai dung dong nay, khong mat.
     */
    void markEscrowEventProcessed(UUID eventId);

    /**
     * Ghi nhan 1 lan thu xu ly su kien outbox THAT BAI (quyet dinh nguoi dung 2026-10-15, khoi
     * phuc lai gioi han "toi da 6 lan roi bo cuoc" cua ban RabbitMQ cu - RetryInterceptorBuilder +
     * Dead Letter Queue, da mat khi bo broker). Payment TU QUYET DINH nguong bo cuoc (xem
     * OutboxPublisher.MAX_ATTEMPTS) - Task chi bao "lan nay loi" + thong diep loi, khong tu quyet
     * dinh policy. Qua nguong thi su kien bi loai khoi pollUnpublishedEscrowEvents() tu lan quet
     * sau - tuong duong "roi vao DLQ", nguoi kiem tra tu truy van truc tiep bang
     * (vd {@code WHERE failed_at IS NOT NULL}), khong co hang doi rieng nao khac.
     */
    void recordEscrowEventFailure(UUID eventId, String errorMessage);

    /**
     * Tong held_amount dang giu (HELD) cua tat ca booking ma accountId nay la poster (trang
     * Overview Poster - the "Tien dang tam giu"). KHONG tinh PENDING/RELEASED/REFUNDED/FAILED.
     */
    long sumHeldAmountAsPost(UUID posterId);

    /**
     * Tong held_amount da giai ngan (RELEASED) cua tat ca booking ma accountId nay la poster
     * (trang Overview Poster - the "Da giai ngan"). KHONG tinh HELD/REFUNDED.
     */
    long sumReleasedAmountAsPoster(UUID posterId);

    /**
     * Tong held_amount dang giu (HELD) cua tat ca booking ma accountId nay la tasker (trang
     * Overview Tasker - the "Dang tam giu cho ban"). KHONG tinh PENDING/RELEASED/REFUNDED/FAILED.
     * Tra ve SO SAU PHI nen tang (held - phi lam tron xuong, tung hold) - khac sumHeldAmountAsPost()
     * la 100% so tien Poster da nap.
     */
    long sumHeldAmountAsTasker(UUID taskerId);

    /**
     * Tong tien da duoc chi tra thanh cong (COMPLETED) cho tasker nay - dung cho trang Overview
     * Tasker, the "Tong thu nhap". Tinh tu payment_withdraw_requests.amount voi status = COMPLETED
     * (tien da duoc chuyen ve ngan hang that su, khong con trong vi).
     */
    long sumCompletedPayouts(UUID taskerId);

    /**
     * Tao 1 payment-request PayOS GENERIC (khong gan truoc voi escrow/topup/fee obligation nao
     * co san trong module Payment) - dung boi ComplaintFacadeImpl.requestRefundCheckoutLink() de
     * Tasker tra nghia vu hoan tien khieu nai (RefundObligation la entity cua module Complaint,
     * khong duoc phep goi PayOsClient truc tiep - xem 10-module-boundary.md). Goi PayOS NGAY (KHONG
     * @Transactional, cam goi API ben ngoai trong transaction dang mo) - caller tu luu lai ket qua
     * (orderCode/checkoutUrl) vao entity cua chinh minh SAU khi method nay tra ve. Nem
     * BusinessException(PAY-503-PAYOS_UNAVAILABLE) neu goi PayOS that bai.
     */
    PaymentCheckoutLinkResult createGenericCheckoutLink(long amount, String description, String cancelUrl,
            String returnUrl);

    /**
     * Chi tra 1 lan qua PayOS payout toi 1 tai khoan ngan hang DA lien ket VA DA VERIFIED, khong
     * gioi han chu tai khoan la Tasker - dung boi ComplaintFacadeImpl (RefundPayoutJob) de chi ho
     * Poster so tien hoan tien, vi viec giai ma so tai khoan (AesEncryptionService) BAT BUOC nam
     * trong module Payment (xem Javadoc PaymentFacadeImpl.attemptPayout()). Nem
     * BusinessException(PAY-404-BANK_ACCOUNT_NOT_FOUND) neu bankAccountId khong ton tai hoac
     * khong thuoc ve ownerAccountId, BusinessException(PAY-409-BANK_ACCOUNT_NOT_VERIFIED) neu tai
     * khoan chua VERIFIED, BusinessException(PAY-503-PAYOS_UNAVAILABLE) neu goi PayOS that bai -
     * caller (RefundPayoutJob) tu quyet dinh thu lai o lan quet sau, method nay KHONG tu giu trang
     * thai retry nao.
     *
     * @return payosPayoutId de caller tu luu lai
     */
    String payoutToBankAccount(UUID bankAccountId, UUID ownerAccountId, long amount, String description,
            String idempotencyKey);

    /**
     * Doi soat 1 link thanh toan PayOS da tao qua {@link #createGenericCheckoutLink} - dung boi
     * RefundObligationExpiryJob (module Complaint) TRUOC khi danh dau qua han, cung nguyen tac voi
     * PlatformFeeObligationExpiryJob (xem Javadoc class do): tranh danh OVERDUE oan 1 nghia vu that
     * su da tra nhung webhook den tre/bi mat. PayOsClient la ha tang rieng cua module Payment nen
     * caller khong duoc tu goi truc tiep. Rong neu goi PayOS khong thanh cong (loi tam thoi, giu
     * nguyen trang thai cho lan quet sau) hoac payosOrderCode khong hop le; {@code true} neu PayOS
     * xac nhan status "PAID", {@code false} neu PayOS xac nhan chua thanh toan.
     */
    Optional<Boolean> isGenericCheckoutLinkPaid(String payosOrderCode);
}
