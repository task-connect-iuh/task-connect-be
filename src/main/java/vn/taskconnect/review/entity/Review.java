package vn.taskconnect.review.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import vn.taskconnect.review.api.ReviewVisibilityStatus;

/**
 * Mot danh gia hai chieu toi gian (review_reviews, V60) - khoa theo application_id (xem Javadoc
 * V60 ve ly do), KHONG phai booking_id. Luon tao HIDDEN, chuyen PUBLISHED qua publish() ngay khi
 * ben kia cung da gui (xem ReviewFacadeImpl.submit()) - khong co truong "edited", danh gia da
 * PUBLISHED khong sua duoc nua (dac ta "khong sua duoc" cua UC15).
 */
@Entity
@Table(name = "review_reviews")
public class Review {

    @Id
    @JdbcTypeCode(SqlTypes.BINARY)
    @Column(name = "id", columnDefinition = "BINARY(16)", nullable = false, updatable = false)
    private UUID id;

    @JdbcTypeCode(SqlTypes.BINARY)
    @Column(name = "application_id", columnDefinition = "BINARY(16)", nullable = false, updatable = false)
    private UUID applicationId;

    @JdbcTypeCode(SqlTypes.BINARY)
    @Column(name = "reviewer_id", columnDefinition = "BINARY(16)", nullable = false, updatable = false)
    private UUID reviewerId;

    @JdbcTypeCode(SqlTypes.BINARY)
    @Column(name = "reviewee_id", columnDefinition = "BINARY(16)", nullable = false, updatable = false)
    private UUID revieweeId;

    @JdbcTypeCode(SqlTypes.TINYINT)
    @Column(name = "score", nullable = false)
    private int score;

    @Column(name = "comment", columnDefinition = "TEXT")
    private String comment;

    @Enumerated(EnumType.STRING)
    @Column(name = "visibility_status", nullable = false, length = 20)
    private ReviewVisibilityStatus visibilityStatus;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected Review() {
        // JPA
    }

    /** Tao 1 danh gia moi, luon bat dau HIDDEN - diem (score) PHAI tu 1-5, kiem tra o ReviewFacadeImpl truoc khi goi. */
    public static Review submit(UUID id, UUID applicationId, UUID reviewerId, UUID revieweeId, int score,
            String comment, Instant now) {
        Review review = new Review();
        review.id = id;
        review.applicationId = applicationId;
        review.reviewerId = reviewerId;
        review.revieweeId = revieweeId;
        review.score = score;
        review.comment = comment;
        review.visibilityStatus = ReviewVisibilityStatus.HIDDEN;
        review.createdAt = now;
        review.updatedAt = now;
        return review;
    }

    /** Cong khai danh gia nay - goi khi ben kia cua cung application cung da gui (xem ReviewFacadeImpl.submit()). */
    public void publish(Instant now) {
        this.visibilityStatus = ReviewVisibilityStatus.PUBLISHED;
        this.updatedAt = now;
    }

    /** Id noi bo cua danh gia nay. */
    public UUID getId() {
        return id;
    }

    /** Id application lien quan - khoa nghiep vu, xem Javadoc class. */
    public UUID getApplicationId() {
        return applicationId;
    }

    /** Id tai khoan nguoi gui danh gia nay. */
    public UUID getReviewerId() {
        return reviewerId;
    }

    /** Id tai khoan duoc danh gia. */
    public UUID getRevieweeId() {
        return revieweeId;
    }

    /** Diem 1-5 sao. */
    public int getScore() {
        return score;
    }

    /** Nhan xet kem theo, null neu khong co. */
    public String getComment() {
        return comment;
    }

    /** Trang thai cong khai hien tai. */
    public ReviewVisibilityStatus getVisibilityStatus() {
        return visibilityStatus;
    }

    /** Thoi diem gui, khong doi sau do. */
    public Instant getCreatedAt() {
        return createdAt;
    }

    /** Thoi diem cap nhat gan nhat (chi doi khi publish()). */
    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
