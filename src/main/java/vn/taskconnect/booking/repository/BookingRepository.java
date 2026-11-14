package vn.taskconnect.booking.repository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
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

    /** Booking gan voi 1 application - UNIQUE trong V31, toi da 1 ket qua. */
    Optional<Booking> findByApplicationId(UUID applicationId);

    /** Booking gan voi 1 task - chi co the co toi da 1 (UC11 chi chon dung 1 ung vien thang cho moi task). */
    Optional<Booking> findByTaskId(UUID taskId);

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
}
