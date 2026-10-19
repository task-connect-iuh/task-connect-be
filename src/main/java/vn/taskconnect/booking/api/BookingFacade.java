package vn.taskconnect.booking.api;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import vn.taskconnect.booking.api.dto.BookingEscrowSummary;
import vn.taskconnect.booking.api.dto.BookingSummary;

/**
 * Be mat cong khai duy nhat cua module Booking. Module khac chi duoc goi qua day, cam import
 * entity trong {@code booking.entity} hoac inject repository cua module Booking. Dot nay
 * ("booking-lite") chi du de UC11 co 1 booking row that - xem
 * TaskConnect_Chat_ImplementationSpec.md va docs/PROGRESS-CHAT-MODULE.md muc 0.2.
 * proposeReschedule()/acceptReschedule() them tu Round B6 (doi lich lam viec, UC16 muc 9).
 * getEscrowBreakdown()/topUpEscrow()/findByTaskId() them 2026-10-02 (UC11 chon phuong thuc thanh
 * toan + tinh nang chi phi phat sinh, quyet dinh nguoi dung) - Booking la noi duy nhat ghep
 * feeBaseAmount/paymentMethod cua chinh no voi heldAmount that cua Payment (goi qua
 * Booking -> Payment, dong bo), de Task khong can biet gi ve module Payment.
 */
public interface BookingFacade {

    /** Booking gan voi 1 application, rong neu application do chua duoc chon o UC11. */
    Optional<BookingSummary> findByApplicationId(UUID applicationId);

    /** Booking gan voi 1 task, rong neu task do chua tung duoc assign (UC11) - dung de Task tra winningApplicationId cho FE. */
    Optional<BookingSummary> findByTaskId(UUID taskId);

    /**
     * Booking theo chinh id cua no, rong neu khong ton tai (Checkpoint 11) - dung de Task ghep
     * ten viec vao so thu nhap Tasker tu bookingId tho ma Payment tra ve (PaymentFacade khong
     * duoc goi nguoc len Booking/Task nen khong tu ghep duoc, xem Javadoc
     * WithdrawRequestSummary.bookingId phia Payment).
     */
    Optional<BookingSummary> findById(UUID bookingId);

    /**
     * Tao 1 booking-lite ngay sau khi Poster chon xong 1 ung vien o UC11 VA giu tien thanh cong
     * qua PaymentFacade (xem BookingFacadeImpl) - luon CONFIRMED (GUARDRAIL 2 CLAUDE.md da thoa
     * man that su tu 2026-10-02, khac PENDING_ESCROW truoc day khi Payment chua ton tai). Chi
     * duoc goi tu TaskApplicationService.confirm(), khong co endpoint rieng nao khac tao booking.
     */
    BookingSummary createFromApplication(UUID applicationId, UUID taskId, UUID posterId, UUID taskerId,
            long feeBaseAmount, PaymentMethod paymentMethod, Instant initialScheduledAt);

    /**
     * Buoc 2 (moi) cua UC11 "Chon nguoi nay" - goi PayOS tao link thanh toan that cho booking
     * vua tao (con PENDING_ESCROW), tra ve checkoutUrl de FE hien QR/redirect Poster thanh toan.
     * Goi SAU khi createFromApplication() da commit (controller goi 2 buoc lien tiep, KHONG cung
     * 1 transaction - xem docs/PROGRESS-PAYMENT-MODULE.md ly do tach lam 2 buoc). An toan goi
     * lai (idempotent). Nem BOOKING_NOT_FOUND neu application chua tung co booking.
     */
    BookingSummary requestEscrowCheckoutLink(UUID applicationId);

    /**
     * Webhook PayOS xac nhan da giu tien thanh cong - PENDING_ESCROW -> CONFIRMED (addendum,
     * tich hop PayOS thuc). CHI duoc goi tu PaymentEscrowEventConsumer (module Task, dedupe qua
     * task_processed_messages truoc khi goi toi day) - khong co gate quyen o day (khong co
     * actingAccountId, nguon goi la he thong noi bo). Nem BOOKING_NOT_FOUND neu bookingId khong
     * ton tai.
     */
    BookingSummary confirmEscrowHeld(UUID bookingId);

    /**
     * Escrow het han thanh toan - PENDING_ESCROW -> CANCELLED (addendum, tich hop PayOS thuc).
     * Cung nguon goi/dedupe voi confirmEscrowHeld(). Nem BOOKING_NOT_FOUND neu bookingId khong
     * ton tai.
     */
    BookingSummary cancelEscrowFailed(UUID bookingId);

    /**
     * Lat cat day du tien cua 1 application de TaskExtraCostService gate/hien thi: feeBaseAmount
     * + paymentMethod cua Booking, ghep voi heldAmount/status that tu Payment. Rong neu
     * application do chua tung co booking (chua tung duoc chon o UC11).
     */
    Optional<BookingEscrowSummary> getEscrowBreakdown(UUID applicationId);

    /**
     * Buoc 1 (tich hop PayOS thuc) cua "Nap" chi phi phat sinh - tao (hoac tra lai, idempotent)
     * 1 phien PENDING cho dung phan chenh lech con thieu so voi targetHeldAmount, UY QUYEN cho
     * PaymentFacade.topUpToTarget(). CHUA goi PayOS (buoc 2 rieng, xem requestTopupCheckoutLink).
     * Nem BOOKING_NOT_FOUND neu application chua tung co booking.
     */
    BookingEscrowSummary topUpEscrow(UUID applicationId, long targetHeldAmount);

    /**
     * Buoc 2 cua "Nap" chi phi phat sinh - goi PayOsClient.createPaymentLink() NGOAI transaction
     * (KHONG @Transactional - khac requestEscrowCheckoutLink() o tren, tranh giu connection DB
     * trong luc goi PayOS vi day la method MOI, khong bi rang buoc tien le cu) cho phien PENDING
     * gan nhat (neu co) cua booking nay. Khong lam gi (khong nem loi) neu booking nay hien khong
     * co phien topup nao dang PENDING. Nem BOOKING_NOT_FOUND neu application chua tung co booking.
     */
    void requestTopupCheckoutLink(UUID applicationId);

    /**
     * Xac nhan co the de xuat doi lich cho booking cua application nay - CHI khi task dang
     * ASSIGNED (dac ta muc 9, Round B6). Khong ghi gi vao DB (gate thuan tuy doc) - gia tri de
     * xuat that su chi ton tai trong chat_messages.proposed_time cho toi khi duoc Dong y, xem
     * ChatService.createRescheduleProposal(). Nem BOOKING_NOT_FOUND neu application chua tung
     * duoc chon o UC11 (chua co booking), RESCHEDULE_NOT_ALLOWED neu task khong con ASSIGNED.
     */
    void proposeReschedule(UUID applicationId);

    /**
     * Ghi nhan 1 de xuat doi lich duoc Dong y - cap nhat booking_bookings.scheduled_at VA dong
     * bo sang task_tasks.scheduled_at qua TaskFacade.syncScheduledAt() (moi noi FE hien "gio dang
     * hen" deu doc tu Task), KHONG dung den escrow/phi (dac ta muc 9). Tra ve booking da cap nhat
     * de Chat dung trong SYSTEM message.
     */
    BookingSummary acceptReschedule(UUID applicationId, Instant proposedTime);

    /**
     * Tasker bam "Bat dau di chuyen" (2026-10-07, quyet dinh nguoi dung) - CONFIRMED -> MOVING.
     * Nem BOOKING_NOT_FOUND neu application chua tung duoc chon o UC11, FORBIDDEN neu
     * actingTaskerId khong phai tasker cua booking nay, INVALID_TRAVEL_STAGE neu booking khong
     * con dang CONFIRMED.
     */
    BookingSummary startMoving(UUID applicationId, UUID actingTaskerId);

    /**
     * Tasker bam "Toi da den noi" (2026-10-07) - MOVING -> ARRIVED. Cung bo gate voi
     * startMoving(), nem INVALID_TRAVEL_STAGE neu booking khong con dang MOVING.
     */
    BookingSummary markArrived(UUID applicationId, UUID actingTaskerId);

    /**
     * Tasker bam "Bat dau lam" (2026-10-07) - ARRIVED -> WORKING. Cung bo gate voi startMoving(),
     * nem INVALID_TRAVEL_STAGE neu booking khong con dang ARRIVED.
     */
    BookingSummary startWorking(UUID applicationId, UUID actingTaskerId);

    /**
     * Tasker gui vi tri hien tai (2026-10-07) - dung de Poster thay marker di chuyen qua
     * WebSocket (/topic/booking/{applicationId}/location, xem BookingLocationPublisher). Khong
     * rang buoc sub-stage cu the (Booking.updateLocation() chi chan khi da qua buoc nghiem thu).
     * Nem BOOKING_NOT_FOUND/FORBIDDEN cung quy tac voi cac method tren.
     */
    BookingSummary updateTaskerLocation(UUID applicationId, UUID actingTaskerId, BigDecimal lat, BigDecimal lng);

    /**
     * Tasker bam "Bao da xong" (2026-10-05, quyet dinh nguoi dung - vong doi hoan tat 2 buoc,
     * khong timeout; doi guard 2026-10-07) - WORKING -> AWAITING_CONFIRMATION. Nem
     * BOOKING_NOT_FOUND neu application chua tung duoc chon o UC11, FORBIDDEN neu actingTaskerId
     * khong phai tasker cua booking nay, BOOKING_NOT_CONFIRMED neu booking khong con dang WORKING
     * (chua di du 3 buoc di chuyen/lam, hoac da bao roi/da COMPLETED).
     */
    BookingSummary reportCompleted(UUID applicationId, UUID actingTaskerId);

    /**
     * Poster bam "Xac nhan hoan tat" (2026-10-05, quyet dinh nguoi dung) - AWAITING_CONFIRMATION
     * -> COMPLETED, dong thoi dong bo Task sang COMPLETED qua TaskFacade.completeTask() trong
     * cung transaction (khong de trang thai nua voi - GUARDRAIL 2 CLAUDE.md). Tu 2026-10-07
     * (quyet dinh nguoi dung) giai ngan THAT ngay trong cung transaction qua PaymentFacade.
     * release() - ket qua (platformFee/taskerNetAmount) nam trong BookingSummary tra ve, null
     * tren moi method khac. Nem BOOKING_NOT_FOUND neu application chua tung duoc chon o UC11,
     * FORBIDDEN neu actingPosterId khong phai poster cua booking nay,
     * BOOKING_NOT_AWAITING_CONFIRMATION neu Tasker chua bao hoan tat. Danh gia hai chieu van
     * ngoai pham vi - xem PostAssignmentFlow.tsx.
     *
     * <p>Addendum (quyet dinh nguoi dung 2026-10-15) - tham so approvedExtraTotal (tong cac batch
     * chi phi phat sinh da duyet, 0 neu khong co) CHI co y nghia voi FEE_ONLY_ESCROW (luong "tra
     * tien mat") - FULL_ESCROW bo qua tham so nay (da co heldAmount THAT tu Payment, da gom san
     * phan phat sinh neu Poster da "Nap" du). Nghia vu phi nen tang cho booking tien mat tinh tren
     * (feeBaseAmount + approvedExtraTotal), khong chi feeBaseAmount - xem
     * TaskApplicationService.confirmBookingCompletion() (noi doc approvedExtraTotal qua
     * TaskExtraCostService, Booking khong duoc doc nguoc module Task).
     *
     * <p>Addendum (bao cao nguoi dung) - FULL_ESCROW GIO CO doi chieu approvedExtraTotal: nem
     * EXTRA_COST_NOT_FULLY_PAID neu heldAmount THAT < feeBaseAmount + approvedExtraTotal (con
     * khoan phat sinh da duyet chua nap du tien) - chan truoc khi doi trang thai, tranh hoan tat
     * mot booking con no Tasker tien ma khong con cach nao doi lai (xem Javadoc
     * BookingFacadeImpl.confirmCompletion()).
     */
    BookingSummary confirmCompletion(UUID applicationId, UUID actingPosterId, long approvedExtraTotal);

    /**
     * Buoc 2 (Checkpoint 8, quyet dinh nguoi dung) cua "Xac nhan hoan tat" - goi PayOS payout
     * THAT NGAY cho Tasker, uy quyen PaymentFacade.payoutReleasedEarnings(). Goi SAU khi
     * confirmCompletion() da commit (controller goi 2 buoc lien tiep, KHONG cung 1 transaction -
     * cam goi API ben ngoai trong transaction dang mo). KHONG @Transactional. Idempotent theo
     * applicationId/bookingId - goi lai an toan. Nem BOOKING_NOT_FOUND neu application chua tung
     * duoc chon o UC11.
     */
    void payoutReleasedEarnings(UUID applicationId);

    /**
     * Dong Task gan voi application nay sau khi CA HAI ben da cong khai danh gia (UC15,
     * 2026-10-14, quyet dinh nguoi dung) - goi tu ReviewFacadeImpl.submit() ngay sau khi phat
     * hien danh gia cua ca hai ben vua duoc publish() cung luc. Booking dong vai tro cau noi vi
     * Review chi duoc phep goi Booking (xem 10-module-boundary.md), khong duoc goi thang Task -
     * cung tinh than voi confirmCompletion() goi taskFacade.completeTask(). Khong tu kiem tra
     * "da du 2 danh gia chua" o day - Review da tu dam bao dieu kien do truoc khi goi toi day.
     * Nem BOOKING_NOT_FOUND neu application chua tung co booking.
     */
    void closeTaskAfterReviews(UUID applicationId);
}
