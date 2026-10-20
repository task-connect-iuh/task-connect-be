package vn.taskconnect.review.api;

import java.util.List;
import java.util.UUID;
import vn.taskconnect.review.api.dto.ReviewPairView;
import vn.taskconnect.review.api.dto.ReviewView;

/**
 * Be mat cong khai duy nhat cua module Review. Module khac chi duoc goi qua day, cam import
 * entity trong {@code review.entity} hoac inject repository cua module Review. Dot toi gian
 * (2026-10-07, quyet dinh nguoi dung) - khong co quy trinh kiem duyet noi dung, khong co diem
 * uy tin tong hop (OQ-06 con MO), chi dung du de "tuong tac that" giua Poster/Tasker sau khi
 * giai ngan.
 */
public interface ReviewFacade {

    /**
     * Gui 1 danh gia cho application nay - reviewerAccountId PHAI la Poster hoac Tasker cua
     * booking gan voi application (nem FORBIDDEN neu khong), booking PHAI dang COMPLETED (nem
     * TASK_NOT_COMPLETED neu chua), chua tung gui danh gia nao cho application nay (nem
     * RVW-409-ALREADY_REVIEWED neu goi lan 2). Neu ben kia (reviewee) da gui danh gia truoc do,
     * CONG KHAI CA HAI ngay trong cung loi goi nay (xem Javadoc ReviewVisibilityStatus). tags co
     * the rong/null neu khong chon tag nhanh nao (V65, tach khoi comment tu do).
     */
    ReviewView submit(UUID applicationId, UUID reviewerAccountId, int score, String comment, List<String> tags);

    /**
     * Cap danh gia cua 1 application tu goc nhin cua viewerAccountId - xem Javadoc
     * ReviewPairView. Nem FORBIDDEN neu viewerAccountId khong phai Poster/Tasker cua booking
     * gan voi application nay (chan xem truoc "theirs" cua nguoi khong lien quan khi da
     * PUBLISHED).
     */
    ReviewPairView findForApplication(UUID applicationId, UUID viewerAccountId);
}
