package vn.taskconnect.booking.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import vn.taskconnect.booking.api.BookingStatus;
import vn.taskconnect.booking.api.PaymentMethod;

/**
 * Mot booking-lite tao ra tu UC11 (Poster chon 1 Tasker) hoac tu luong loi moi truc tiep (xem
 * TaskerInviteService.accept()). Xem V31__create_booking_bookings_table.sql - khung toi thieu ban
 * dau (khong dieu phoi lich, huy, khieu nai), du de gan chat_channel va tinh fee_base. Tu
 * 2026-10-02 (xem V49) co them paymentMethod va status CONFIRMED (thay PENDING_ESCROW) - xem
 * Javadoc BookingStatus/PaymentMethod. Tu 2026-10-05 co them vong doi hoan tat (reportCompleted()/
 * confirmCompletion()). Tu 2026-10-07 co them vong doi di chuyen/lam viec that (startMoving()/
 * markArrived()/startWorking()/updateLocation()) - xem Javadoc BookingStatus.
 */
@Entity
@Table(name = "booking_bookings")
public class Booking {

    @Id
    @JdbcTypeCode(SqlTypes.BINARY)
    @Column(name = "id", columnDefinition = "BINARY(16)", nullable = false, updatable = false)
    private UUID id;

    @JdbcTypeCode(SqlTypes.BINARY)
    @Column(name = "application_id", columnDefinition = "BINARY(16)", nullable = false, updatable = false)
    private UUID applicationId;

    @JdbcTypeCode(SqlTypes.BINARY)
    @Column(name = "task_id", columnDefinition = "BINARY(16)", nullable = false, updatable = false)
    private UUID taskId;

    @JdbcTypeCode(SqlTypes.BINARY)
    @Column(name = "poster_id", columnDefinition = "BINARY(16)", nullable = false, updatable = false)
    private UUID posterId;

    @JdbcTypeCode(SqlTypes.BINARY)
    @Column(name = "tasker_id", columnDefinition = "BINARY(16)", nullable = false, updatable = false)
    private UUID taskerId;

    @JdbcTypeCode(SqlTypes.BIGINT)
    @Column(name = "fee_base_amount", nullable = false, updatable = false)
    private long feeBaseAmount;

    @Enumerated(EnumType.STRING)
    @Column(name = "payment_method", nullable = false, length = 20, updatable = false)
    private PaymentMethod paymentMethod;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 30)
    private BookingStatus status;

    @Column(name = "scheduled_at")
    private Instant scheduledAt;

    @Column(name = "tasker_lat", precision = 10, scale = 7)
    private BigDecimal taskerLat;

    @Column(name = "tasker_lng", precision = 10, scale = 7)
    private BigDecimal taskerLng;

    @Column(name = "location_updated_at")
    private Instant locationUpdatedAt;

    // Thoi diem Tasker bam "Toi da den noi" (V111), dung tinh "% dung gio" (arrived_at <= scheduled_at); null voi booking cu truoc V111 hoac chua toi noi.
    @Column(name = "arrived_at")
    private Instant arrivedAt;

    // Thoi diem Poster xac nhan hoan tat = thoi diem giai ngan that (cung transaction, xem V74); null khi chua COMPLETED.
    @Column(name = "completed_at")
    private Instant completedAt;

    // Thoi diem da gui nhac lich 20:00 hom truoc cho gio hen HIEN TAI (V101, BookingReminderJob); null = chua nhac.
    // updateScheduledAt() xoa ve null khi gio hen doi de gio moi duoc nhac lai.
    @Column(name = "reminder_sent_at")
    private Instant reminderSentAt;

    // Thoi diem chot cua so danh gia = da dong Task (V107, closeTaskAfterReviews()); null = chua chot. Chong dong Task/thong bao 2 lan va de ReviewWindowExpiryJob khong quet lai.
    @Column(name = "review_window_closed_at")
    private Instant reviewWindowClosedAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected Booking() {
        // JPA
    }

    /**
     * Tao 1 booking-lite ngay sau khi Poster chon xong 1 ung vien o UC11 - bat dau
     * PENDING_ESCROW (addendum, tich hop PayOS thuc: hoi sinh gia tri nay, truoc day "chet" tu
     * 2026-10-02). PaymentFacade.holdInitial() chi tao 1 ban ghi PENDING cung luc (KHONG con giu
     * tien thanh cong ngay trong request nay - phai cho Poster thanh toan that qua PayOS, xem
     * BookingFacadeImpl.createFromApplication()); booking CHI chuyen CONFIRMED sau khi webhook
     * PayOS xac nhan (qua confirmFromPendingEscrow(), goi tu PaymentEscrowEventConsumer). scheduledAt
     * ke thua tu task luc tao (co the doi sau qua RESCHEDULE_PROPOSAL, Round B6).
     */
    public static Booking createFromApplication(UUID id, UUID applicationId, UUID taskId, UUID posterId,
            UUID taskerId, long feeBaseAmount, PaymentMethod paymentMethod, Instant initialScheduledAt,
            Instant now) {
        Booking booking = new Booking();
        booking.id = id;
        booking.applicationId = applicationId;
        booking.taskId = taskId;
        booking.posterId = posterId;
        booking.taskerId = taskerId;
        booking.feeBaseAmount = feeBaseAmount;
        booking.paymentMethod = paymentMethod;
        booking.status = BookingStatus.PENDING_ESCROW;
        booking.scheduledAt = initialScheduledAt;
        booking.createdAt = now;
        booking.updatedAt = now;
        return booking;
    }

    /**
     * Tao 1 booking-lite cho luong "tra tien mat" (PaymentMethod.FEE_ONLY_ESCROW, quyet dinh
     * nguoi dung 2026-10-15) - bat dau THANG CONFIRMED, KHONG qua PENDING_ESCROW vi khong co tien
     * nao duoc giu truoc qua PayOS nua: toan bo feeBaseAmount la tien mat giua Poster/Tasker, he
     * thong khong quan ly. NGOAI LE CO CHU DICH cua GUARDRAIL 2 CLAUDE.md ("khong booking nao
     * CONFIRMED neu chua giu tien thanh cong") - ngoai le nay CHI danh cho FEE_ONLY_ESCROW, Tasker
     * thay vao do no lai phi nen tang cho TaskConnect SAU KHI Poster xac nhan hoan tat (xem
     * BookingFacadeImpl.confirmCompletion()/PaymentFacade.createFeeObligation()). CAM goi factory
     * nay voi FULL_ESCROW - dung createFromApplication() cho truong hop do.
     */
    public static Booking createConfirmedForCashPayment(UUID id, UUID applicationId, UUID taskId, UUID posterId,
            UUID taskerId, long feeBaseAmount, Instant initialScheduledAt, Instant now) {
        Booking booking = new Booking();
        booking.id = id;
        booking.applicationId = applicationId;
        booking.taskId = taskId;
        booking.posterId = posterId;
        booking.taskerId = taskerId;
        booking.feeBaseAmount = feeBaseAmount;
        booking.paymentMethod = PaymentMethod.FEE_ONLY_ESCROW;
        booking.status = BookingStatus.CONFIRMED;
        booking.scheduledAt = initialScheduledAt;
        booking.createdAt = now;
        booking.updatedAt = now;
        return booking;
    }

    /**
     * Webhook PayOS xac nhan da giu tien thanh cong - PENDING_ESCROW -> CONFIRMED (addendum,
     * tich hop PayOS thuc). Nem IllegalStateException neu khong dang PENDING_ESCROW (webhook gui
     * lai lan 2 - lop bao ve invariant cuoi cung, dedupe "dep" da lam o PaymentEscrowEventConsumer
     * qua task_processed_messages truoc khi goi method nay).
     */
    public void confirmFromPendingEscrow(Instant now) {
        if (status != BookingStatus.PENDING_ESCROW) {
            throw new IllegalStateException("Booking " + id + " khong o trang thai PENDING_ESCROW.");
        }
        this.status = BookingStatus.CONFIRMED;
        this.updatedAt = now;
    }

    /**
     * Escrow het han thanh toan - PENDING_ESCROW -> CANCELLED (addendum, tich hop PayOS thuc).
     * Nem IllegalStateException neu khong dang PENDING_ESCROW, cung pattern voi
     * confirmFromPendingEscrow().
     */
    public void cancelFromPendingEscrow(Instant now) {
        if (status != BookingStatus.PENDING_ESCROW) {
            throw new IllegalStateException("Booking " + id + " khong o trang thai PENDING_ESCROW.");
        }
        this.status = BookingStatus.CANCELLED;
        this.updatedAt = now;
    }

    /**
     * Cap nhat lich lam viec sau khi 1 RESCHEDULE_PROPOSAL duoc Dong y (Round B6) - khong dung den
     * escrow/phi. Gio hen thuc su doi thi xoa dau "da nhac lich" (2026-11-04) de BookingReminderJob
     * nhac lai theo gio moi vao 20:00 hom truoc ngay moi; doi sang ngay da qua moc nhac thi job tu bo
     * qua (xem BookingReminderJob), khong gui bu.
     */
    public void updateScheduledAt(Instant scheduledAt, Instant now) {
        if (scheduledAt == null || !scheduledAt.equals(this.scheduledAt)) {
            this.reminderSentAt = null;
        }
        this.scheduledAt = scheduledAt;
        this.updatedAt = now;
    }

    /**
     * Danh dau da gui nhac lich cho gio hen hien tai (BookingReminderJob, 2026-11-04). Nem
     * IllegalStateException neu da danh dau roi - lop bao ve cuoi cung chong gui trung, job da kiem tra
     * reminderSentAt == null truoc khi goi.
     */
    public void markReminderSent(Instant now) {
        if (reminderSentAt != null) {
            throw new IllegalStateException("Booking " + id + " da duoc nhac lich cho gio hen hien tai.");
        }
        this.reminderSentAt = now;
        this.updatedAt = now;
    }

    /**
     * Tasker bam "Bat dau di chuyen" (2026-10-07) - CONFIRMED -> MOVING. Nem IllegalStateException
     * neu khong dang CONFIRMED, cung lop bao ve invariant voi reportCompleted()/confirmCompletion().
     */
    public void startMoving(Instant now) {
        if (status != BookingStatus.CONFIRMED) {
            throw new IllegalStateException("Booking " + id + " khong o trang thai CONFIRMED.");
        }
        this.status = BookingStatus.MOVING;
        this.updatedAt = now;
    }

    /** Tasker bam "Toi da den noi" (2026-10-07) - MOVING -> ARRIVED. Nem IllegalStateException neu khong dang MOVING. */
    public void markArrived(Instant now) {
        if (status != BookingStatus.MOVING) {
            throw new IllegalStateException("Booking " + id + " khong o trang thai MOVING.");
        }
        this.status = BookingStatus.ARRIVED;
        this.arrivedAt = now;
        this.updatedAt = now;
    }

    /** Thoi diem Tasker bam "Toi da den noi", null neu chua den hoac booking tao truoc V111. */
    public Instant getArrivedAt() {
        return arrivedAt;
    }

    /** Tasker bam "Bat dau lam" (2026-10-07) - ARRIVED -> WORKING. Nem IllegalStateException neu khong dang ARRIVED. */
    public void startWorking(Instant now) {
        if (status != BookingStatus.ARRIVED) {
            throw new IllegalStateException("Booking " + id + " khong o trang thai ARRIVED.");
        }
        this.status = BookingStatus.WORKING;
        this.updatedAt = now;
    }

    /**
     * Ghi lai vi tri hien tai cua Tasker (2026-10-07) - dung de Poster thay marker di chuyen qua
     * WebSocket (xem BookingLocationPublisher). Khong rang buoc dung sub-stage nao (Tasker co the
     * gui lai vi tri khi dang MOVING/ARRIVED/WORKING), chi chan khi da qua buoc nghiem thu - gui
     * vi tri luc do khong con y nghia.
     */
    public void updateLocation(BigDecimal lat, BigDecimal lng, Instant now) {
        if (status == BookingStatus.AWAITING_CONFIRMATION || status == BookingStatus.COMPLETED) {
            throw new IllegalStateException("Booking " + id + " da qua buoc nghiem thu, khong con cap nhat vi tri.");
        }
        this.taskerLat = lat;
        this.taskerLng = lng;
        this.locationUpdatedAt = now;
    }

    /**
     * Tasker bam "Bao da xong" (2026-10-05, doi guard 2026-10-07) - WORKING -> AWAITING_CONFIRMATION.
     * Nem IllegalStateException neu khong dang WORKING (lop bao ve invariant cuoi cung - gate
     * nghiep vu "dep" da lam o BookingFacadeImpl truoc khi goi method nay, cung convention voi
     * updateScheduledAt()).
     */
    public void reportCompleted(Instant now) {
        if (status != BookingStatus.WORKING) {
            throw new IllegalStateException("Booking " + id + " khong o trang thai WORKING.");
        }
        this.status = BookingStatus.AWAITING_CONFIRMATION;
        this.updatedAt = now;
    }

    /**
     * Poster bam "Xac nhan hoan tat" (2026-10-05) - AWAITING_CONFIRMATION -> COMPLETED. Nem
     * IllegalStateException neu khong dang AWAITING_CONFIRMATION. Dong bo Task sang COMPLETED la
     * trach nhiem cua BookingFacadeImpl (goi TaskFacade.completeTask() ngay sau method nay trong
     * cung transaction), khong lam o day - Booking khong duoc biet gi ve module Task.
     */
    public void confirmCompletion(Instant now) {
        if (status != BookingStatus.AWAITING_CONFIRMATION) {
            throw new IllegalStateException("Booking " + id + " khong o trang thai AWAITING_CONFIRMATION.");
        }
        this.status = BookingStatus.COMPLETED;
        this.completedAt = now;
        this.updatedAt = now;
    }

    /** Thoi diem xac nhan hoan tat/giai ngan, null neu booking chua COMPLETED. */
    public Instant getCompletedAt() {
        return completedAt;
    }

    /**
     * Chot cua so danh gia (V107) - danh dau Task da duoc dong sau danh gia, de lan chot sau (nhanh "ca hai da
     * danh gia" va nhanh het han cung dan toi day) la no-op. Chi ghi dau, khong doi trang thai booking.
     */
    public void closeReviewWindow(Instant now) {
        this.reviewWindowClosedAt = now;
        this.updatedAt = now;
    }

    /** Thoi diem chot cua so danh gia, null neu chua chot. */
    public Instant getReviewWindowClosedAt() {
        return reviewWindowClosedAt;
    }

    /** Id noi bo cua booking nay. */
    public UUID getId() {
        return id;
    }

    /** Id application da duoc chon o UC11 - 1-1 voi booking (UNIQUE trong V31). */
    public UUID getApplicationId() {
        return applicationId;
    }

    /** Id cong viec goc. */
    public UUID getTaskId() {
        return taskId;
    }

    /** Id tai khoan Task Poster. */
    public UUID getPosterId() {
        return posterId;
    }

    /** Id tai khoan Tasker duoc chon. */
    public UUID getTaskerId() {
        return taskerId;
    }

    /** So tien lam co so tinh phi nen tang (don vi dong) - xem dac ta muc 4. */
    public long getFeeBaseAmount() {
        return feeBaseAmount;
    }

    /** Phuong thuc thanh toan Poster da chon luc UC11 - xem Javadoc PaymentMethod. */
    public PaymentMethod getPaymentMethod() {
        return paymentMethod;
    }

    /** Trang thai hien tai - CONFIRMED tu 2026-10-02 (xem Javadoc BookingStatus). */
    public BookingStatus getStatus() {
        return status;
    }

    /** Thoi gian du kien thuc hien, co the doi qua RESCHEDULE_PROPOSAL. */
    public Instant getScheduledAt() {
        return scheduledAt;
    }

    /** Vi do hien tai cua Tasker, null neu chua tung gui vi tri. */
    public BigDecimal getTaskerLat() {
        return taskerLat;
    }

    /** Kinh do hien tai cua Tasker, null neu chua tung gui vi tri. */
    public BigDecimal getTaskerLng() {
        return taskerLng;
    }

    /** Thoi diem Tasker gui vi tri gan nhat, null neu chua tung gui. */
    public Instant getLocationUpdatedAt() {
        return locationUpdatedAt;
    }

    /** Thoi diem da gui nhac lich cho gio hen hien tai, null neu chua nhac (xem markReminderSent()). */
    public Instant getReminderSentAt() {
        return reminderSentAt;
    }

    /** Thoi diem tao booking, khong doi sau do. */
    public Instant getCreatedAt() {
        return createdAt;
    }

    /** Thoi diem cap nhat gan nhat. */
    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
