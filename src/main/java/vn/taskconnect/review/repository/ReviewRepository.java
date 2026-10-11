package vn.taskconnect.review.repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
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
}
