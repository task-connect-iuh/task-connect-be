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
}
