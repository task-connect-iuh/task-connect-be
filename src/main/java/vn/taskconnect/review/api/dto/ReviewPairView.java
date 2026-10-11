package vn.taskconnect.review.api.dto;

/**
 * Cap danh gia cua 1 application tu goc nhin cua 1 nguoi xem cu the (xem ReviewFacade.
 * findForApplication()) - mine luon thay duoc (du dang HIDDEN), theirs CHI khac null khi da
 * PUBLISHED (ca hai ben deu da gui).
 */
public record ReviewPairView(ReviewView mine, ReviewView theirs) {
}
