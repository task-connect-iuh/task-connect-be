package vn.taskconnect.booking.repository;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import vn.taskconnect.booking.api.BookingStatus;
import vn.taskconnect.booking.entity.Booking;

/**
 * Truy xuat du lieu bang booking_bookings. Chi module Booking duoc inject truc tiep repository
 * nay - module khac phai goi qua BookingFacade.
 */
public interface BookingRepository extends JpaRepository<Booking, UUID> {

    /**
     * MOI lan dat lich cua 1 application, moi nhat truoc. Tra ve LIST (khong con Optional) tu
     * V138: UNIQUE(application_id) cua V31 da duoc thay bang UNIQUE(alive_application_guard), nen
     * 1 application co the co nhieu dong - 1 dong cho moi lan Poster chon roi khong tra tien kip
     * (CANCELLED), cong toi da 1 dong con song. Caller KHONG duoc tu lay dong dau tien tho: dung
     * BookingFacadeImpl.findEffective() de co dung thu tu uu tien "con song truoc, het thi lan
     * gan nhat".
     */
    List<Booking> findByApplicationIdOrderByCreatedAtDesc(UUID applicationId);

    /**
     * MOI lan dat lich cua 1 task, moi nhat truoc. Cung ly do tra LIST voi method tren, nhung van
     * de o day co TRUOC V138 va nang hon mot bac: task_id CHUA BAO GIO co UNIQUE (chi co
     * uq_booking_bookings_pending_escrow_task cho rieng PENDING_ESCROW, xem V76), nen ngay truoc
     * V138 mot task da co the co 2 dong - 1 CANCELLED do escrow het han cong 1 dong moi khi Poster
     * chon Tasker KHAC - va findByTaskId() cu (Optional) se nem
     * IncorrectResultSizeDataAccessException thay vi tra booking hien hanh.
     */
    List<Booking> findByTaskIdOrderByCreatedAtDesc(UUID taskId);

    /**
     * Da co booking nao cua task nay dang PENDING_ESCROW chua - dung lam "giu cho" chong Poster
     * xac nhan 2 ung vien khac nhau cung luc trong luc 1 nguoi con cho thanh toan (addendum, tich
     * hop PayOS thuc).
     */
    boolean existsByTaskIdAndStatus(UUID taskId, BookingStatus status);

    /**
     * Booking dang IN_REWORK, Tasker da nop nhung qua 48h Poster chua nghiem thu - dung cho
     * BookingReworkReviewExpiryJob (2026-11-09, coi nhu dat, tu dong confirmRework()).
     */
    List<Booking> findByStatusAndReworkSubmittedAtIsNotNullAndReworkReviewDueAtBefore(BookingStatus status,
            Instant now);

    /**
     * Booking dang IN_REWORK, Tasker chua nop gi va qua han lam lai - dung cho
     * BookingReworkDeadlineExpiryJob (2026-11-09).
     */
    List<Booking> findByStatusAndReworkSubmittedAtIsNullAndReworkDueAtBefore(BookingStatus status, Instant now);

    /**
     * Ung vien nhac lich cua BookingReminderJob (2026-11-04): booking o dung trang thai, chua nhac cho
     * gio hen hien tai, gio hen trong [from, to) (1 ngay gio Viet Nam, quy doi san sang Instant UTC) va
     * tao truoc createdBefore (dat viec sau moc nhac toi nay thi khong nhac - vua nhan thong bao xac
     * nhan). Dung index idx_booking_bookings_status_scheduled (V101).
     */
    List<Booking> findByStatusAndReminderSentAtIsNullAndScheduledAtGreaterThanEqualAndScheduledAtLessThanAndCreatedAtLessThan(
            BookingStatus status, Instant from, Instant to, Instant createdBefore);

    /**
     * Ung vien het han cua so danh gia (2026-11-09): booking da COMPLETED, chua chot cua so danh gia va hoan tat
     * truoc completedBefore (= bay gio tru so ngay cua so), cu nhat truoc. Dung index
     * idx_booking_bookings_review_window (V107). Pageable gioi han so dong moi lan quet.
     */
    List<Booking> findByStatusAndReviewWindowClosedAtIsNullAndCompletedAtLessThanOrderByCompletedAtAsc(
            BookingStatus status, Instant completedBefore, Pageable pageable);

    /** So booking cua 1 Tasker o dung 1 trang thai - dung dem viec da hoan tat (COMPLETED) cho ho so cong khai. */
    long countByTaskerIdAndStatus(UUID taskerId, BookingStatus status);

    /** So booking cua 1 Poster o dung 1 trang thai - dung dem viec Poster da xac nhan hoan tat (COMPLETED). */
    long countByPosterIdAndStatus(UUID posterId, BookingStatus status);

    /**
     * So booking cua 1 Poster KHAC 1 trang thai cho truoc - dung tinh "Viec da dat" cua
     * PosterPerformance.bookedCount (2026-11-28): cong thuc don gian nhat la dem tat ca booking
     * TRU CANCELLED (cach de trien khai nhat, quyet dinh nguoi dung - xem Javadoc
     * PosterPerformance.bookedCount).
     */
    long countByPosterIdAndStatusNot(UUID posterId, BookingStatus status);

    /**
     * Tu so "thanh toan dung han" cua PosterPerformance.onTimePayoutRatePercent: so booking
     * COMPLETED cua Poster ma Poster TU bam xac nhan (autoConfirmed = false), KHONG tinh booking
     * he thong tu dong xac nhan thay (V150, 2026-11-28, quyet dinh nguoi dung).
     */
    long countByPosterIdAndStatusAndAutoConfirmed(UUID posterId, BookingStatus status, boolean autoConfirmed);

    /**
     * Cap (awaitingConfirmationAt, completedAt) cua moi booking COMPLETED cua 1 Poster co du ca
     * hai moc thoi gian - dung tinh "Thoi gian giai ngan trung binh" (avgPayoutHours) o Java
     * (BookingFacadeImpl, cung quy uoc voi findCreatedAtByCreatedAtBetween). Booking COMPLETED tu
     * truoc V150 khong co awaitingConfirmationAt nen bi loai khoi trung binh nay (khong biet luc
     * bao xong).
     */
    @Query("select b.awaitingConfirmationAt as awaitingConfirmationAt, b.completedAt as completedAt from Booking b "
            + "where b.posterId = :posterId and b.status = vn.taskconnect.booking.api.BookingStatus.COMPLETED "
            + "and b.awaitingConfirmationAt is not null and b.completedAt is not null")
    List<PayoutDurationRow> findPayoutDurationRows(@Param("posterId") UUID posterId);

    /**
     * Cac booking dang AWAITING_CONFIRMATION qua han tu dong xac nhan (awaitingConfirmationAt <
     * cutoff), cu nhat truoc - BookingAutoConfirmJob dung tim viec can xu ly (V150, 2026-11-28).
     * CHI xet booking co awaitingConfirmationAt khac null.
     */
    List<Booking> findByStatusAndAwaitingConfirmationAtIsNotNullAndAwaitingConfirmationAtLessThanOrderByAwaitingConfirmationAtAsc(
            BookingStatus status, Instant cutoff, Pageable pageable);

    /** Mau so "% dung gio": booking cua Tasker co du ca arrivedAt va scheduledAt (booking cu truoc V111 khong co arrivedAt). */
    @Query("select count(b) from Booking b where b.taskerId = :taskerId "
            + "and b.arrivedAt is not null and b.scheduledAt is not null")
    long countArrivalsWithSchedule(@Param("taskerId") UUID taskerId);

    /** Tu so "% dung gio": trong cac booking tren, so booking Tasker den dung gio hoac som hon (arrivedAt <= scheduledAt). */
    @Query("select count(b) from Booking b where b.taskerId = :taskerId "
            + "and b.arrivedAt is not null and b.scheduledAt is not null and b.arrivedAt <= b.scheduledAt")
    long countOnTimeArrivals(@Param("taskerId") UUID taskerId);

    /**
     * Booking cua 1 Tasker co gio hen nam trong khoang mo (from, to) o 1 trong cac trang thai cho
     * truoc, bo qua booking cua taskId loai tru - ung vien kiem tra trung gio (2026-11-05). from/to
     * la mut ngoai (khong tinh) de 2 viec cach nhau DUNG bang cua so van khong bi coi la trung.
     */
    List<Booking> findByTaskerIdAndStatusInAndScheduledAtGreaterThanAndScheduledAtLessThanAndTaskIdNot(
            UUID taskerId, Collection<BookingStatus> statuses, Instant from, Instant to, UUID excludedTaskId);

    /**
     * Ung vien canh bao "khong den gio hen" cua BookingNoShowWarningJob (V152, 2026-12-17): dang
     * CONFIRMED/MOVING, chua tung canh bao, gio hen da qua cutoff
     * (now - booking_no_show_warning_minutes).
     */
    List<Booking> findByStatusInAndNoShowWarnedAtIsNullAndScheduledAtLessThan(Collection<BookingStatus> statuses,
            Instant cutoff);

    /**
     * Ung vien tu dong huy "khong den gio hen" cua BookingNoShowAutoCancelJob (V152, 2026-12-17):
     * dang CONFIRMED/MOVING, gio hen da qua cutoff (now - booking_no_show_cancel_hours), cu nhat
     * truoc.
     */
    List<Booking> findByStatusInAndScheduledAtLessThanOrderByScheduledAtAsc(Collection<BookingStatus> statuses,
            Instant cutoff, Pageable pageable);

    /** Dem so booking theo tung trang thai - dung cho AdminDashboardService (donut "Phan bo trang thai Booking"). */
    @Query("select b.status as status, count(b) as cnt from Booking b group by b.status")
    List<BookingStatusCount> countByStatusGrouped();

    /** Thoi diem tao cua moi booking trong [from, to) - dung cho AdminDashboardService gom nhom "Booking moi". */
    @Query("select b.createdAt from Booking b where b.createdAt >= :from and b.createdAt < :to")
    List<Instant> findCreatedAtByCreatedAtBetween(@Param("from") Instant from, @Param("to") Instant to);

    /**
     * Cac booking COMPLETED co completedAt trong [from, to) - dung cho AdminDashboardService
     * tinh lai doanh thu phi nen tang (xem Javadoc BookingFacade.listCompletedBookingRevenuePoints()).
     */
    @Query("select b.completedAt as completedAt, b.feeBaseAmount as feeBaseAmount, "
            + "b.platformFeeRate as platformFeeRate from Booking b "
            + "where b.status = vn.taskconnect.booking.api.BookingStatus.COMPLETED "
            + "and b.completedAt >= :from and b.completedAt < :to")
    List<CompletedBookingRevenueRow> findCompletedRevenueRows(@Param("from") Instant from, @Param("to") Instant to);

    /** Projection cho countByStatusGrouped() - interface-based projection cua Spring Data JPA. */
    interface BookingStatusCount {
        BookingStatus getStatus();

        long getCnt();
    }

    /** Projection cho findCompletedRevenueRows(). */
    interface CompletedBookingRevenueRow {
        Instant getCompletedAt();

        long getFeeBaseAmount();

        java.math.BigDecimal getPlatformFeeRate();
    }

    /** Projection cho findPayoutDurationRows(). */
    interface PayoutDurationRow {
        Instant getAwaitingConfirmationAt();

        Instant getCompletedAt();
    }
}
