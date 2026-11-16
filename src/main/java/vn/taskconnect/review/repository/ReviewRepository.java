package vn.taskconnect.review.repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import vn.taskconnect.review.api.ReputationRole;
import vn.taskconnect.review.api.ReviewVisibilityStatus;
import vn.taskconnect.review.entity.Review;

/**
 * Truy xuat du lieu bang review_reviews. Chi module Review duoc inject truc tiep repository
 * nay - module khac phai goi qua ReviewFacade.
 */
public interface ReviewRepository extends JpaRepository<Review, UUID> {

    /** Toan bo danh gia cua 1 application - toi da 2 dong (1 cho moi ben), UNIQUE(application_id, reviewer_id) o V60. */
    List<Review> findByApplicationId(UUID applicationId);

    /** Danh gia cua dung 1 nguoi gui cho 1 application - dung de chan gui trung (ALREADY_REVIEWED). */
    Optional<Review> findByApplicationIdAndReviewerId(UUID applicationId, UUID reviewerId);

    /**
     * Gop so luot va diem trung binh cac danh gia ma {@code revieweeId} NHAN duoc voi vai tro {@code role} o trang
     * thai {@code status} (diem uy tin chi tinh PUBLISHED, tach theo vai, xem ReviewFacadeImpl.getReputation()).
     * Mot lan truy van duy nhat; dung chi muc idx_review_reviews_reputation (V108). reviewCount luon co gia tri,
     * averageScore null khi khong co dong nao.
     */
    @Query("select count(r) as reviewCount, avg(r.score) as averageScore from Review r "
            + "where r.revieweeId = :revieweeId and r.revieweeRole = :role and r.visibilityStatus = :status")
    ReputationAggregate aggregateByReviewee(@Param("revieweeId") UUID revieweeId, @Param("role") ReputationRole role,
            @Param("status") ReviewVisibilityStatus status);

    /** Ket qua gop cua aggregateByReviewee() - Spring Data tu anh xa theo alias trong cau truy van. */
    interface ReputationAggregate {

        /** So danh gia nhan duoc. */
        Long getReviewCount();

        /** Diem trung binh, null neu khong co danh gia nao. */
        Double getAverageScore();
    }
}
