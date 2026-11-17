package vn.taskconnect.review.api.dto;

import java.time.Instant;

/**
 * Cap danh gia cua 1 application tu goc nhin cua 1 nguoi xem cu the (xem ReviewFacade.
 * findForApplication()) - mine luon thay duoc (du dang HIDDEN), theirs CHI khac null khi da
 * PUBLISHED (ca hai ben deu da gui, hoac het cua so danh gia ma doi phuong da gui truoc do).
 * windowEndsAt/windowClosed them 2026-11-09 (cua so danh gia, quyet dinh nguoi dung): windowEndsAt la
 * han chot gui danh gia (completedAt + review_window_days), windowClosed = true khi da qua han - sau do
 * khong gui duoc nua (RVW-409-REVIEW_WINDOW_EXPIRED). Ca hai null/false neu booking chua COMPLETED.
 */
public record ReviewPairView(ReviewView mine, ReviewView theirs, Instant windowEndsAt, boolean windowClosed) {
}
