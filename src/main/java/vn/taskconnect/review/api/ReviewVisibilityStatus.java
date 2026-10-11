package vn.taskconnect.review.api;

/**
 * Trang thai cong khai cua 1 danh gia (review_reviews.visibility_status) - dung dung 2 gia tri
 * da chot trong .claude/rules/01-domain-glossary.md. Dot toi gian nay (2026-10-07, quyet dinh
 * nguoi dung) KHONG co quy trinh kiem duyet noi dung hay tu dong cong khai sau 14 ngay nhu dac
 * ta goc - chi chuyen HIDDEN -> PUBLISHED NGAY khi ca hai ben (Poster va Tasker cua cung 1
 * application) deu da gui danh gia, xem ReviewFacadeImpl.submit().
 */
public enum ReviewVisibilityStatus {
    /** Moi gui, chi chinh chu nguoi gui thay duoc - cho ben kia gui xong. */
    HIDDEN,
    /** Ca hai ben da gui - cong khai cho ca hai cung xem, khong sua duoc nua. */
    PUBLISHED
}
