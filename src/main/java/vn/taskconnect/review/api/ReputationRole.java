package vn.taskconnect.review.api;

/**
 * Vai tro cua nguoi DUOC danh gia trong 1 cong viec cu the (review_reviews.reviewee_role, V108) - dung de tach diem
 * uy tin theo vai (OQ-06, 2026-11-09). Khac danh sach role cua tai khoan: 1 tai khoan co the la Poster o viec nay va
 * Tasker o viec khac, moi viec chi ro mot vai.
 */
public enum ReputationRole {

    /** Nguoi duoc danh gia la Task Poster (nguoi dang viec) cua cong viec do. */
    POSTER,

    /** Nguoi duoc danh gia la Tasker (nguoi nhan viec) cua cong viec do. */
    TASKER
}
