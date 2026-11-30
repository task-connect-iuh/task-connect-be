package vn.taskconnect.complaint.api;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import vn.taskconnect.complaint.api.dto.ComplaintMessageSummary;
import vn.taskconnect.complaint.api.dto.ComplaintSummary;
import vn.taskconnect.complaint.api.dto.RefundObligationSummary;

/**
 * Be mat cong khai duy nhat cua module Complaint. Module khac chi duoc goi qua day, cam import
 * entity trong {@code complaint.entity} hoac inject repository cua module Complaint. Phuc vu
 * luong Poster khieu nai 1 booking da COMPLETED (toi da 72h sau nghiem thu) -> thuong luong 48h
 * voi Tasker -> khong thong nhat thi Admin phan xu (SLA 24h) -> ket luan -> neu co hoan tien,
 * Tasker tra 92% qua PayOS trong 3 ngay, TaskConnect tu bu 8%, he thong chi ho ve tai khoan Poster.
 * {@code hasOverdueRefundObligation} duoc PaymentFacade goi lai (khong goi truc tiep tu
 * Task/Matching) de giu dung convention "cac check nghiep vu thanh toan deu qua PaymentFacade".
 */
public interface ComplaintFacade {

    /**
     * Poster mo 1 khieu nai moi cho 1 booking da COMPLETED. Nem BusinessException(CPL-409-
     * CPL_BOOKING_NOT_COMPLETED) neu booking chua COMPLETED, BusinessException(CPL-409-
     * CPL_WINDOW_EXPIRED) neu qua 72h tu luc nghiem thu (AdminFacade.getComplaintWindowHours()),
     * BusinessException(CPL-409-CPL_ALREADY_EXISTS) neu booking nay da tung co khieu nai
     * (UNIQUE(booking_id), khong phan biet status - khong cho mo lai sau khi WITHDRAWN).
     * refundBankAccountId phai thuoc ve posterId va da duoc xac minh ten khop ho so (xem
     * PaymentFacade.linkBankAccount) - nem BusinessException(CPL-400-CPL_BANK_ACCOUNT_NOT_OWNED)
     * neu khong khop.
     */
    ComplaintSummary fileComplaint(UUID posterId, UUID bookingId, ComplaintReason reason, String description,
            ComplaintOutcome requestedOutcome, Long requestedAmount, UUID refundBankAccountId);

    /** Khieu nai cua 1 booking, rong neu booking do chua tung co khieu nai nao. */
    Optional<ComplaintSummary> findComplaintByBooking(UUID bookingId);

    /** Danh sach khieu nai Poster nay da mo, moi nhat truoc. */
    List<ComplaintSummary> listForPoster(UUID posterId);

    /** Danh sach khieu nai lien quan den Tasker nay, moi nhat truoc. */
    List<ComplaintSummary> listForTasker(UUID taskerId);

    /**
     * Danh sach khieu nai theo 1 hoac nhieu trang thai, co phan trang - dung cho man quan ly
     * khieu nai cua Admin. Nhieu trang thai dung cho tab gop (vd "Ket luan" = AGREED + RESOLVED +
     * REJECTED + WITHDRAWN). reason truyen null neu khong loc theo ly do.
     */
    Page<ComplaintSummary> listForAdmin(List<ComplaintStatus> statuses, ComplaintReason reason, Pageable pageable);

    /**
     * So khieu nai (bat ke trang thai) ma tai khoan nay tung lien quan, du voi vai tro Poster hay
     * Tasker - dung de Admin xem "lich su khieu nai truoc do" cua 2 ben trong man phan xu.
     */
    long countComplaintsInvolving(UUID accountId);

    /** Tong so khieu nai trong he thong, bat ke trang thai - dung cho the stat "Tong so khieu nai". */
    long countAllComplaints();

    /**
     * Tai khoan nay co duoc xem/nhan thong bao thoi gian thuc cua khieu nai do khong - Poster/
     * Tasker cua chinh khieu nai do, hoac bat ky ai mang vai tro ADMIN. Dung de
     * StompAuthChannelInterceptor (ha tang WebSocket chung) xet quyen SUBSCRIBE
     * "/topic/complaints/{id}" va "/topic/complaints/{id}/status" - tra false (khong nem loi) neu
     * complaintId khong ton tai.
     */
    boolean isParticipantOrAdmin(UUID complaintId, UUID accountId);

    /**
     * So khieu nai dang o 1 trong cac trang thai da cho - dung cho cac the stat theo nhom tren
     * hang doi cua Admin (vd rieng NEGOTIATING, rieng ARBITRATION, hoac gop 4 trang thai ket luan).
     */
    long countComplaintsByStatuses(List<ComplaintStatus> statuses);

    /**
     * So khieu nai cua 1 Poster dang mo (NEGOTIATING hoac ARBITRATION, chua co ket luan cuoi) -
     * dung cho "Khieu nai mo" cua PosterPerformance.openComplaintsCount (2026-11-28, the UY TIN
     * CHI TRA). Goi tu ReputationController (khong goi tu module Booking, tranh circular bean
     * dependency - xem Javadoc PosterPerformance.openComplaintsCount).
     */
    long countOpenComplaintsForPoster(UUID posterId);

    /**
     * Tong so khieu nai TUNG MO (bat ke trang thai/ket luan) cho cac booking Tasker nay da lam -
     * dung cho TaskerPerformance.completionRatePercent (2026-11-28, doi dinh nghia tu "% hoan tat"
     * sang "% hoan thanh thanh cong" vi Tasker khong con duong nao tu huy booking nen mau so cu
     * luon = tu so, vo nghia). Goi tu ReputationController (khong goi tu module Booking, tranh
     * circular bean dependency - xem Javadoc TaskerPerformance.completionRatePercent).
     */
    long countComplaintsAgainstTasker(UUID taskerId);

    /**
     * Tong con lai Tasker phai tra cho toan bo nghia vu hoan tien dang PENDING_PAYMENT/OVERDUE
     * (chua tru phan da tra) - dung cho stat tile "khoan hoan cho Tasker tra" tren hang doi
     * khieu nai cua Admin.
     */
    long sumPendingRefundObligationAmount();

    /**
     * Poster rut khieu nai. Nem BusinessException(CPL-404-CPL_NOT_FOUND) neu khong ton tai,
     * BusinessException(CPL-403-CPL_NOT_PARTICIPANT) neu requestingUserId khong phai Poster cua
     * khieu nai nay, BusinessException(CPL-409-CPL_CANNOT_WITHDRAW) neu khong con NEGOTIATING/
     * ARBITRATION (da AGREED/RESOLVED/REJECTED/WITHDRAWN roi).
     */
    void withdraw(UUID complaintId, UUID requestingUserId);

    /**
     * Poster thay doi tai khoan ngan hang nhan hoan tien cua 1 khieu nai con mo. Nem
     * BusinessException(CPL-404-CPL_NOT_FOUND) neu khong ton tai, BusinessException(CPL-403-
     * CPL_NOT_PARTICIPANT) neu requestingUserId khong phai Poster cua khieu nai nay,
     * BusinessException(CPL-409-...) neu khieu nai khong con NEGOTIATING/ARBITRATION (da AGREED/
     * RESOLVED/REJECTED/WITHDRAWN), BusinessException(CPL-400-CPL_BANK_ACCOUNT_NOT_OWNED) neu tai
     * khoan khong thuoc ve Poster, BusinessException(CPL-400-CPL_BANK_ACCOUNT_NOT_VERIFIED) neu
     * tai khoan chua xac minh.
     */
    ComplaintSummary updateRefundBankAccount(UUID complaintId, UUID requestingUserId, UUID bankAccountId);

    /**
     * Gui 1 tin nhan van ban tu do vao luong thuong luong/phan xu (Poster/Tasker/Admin).
     * attachmentFileUrls toi da 8 tep TONG CONG cho ca khieu nai (kiem tong qua cac message, nem
     * BusinessException(CPL-400-CPL_MAX_ATTACHMENTS_EXCEEDED) neu vuot). Nem BusinessException
     * (CPL-404-CPL_NOT_FOUND) neu khong ton tai, BusinessException(CPL-403-CPL_NOT_PARTICIPANT)
     * neu senderId khong lien quan (khong phai Poster/Tasker/Admin).
     */
    ComplaintMessageSummary sendMessage(UUID complaintId, UUID senderId, String body, List<String> attachmentFileUrls);

    /**
     * Poster/Tasker gui de xuat so tien hoan, HOAC de xuat "lam lai, khong hoan tien"
     * (isRedoOffer=true, 2026-11-09) - khi do amount bi bo qua (ep 0), reworkItems la danh sach
     * hang muc can lam lai, bat buoc khong rong (nem BusinessException(CPL-400-
     * CPL_REWORK_ITEMS_REQUIRED) neu rong). Neu nguoi nay dang co 1 de xuat PENDING truoc do,
     * tu dong chuyen de xuat cu sang SUPERSEDED. Nem BusinessException(CPL-404-CPL_NOT_FOUND) neu
     * khong ton tai, BusinessException(CPL-403-CPL_NOT_PARTICIPANT) neu senderId khong phai
     * Poster/Tasker cua khieu nai nay (Admin khong duoc de xuat - BusinessException(CPL-403-
     * CPL_ADMIN_CANNOT_PROPOSE)), BusinessException(CPL-409-...) neu khieu nai khong con NEGOTIATING.
     */
    ComplaintMessageSummary sendProposal(UUID complaintId, UUID senderId, long amount, String note,
            boolean isRedoOffer, List<String> reworkItems);

    /**
     * Ben kia (khong phai nguoi gui) chap nhan 1 de xuat - chuyen Complaint sang AGREED, tao
     * RefundObligation neu amount > 0, HOAC (2026-11-09) neu de xuat la isRedoOffer thi goi
     * BookingFacade.startRework() thay vi tao RefundObligation (khong thu phi/hoan tien gi).
     * Nem BusinessException(CPL-404-CPL_NOT_FOUND) neu khong ton tai,
     * BusinessException(CPL-409-CPL_PROPOSAL_NOT_PENDING) neu de xuat khong con PENDING,
     * BusinessException(CPL-403-CPL_CANNOT_ACCEPT_OWN_PROPOSAL) neu userId chinh la nguoi gui,
     * BusinessException(CPL-409-CPL_REWORK_NOT_ALLOWED) neu la de xuat redo nhung booking da dung
     * het luot lam lai.
     */
    ComplaintSummary acceptProposal(UUID complaintId, UUID messageId, UUID userId);

    /**
     * Tasker nop ket qua lam lai vao thread khieu nai (2026-11-09) - tao 1 ComplaintMessage
     * (MESSAGE, co dinh kem checkedItems/note/anh) + 1 system message, de Poster thay ngay. Goi tu
     * TaskApplicationService NGAY SAU BookingFacade.submitRework() thanh cong (2 buoc tach rieng,
     * tranh circular bean dependency giua Booking va Complaint - xem Javadoc
     * BookingFacade.submitRework()). Nem BusinessException(CPL-404-CPL_NOT_FOUND) neu booking nay
     * chua tung co khieu nai nao (khong nen xay ra - chi goi duoc tu luong rework, luon gan voi 1
     * khieu nai da REQUIRE_REDO/redo-offer).
     */
    ComplaintMessageSummary recordReworkSubmission(UUID bookingId, UUID taskerId, List<String> checkedItems,
            String note, List<String> attachmentFileUrls);

    /**
     * Poster tu choi ket qua lam lai (chua dat yeu cau, 2026-11-09) - mo lai CHINH khieu nai nay
     * (khong tao moi) sang ARBITRATION vong 2. Goi tu TaskApplicationService (bookingId, KHONG
     * phai complaintId - noi goi chi biet booking). Nem BusinessException(CPL-404-CPL_NOT_FOUND)
     * neu booking nay chua tung co khieu nai nao, BusinessException(CPL-409-
     * CPL_REWORK_NOT_ALLOWED) neu khieu nai da tung mo lai 1 lan roi (cap 1 lan/khieu nai).
     */
    ComplaintSummary reopenAfterRework(UUID bookingId, String reworkFailReason);

    /**
     * Tasker khong nop gi truoc han lam lai, VA requestedAmount cua khieu nai nay > 0 - tu dong
     * tao RefundObligation (KHONG qua Admin, quyet dinh nguoi dung 2026-11-09). Goi tu
     * BookingReworkDeadlineExpiryJob SAU khi job da goi BookingFacade.failRework().
     */
    void autoRefundOnReworkMissed(UUID complaintId);

    /**
     * Tasker khong nop gi truoc han lam lai, VA requestedAmount cua khieu nai nay == null/0 -
     * KHONG tu dong, bat buoc mo lai khieu nai sang ARBITRATION vong 2 de Admin tu quyet (quyet
     * dinh nguoi dung 2026-11-09, moi nhat - khac voi nhanh co requestedAmount > 0 o tren). Goi tu
     * BookingReworkDeadlineExpiryJob - Booking VAN giu IN_REWORK cho toi khi Admin ket luan (xem
     * BookingFacade.closeReworkAfterArbitration()).
     */
    void escalateReworkMissedToArbitration(UUID complaintId);

    /**
     * Ben kia tu choi 1 de xuat. Nem cac loi tuong tu {@link #acceptProposal}, tru khong co loi
     * CPL_CANNOT_ACCEPT_OWN_PROPOSAL (Admin khong gui de xuat nen khong can chan tu choi).
     */
    void rejectProposal(UUID complaintId, UUID messageId, UUID userId);

    /**
     * Toan bo luong tin nhan cua 1 khieu nai, cu truoc moi sau (de hien thi thread). viewerId dung
     * de loc tin nhan EVIDENCE_REQUEST danh dau "rieng tu" - chi Admin va nguoi bi
     * evidenceRequestTargetUserId nhac den moi thay, ben con lai khong thay tin nhan do.
     */
    List<ComplaintMessageSummary> listMessages(UUID complaintId, UUID viewerId);

    /**
     * Poster/Tasker chu dong "Moi Admin phan xu ngay" (khong can cho het 48h). Nem BusinessException
     * (CPL-404-CPL_NOT_FOUND) neu khong ton tai, BusinessException(CPL-403-CPL_NOT_PARTICIPANT)
     * neu requestingUserId khong lien quan, BusinessException(CPL-409-...) neu khong con NEGOTIATING.
     */
    ComplaintSummary requestArbitration(UUID complaintId, UUID requestingUserId);

    /**
     * Het han thuong luong tu dong chuyen sang phan xu - CHI goi tu ComplaintNegotiationExpiryJob,
     * khong qua controller.
     */
    void escalateToArbitration(UUID complaintId);

    /**
     * Admin yeu cau 1 ben bo sung bang chung trong luc ARBITRATION. Nem BusinessException(CPL-404-
     * CPL_NOT_FOUND) neu khong ton tai, BusinessException(CPL-409-CPL_NOT_IN_ARBITRATION) neu
     * khong dang ARBITRATION.
     */
    ComplaintMessageSummary sendEvidenceRequest(UUID complaintId, UUID adminId, UUID targetUserId, String body,
            Instant dueAt, boolean isPrivate);

    /**
     * Admin ket luan khieu nai dang ARBITRATION - RESOLVED (verdictType=REFUND_POSTER, tao
     * RefundObligation neu refundAmount > 0) hoac REJECTED. sanctionDays > 0 thi set
     * {@code sanctionedUntil = now + sanctionDays} cho Tasker (khoa nhan viec moi). Nem
     * BusinessException(CPL-404-CPL_NOT_FOUND) neu khong ton tai, BusinessException(CPL-409-
     * CPL_NOT_IN_ARBITRATION) neu khong dang ARBITRATION, BusinessException(CPL-400-
     * CPL_VERDICT_AMOUNT_INVALID) neu REFUND_POSTER ma refundAmount am hoac vuot requestedAmount/
     * gia tri booking, BusinessException(CPL-400-CPL_VERDICT_REASON_REQUIRED) neu reason trong,
     * BusinessException(CPL-400-CPL_SANCTION_DAYS_INVALID) neu sanctionDays am.
     *
     * <p>Addendum (2026-11-09) - them VerdictType.REQUIRE_REDO: cung di RESOLVED nhu REFUND_POSTER
     * (chi REJECT_COMPLAINT moi di REJECTED), KHONG tao RefundObligation, goi
     * BookingFacade.startRework(bookingId, reworkDeadlineDays) sau khi luu verdict - bat buoc
     * reworkDeadlineDays/reworkItems khong rong (BusinessException(CPL-400-
     * CPL_REWORK_ITEMS_REQUIRED)), va khieu nai CHUA tung mo lai 1 lan nao (BusinessException(
     * CPL-409-CPL_REWORK_NOT_ALLOWED) - lop chan cuoi, UI phai tu an option nay). Neu khieu nai
     * nay dang la vong phan xu thu 2 (complaint.isReopened()) va verdict la REFUND_POSTER/
     * REJECT_COMPLAINT, goi them BookingFacade.closeReworkAfterArbitration(bookingId) de dong
     * booking dang IN_REWORK lai.
     */
    ComplaintSummary giveVerdict(UUID complaintId, UUID adminId, VerdictType verdictType, Long refundAmount,
            String reason, Integer sanctionDays, Integer reworkDeadlineDays, List<String> reworkItems);

    /**
     * Buoc 2 (Tasker tra tien) cua RefundObligation da tao - goi PayOsClient.createPaymentLink()
     * NGOAI transaction roi gan checkoutUrl. An toan goi lai nhieu lan - da co checkoutUrl thi tra
     * ve nguyen. Nem BusinessException(CPL-404-CPL_REFUND_OBLIGATION_NOT_FOUND) neu khieu nai nay
     * chua co nghia vu hoan tien nao, BusinessException(CPL-403-CPL_NOT_PARTICIPANT) neu taskerId
     * khong phai Tasker cua khieu nai nay.
     */
    RefundObligationSummary requestRefundCheckoutLink(UUID complaintId, UUID taskerId);

    /** Nghia vu hoan tien cua 1 khieu nai, rong neu khieu nai do chua AGREED/RESOLVED voi so tien hoan > 0. */
    Optional<RefundObligationSummary> findRefundObligation(UUID complaintId);

    /**
     * Tasker nay co nghia vu hoan tien nao dang OVERDUE khong - dung cho gate
     * PaymentFacade.hasOverdueRefundObligation() (Task.apply()/Matching.accept() goi qua
     * PaymentFacade, khong goi truc tiep module nay).
     */
    boolean hasOverdueRefundObligation(UUID taskerId);

    /**
     * Tru dan payoutAmount vao cac nghia vu hoan tien dang OVERDUE cua Tasker nay (cu nhat
     * truoc, UNIQUE theo dueAt) - goi tu PaymentFacadeImpl.payoutReleasedEarnings() TRUOC khi
     * goi PayOS chi tra cho Tasker (xem Javadoc PaymentFacade.payoutReleasedEarnings()). Tru het
     * 1 obligation (paidAmount == taskerPaymentAmount) thi tu markPaid (RefundPayoutJob se chi
     * ho Poster tu obligation do, nguon tien khac checkout cua Tasker nhung cung co che). Tra ve
     * phan con lai cua payoutAmount SAU khi da tru het no (>= 0) - phan nay moi la so tien Tasker
     * thuc nhan.
     */
    long applyPayoutTowardRefundDebt(UUID taskerId, long payoutAmount);

    /**
     * Nghia vu hoan tien theo payosOrderCode - CHI dung tu PaymentWebhookService (nhanh xu ly thu
     * 4, sau hold/topup/fee obligation) de khop 1 webhook thu ho PayOS voi dung 1
     * RefundObligation, vi UNIQUE(payos_order_code) nam tren bang cua module Complaint nen
     * PaymentWebhookService khong duoc phep tu truy van truc tiep.
     */
    Optional<RefundObligationSummary> findRefundObligationByPayosOrderCode(String payosOrderCode);

    /**
     * Webhook xac nhan Tasker da tra du qua PayOS - PENDING_PAYMENT/OVERDUE -> PAID. CHI goi tu
     * PaymentWebhookService SAU KHI da xac thuc chu ky/dedupe (xem Javadoc class do). Nem
     * BusinessException(CPL-404-CPL_REFUND_OBLIGATION_NOT_FOUND) neu refundObligationId khong
     * ton tai.
     */
    void markRefundObligationPaid(UUID refundObligationId, long webhookAmount);
}
