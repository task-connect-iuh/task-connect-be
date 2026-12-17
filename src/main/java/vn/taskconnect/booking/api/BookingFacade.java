package vn.taskconnect.booking.api;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import vn.taskconnect.booking.api.dto.BookingEscrowSummary;
import vn.taskconnect.booking.api.dto.BookingRevenuePoint;
import vn.taskconnect.booking.api.dto.BookingSummary;
import vn.taskconnect.booking.api.dto.PosterPerformance;
import vn.taskconnect.booking.api.dto.TaskerPerformance;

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

    /**
     * Booking HIEN HANH cua 1 application, rong neu application do chua duoc chon o UC11.
     *
     * <p>Tu V138 (quyet dinh nguoi dung 2026-11-14) 1 application co the co NHIEU booking - moi
     * lan Poster chon roi khong chuyen khoan kip 15 phut de lai 1 dong CANCELLED, cong toi da 1
     * dong con song. "Hien hanh" = dong con song neu co, khong con thi dong GAN NHAT (ke ca khi no
     * CANCELLED, de goi phia Poster con biet "lan truoc qua han thanh toan"). Xem
     * BookingFacadeImpl.findEffective().
     */
    Optional<BookingSummary> findByApplicationId(UUID applicationId);

    /**
     * Booking HIEN HANH cua 1 task, rong neu task do chua tung duoc assign (UC11) - dung de Task
     * tra winningApplicationId cho FE. Cung quy tac "con song truoc, het thi gan nhat" voi
     * findByApplicationId(): 1 task co the co nhieu booking khi Poster lan luot chon nhieu Tasker
     * ma lan nao cung qua han thanh toan.
     */
    Optional<BookingSummary> findByTaskId(UUID taskId);

    /**
     * Booking theo chinh id cua no, rong neu khong ton tai (Checkpoint 11) - dung de Task ghep
     * ten viec vao so thu nhap Tasker tu bookingId tho ma Payment tra ve (PaymentFacade khong
     * duoc goi nguoc len Booking/Task nen khong tu ghep duoc, xem Javadoc
     * WithdrawRequestSummary.bookingId phia Payment).
     */
    Optional<BookingSummary> findById(UUID bookingId);

    /**
     * Cac booking cua {@code taskerId} dang chiem lich va co gio hen cach {@code scheduledAt} it hon
     * cua so "booking_conflict_window_minutes" (ca truoc lan sau), bo qua booking cua
     * {@code excludedTaskId} (chinh viec dang xet). Tinh booking chua xong: PENDING_ESCROW (giu lich
     * ngay luc Poster chon, chua can thanh toan), CONFIRMED, MOVING, ARRIVED, WORKING,
     * AWAITING_CONFIRMATION. Poster bo ngang khong thanh toan thi lich bi giu den khi hold het han
     * (escrow_payment_timeout_minutes, PaymentEscrowExpiryJob -> cancelEscrowFailed()); COMPLETED/
     * CANCELLED giai phong lich. Rong neu {@code scheduledAt} la null. Dung cho kiem tra trung gio luc ung tuyen (canh
     * bao mem) va luc Poster chon Tasker (chan hang).
     */
    List<BookingSummary> findScheduleConflicts(UUID taskerId, Instant scheduledAt, UUID excludedTaskId);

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
     * duoc chon o UC11 (chua co booking), RESCHEDULE_NOT_ALLOWED neu task khong con ASSIGNED,
     * RESCHEDULE_TASKER_SCHEDULE_CONFLICT neu {@code proposedTime} trung gio voi 1 viec khac cua
     * Tasker (2026-11-05 - bao som cho nguoi gui thay vi de ben kia bi chan luc Dong y).
     */
    void proposeReschedule(UUID applicationId, Instant proposedTime);

    /**
     * Ghi nhan 1 de xuat doi lich duoc Dong y - cap nhat booking_bookings.scheduled_at VA dong
     * bo sang task_tasks.scheduled_at qua TaskFacade.syncScheduledAt() (moi noi FE hien "gio dang
     * hen" deu doc tu Task), KHONG dung den escrow/phi (dac ta muc 9). Tra ve booking da cap nhat
     * de Chat dung trong SYSTEM message. Nem RESCHEDULE_TASKER_SCHEDULE_CONFLICT (chan cung, khong ghi
     * gi) neu gio moi trung voi 1 viec khac cua Tasker - kiem tra lai luc nay vi Tasker co the da nhan
     * them viec ke tu luc de xuat duoc tao (2026-11-05).
     */
    BookingSummary acceptReschedule(UUID applicationId, Instant proposedTime);

    /**
     * Chi so hieu suat cong khai cua 1 Tasker (2026-11-10): so viec da hoan tat, % hoan tat, % dung gio - dinh nghia
     * tung chi so xem Javadoc TaskerPerformance. Chi doc, khong nem exception: Tasker chua co booking nao tra ve
     * completedCount = 0 va hai phan tram null.
     */
    TaskerPerformance getTaskerPerformance(UUID taskerId);

    /** Chi so cong khai cua 1 Poster (2026-11-10): so viec da hoan tat khi lam Poster - xem Javadoc PosterPerformance. */
    PosterPerformance getPosterPerformance(UUID posterId);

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
     * He thong tu dong xac nhan hoan tat (quyet dinh nguoi dung 2026-11-28, dao nguoc "khong timeout"
     * 2026-10-05, xem Javadoc BookingStatus) khi Poster khong phan hoi trong
     * AdminFacade.getBookingAutoConfirmWindowHours() gio ke tu luc Tasker bao xong
     * (awaitingConfirmationAt) - CHI goi tu BookingAutoConfirmJob. Logic giong confirmCompletion()
     * (cung doi chieu EXTRA_COST_NOT_FULLY_PAID, cung giai ngan/tao nghia vu phi tuy
     * PaymentMethod) NHUNG khong kiem tra actingPosterId, va danh dau autoConfirmed=true tren
     * Booking - dung de PosterPerformance.onTimePayoutRatePercent KHONG tinh booking nay la "dung
     * han". Ap dung cho CA HAI phuong thuc thanh toan (FULL_ESCROW va FEE_ONLY_ESCROW, quyet dinh
     * nguoi dung). Nem BOOKING_NOT_FOUND, BOOKING_NOT_AWAITING_CONFIRMATION neu Poster da tu xac
     * nhan truoc do (race voi job - caller la job tu bat RuntimeException va bo qua, xem
     * BookingAutoConfirmJob).
     */
    BookingSummary autoConfirmCompletion(UUID applicationId, long approvedExtraTotal);

    /**
     * Toi da {@code limit} booking dang AWAITING_CONFIRMATION qua
     * AdminFacade.getBookingAutoConfirmWindowHours() gio ke tu luc Tasker bao xong
     * (awaitingConfirmationAt), cu nhat truoc - BookingAutoConfirmJob dung de tim viec can tu dong
     * xac nhan (V150, 2026-11-28). CHI xet booking co awaitingConfirmationAt khac null (booking
     * tao truoc migration nay se khong co gia tri nay, KHONG bi tu dong xac nhan - an toan, khong
     * biet moc thoi gian that de tinh han).
     */
    List<BookingSummary> findAwaitingConfirmationDue(int limit);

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
     * Thanh toan THAT da hoan tat chua cho booking cua application nay - FULL_ESCROW: payout cho
     * Tasker da COMPLETED qua PayOS (PaymentWithdrawReconciliationJob xac nhan, khong phai webhook
     * - xem Javadoc PaymentWithdrawReconciliationJob); FEE_ONLY_ESCROW: nghia vu phi nen tang da
     * PAID (webhook PayOS that). false neu booking chua tung settlement (vd chua COMPLETED) hoac
     * con dang PENDING/PROCESSING/OVERDUE. Dung de ReviewFacadeImpl.submit() khoa danh gia cho toi
     * khi thanh toan THAT xong - tranh buoc "Thanh toan" va "Danh gia" tick cung luc o FE (bao cao
     * nguoi dung 2026-11-10: truoc day FE cho phep danh gia ngay sau nghiem thu, khong co tin
     * hieu rieng de tick "Thanh toan" truoc "Danh gia"). Nem BOOKING_NOT_FOUND neu application
     * chua tung co booking.
     */
    boolean isSettlementComplete(UUID applicationId);

    /**
     * Dong Task gan voi application nay sau khi CA HAI ben da cong khai danh gia (UC15,
     * 2026-10-14, quyet dinh nguoi dung) - goi tu ReviewFacadeImpl.submit() ngay sau khi phat
     * hien danh gia cua ca hai ben vua duoc publish() cung luc. Booking dong vai tro cau noi vi
     * Review chi duoc phep goi Booking (xem 10-module-boundary.md), khong duoc goi thang Task -
     * cung tinh than voi confirmCompletion() goi taskFacade.completeTask(). Khong tu kiem tra
     * "da du 2 danh gia chua" o day - Review da tu dam bao dieu kien do truoc khi goi toi day.
     * Nem BOOKING_NOT_FOUND neu application chua tung co booking.
     *
     * <p>Addendum (2026-11-09, cua so danh gia, quyet dinh nguoi dung) - con duoc goi tu
     * ReviewWindowExpiryJob khi HET cua so danh gia (booking COMPLETED + review_window_days) du chua du
     * hai danh gia. Method nay gio la IDEMPOTENT: lan goi dau chot cua so danh gia cua booking
     * (booking_bookings.review_window_closed_at), dong Task va gui TaskClosedEvent; cac lan sau la no-op.
     */
    void closeTaskAfterReviews(UUID applicationId);

    /**
     * Admin ket luan REQUIRE_REDO, hoac 2 ben tu thoa thuan lam lai (chap nhan 1 de xuat redo) -
     * COMPLETED -> IN_REWORK (them 2026-11-09, UC khieu nai "lam lai, khong hoan tien"). Goi tu
     * ComplaintFacadeImpl (biet bookingId, khong biet applicationId) - KHONG goi nguoc lai
     * ComplaintFacade tu module Booking (tranh circular bean dependency, Complaint da phu thuoc
     * BookingFacade tu truoc). Nem BOOKING_NOT_FOUND neu bookingId khong ton tai,
     * BOOKING_NOT_IN_REWORK neu booking khong dang COMPLETED hoac da dung het 1 lan lam lai.
     */
    BookingSummary startRework(UUID bookingId, int reworkDeadlineDays);

    /**
     * Tasker bam "Nop ket qua lam lai" - danh dau da nop, mo cua so 48h (hang so co dinh, khong
     * phai tham so Admin) cho Poster nghiem thu lai. KHONG luu checkedItems/note/anh o day - noi
     * goi (TaskApplicationService) tu goi tiep ComplaintFacade.recordReworkSubmission() de luu
     * vao thread khieu nai, tranh circular bean dependency voi Complaint module. Nem
     * BOOKING_NOT_FOUND, FORBIDDEN neu actingTaskerId khong phai tasker cua booking nay,
     * BOOKING_NOT_IN_REWORK neu booking khong dang IN_REWORK hoac da nop roi.
     */
    BookingSummary submitRework(UUID applicationId, UUID actingTaskerId);

    /**
     * Poster xac nhan lam lai dat yeu cau (hoac job tu-confirm sau 48h, coi nhu dat) -
     * IN_REWORK -> COMPLETED, KHONG doi completedAt. Nem BOOKING_NOT_FOUND, FORBIDDEN neu
     * actingPosterId khong phai poster cua booking nay, BOOKING_NOT_IN_REWORK neu booking khong
     * dang IN_REWORK hoac Tasker chua nop.
     */
    BookingSummary confirmRework(UUID applicationId, UUID actingPosterId);

    /**
     * Dong booking sau khi Admin ket luan vong phan xu thu 2 (Poster reject rework, hoac Tasker
     * khong nop gi + requestedAmount == 0) - IN_REWORK -> COMPLETED, KHONG doi completedAt. Goi
     * tu ComplaintFacadeImpl.giveVerdict() khi complaint.isReopened(). Nem BOOKING_NOT_FOUND neu
     * bookingId khong ton tai.
     */
    void closeReworkAfterArbitration(UUID bookingId);

    /**
     * Tasker khong nop gi truoc han lam lai, VA requestedAmount cua complaint > 0 (tu dong tao
     * RefundObligation, khong qua Admin) - IN_REWORK -> REWORK_FAILED. Goi tu
     * BookingReworkDeadlineExpiryJob TRUOC khi goi ComplaintFacade.autoRefundOnReworkMissed(), vi
     * job nam o module Booking (query BookingRepository) nen khong vi pham circular bean
     * dependency khi tu goi facade cua chinh module minh. Nem BOOKING_NOT_FOUND neu bookingId
     * khong ton tai.
     */
    void failRework(UUID bookingId);

    /**
     * Poster huy booking truoc gio hen (tinh nang 2026-11-11, quyet dinh nguoi dung) - CONFIRMED
     * -> CANCELLED, dong thoi huy han Task gan voi application nay (ASSIGNED -> CANCELLED thang,
     * qua TaskFacade.cancelAfterBookingCancelled() - SUA LAI cung ngay: ban dau mo lai ve OPEN de
     * tim Tasker khac, nguoi dung quyet dinh KHONG ghep lai nua, coi nhu huy han luon). Luong co giu escrow
     * thuc (FULL_ESCROW) goi them PaymentFacade.refund() (hoan DU 100%, khong tru phi) CUNG
     * transaction nay - chi doi trang thai escrow, KHONG goi PayOS (xem Javadoc
     * PaymentFacade.refund()); tien that chi payout ve Poster o buoc rieng
     * {@link #payoutCancellationRefund(UUID)}. Nem BOOKING_NOT_FOUND neu application chua tung
     * duoc chon o UC11, FORBIDDEN neu actingPosterId khong phai poster cua booking nay,
     * BOOKING_NOT_CONFIRMED neu booking khong con dang CONFIRMED (da MOVING/ARRIVED/WORKING...),
     * BOOKING_CANCELLATION_WINDOW_EXPIRED neu con lai it hon
     * AdminFacade.getBookingCancellationWindowHours() gio truoc scheduledAt - qua cua so nay thi
     * cam tuyet doi, khong co duong complaint/admin (quyet dinh nguoi dung).
     */
    BookingSummary cancelByPoster(UUID applicationId, UUID actingPosterId);

    /**
     * Buoc 2 cua huy booking - chi ho PayOS thuc hoan tien ve dung tai khoan nguon Poster, uy
     * quyen PaymentFacade.payoutEscrowRefund(). Goi SAU khi cancelByPoster() da commit (controller
     * goi 2 buoc lien tiep, KHONG cung 1 transaction - cam goi API ben ngoai trong transaction
     * dang mo). KHONG lam gi voi luong FEE_ONLY_ESCROW (chua tung giu tien thuc). KHONG
     * @Transactional. Idempotent, an toan goi lai (EscrowRefundPayoutJob tu dong retry neu PayOS
     * loi tam thoi). Nem BOOKING_NOT_FOUND neu application chua tung duoc chon o UC11.
     */
    void payoutCancellationRefund(UUID applicationId);

    /**
     * Anh chup so luong booking theo tung trang thai HIEN TAI (khong loc theo thoi gian) - dung
     * boi AdminDashboardService cho donut "Phan bo trang thai Booking" (xem
     * design_handoff_admin_dashboard/README.md muc 2/6). Tra du moi gia tri cua
     * {@link BookingStatus}, ke ca 0, de legend FE on dinh.
     */
    Map<BookingStatus, Long> countBookingsByStatus();

    /**
     * Thoi diem tao cua moi booking trong khoang {@code [from, to)} - dung boi
     * AdminDashboardService de gom nhom "Booking moi" theo Ngay/Thang/Quy/Nam (admin tu bucket).
     */
    List<Instant> listBookingCreatedTimestamps(Instant from, Instant to);

    /**
     * Cac booking COMPLETED co {@code completedAt} trong khoang {@code [from, to)} - dung boi
     * AdminDashboardService de tinh lai doanh thu phi nen tang (phi khong luu san tren Booking).
     * Moi phan tu mang theo {@code feeBaseAmount}/{@code platformFeeRate} da chot san tren chinh
     * booking do - admin layer tu nhan + lam tron XUONG TUNG booking roi moi cong tong, dung dung
     * cong thuc trong {@code BookingFacadeImpl.confirmCompletion()} (xem Javadoc
     * BookingRevenuePoint).
     */
    List<BookingRevenuePoint> listCompletedBookingRevenuePoints(Instant from, Instant to);

    /**
     * Toi da {@code limit} booking da COMPLETED, chua chot cua so danh gia va da qua han (completedAt +
     * review_window_days truoc bay gio), cu nhat truoc - ReviewWindowExpiryJob dung de tim viec can dong
     * (2026-11-09). Rong neu khong co booking nao het han.
     */
    List<BookingSummary> findReviewWindowExpired(int limit);

    /**
     * Toi da {@code limit} booking dang CONFIRMED/MOVING va da qua
     * AdminFacade.getBookingNoShowCancelHours() gio ke tu scheduledAt ma Tasker van chua bam "Toi
     * da den noi" - BookingNoShowAutoCancelJob dung de tim viec can tu dong huy (V152, 2026-12-17).
     * Cu nhat truoc. Rong neu khong co booking nao qua han.
     */
    List<BookingSummary> findNoShowCancelDue(int limit);

    /**
     * He thong tu dong huy vi Tasker khong den gio hen - CONFIRMED/MOVING -> CANCELLED
     * (cancellationReason = TASKER_NO_SHOW), hoan tien (khong phai FEE_ONLY_ESCROW) VA ghi nhan 1
     * vi pham cho Tasker qua UserFacade.recordViolation() (Booking -> User, dong bo, V152,
     * 2026-12-17). CHI goi tu BookingNoShowAutoCancelJob. Nem BOOKING_NOT_FOUND neu bookingId
     * khong ton tai, BOOKING_NOT_IN_NO_SHOW_STAGE neu booking khong con dang CONFIRMED/MOVING
     * (race voi job - caller tu bat va bo qua, cung quy uoc voi autoConfirmCompletion()).
     */
    BookingSummary cancelNoShowAutomatically(UUID bookingId);

    /**
     * Poster chu dong bam "Huỷ booking" vi Tasker khong den gio hen - CHO PHEP ngay sau khi qua
     * scheduledAt (KHONG cho den het AdminFacade.getBookingNoShowCancelHours(), quyet dinh nguoi
     * dung 2026-12-17 - do la cua so cho rieng auto-cancel cua he thong). Cung logic voi
     * cancelNoShowAutomatically() (hoan tien, ghi vi pham) nhung co actingPosterId. Nem
     * BOOKING_NOT_FOUND neu application chua tung duoc chon o UC11, FORBIDDEN neu actingPosterId
     * khong phai poster cua booking nay, BOOKING_NOT_YET_DUE_FOR_NO_SHOW neu chua qua scheduledAt,
     * BOOKING_NOT_IN_NO_SHOW_STAGE neu booking khong con dang CONFIRMED/MOVING.
     */
    BookingSummary cancelForNoShowByPoster(UUID applicationId, UUID actingPosterId);

    /**
     * Tasker tu huy giua chung khi dang MOVING/ARRIVED/WORKING (V152, 2026-12-17, quyet dinh nguoi
     * dung) - CANCELLED TRUC TIEP (khong mo lai Task ve OPEN, cung tinh than voi cancelByPoster()).
     * Hoan tien: FEE_ONLY_ESCROW khong hoan (2 ben chua chi tra cho nhau qua he thong); cac
     * phuong thuc con lai he thong tra lai cho Poster (paymentFacade.refund(), cung co che voi
     * cancelByPoster()). Ghi nhan 1 vi pham cho chinh Tasker nay qua UserFacade.recordViolation()
     * - CUNG trong so vi pham voi khong den gio hen (quyet dinh nguoi dung). Nem BOOKING_NOT_FOUND
     * neu application chua tung duoc chon o UC11, FORBIDDEN neu actingTaskerId khong phai tasker
     * cua booking nay, BOOKING_NOT_IN_MID_JOB_STAGE neu booking khong dang MOVING/ARRIVED/WORKING.
     */
    BookingSummary cancelMidJobByTasker(UUID applicationId, UUID actingTaskerId);
}
