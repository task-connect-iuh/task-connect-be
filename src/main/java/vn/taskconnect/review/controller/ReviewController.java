package vn.taskconnect.review.controller;

import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import vn.taskconnect.common.response.ApiResponse;
import vn.taskconnect.review.api.ReviewFacade;
import vn.taskconnect.review.api.dto.ReviewPairView;
import vn.taskconnect.review.api.dto.ReviewView;
import vn.taskconnect.review.dto.request.SubmitReviewRequest;
import vn.taskconnect.security.jwt.AuthenticatedPrincipal;

/**
 * Endpoint danh gia hai chieu (UC15, module Review toi gian - 2026-10-07). Dat duoi
 * /api/v1/tasks/applications/{id}/reviews, cung quy uoc voi cac endpoint "Chi phi phat sinh"/
 * "Booking" da co trong TaskApplicationController - khong @PreAuthorize theo role rieng (ca
 * Poster va Tasker cua application deu goi duoc, kiem tra quyen o chinh ReviewFacade qua
 * actingAccountId, cung nguyen tac voi getPriceHistory/getExtraCostSummary).
 */
@RestController
@RequestMapping("/api/v1/tasks/applications/{applicationId}/reviews")
public class ReviewController {

    private final ReviewFacade reviewFacade;

    public ReviewController(ReviewFacade reviewFacade) {
        this.reviewFacade = reviewFacade;
    }

    /** Gui 1 danh gia cho application nay - xem Javadoc ReviewFacade.submit(). */
    @PostMapping
    public ApiResponse<ReviewView> submit(@AuthenticationPrincipal AuthenticatedPrincipal principal,
            @PathVariable UUID applicationId, @Valid @RequestBody SubmitReviewRequest request) {
        return ApiResponse.ok(
                reviewFacade.submit(applicationId, principal.accountId(), request.score(), request.comment(),
                        request.tags()),
                "Đã gửi đánh giá.");
    }

    /** Cap danh gia cua application nay tu goc nhin tai khoan dang goi - xem Javadoc ReviewFacade.findForApplication(). */
    @GetMapping
    public ApiResponse<ReviewPairView> get(@AuthenticationPrincipal AuthenticatedPrincipal principal,
            @PathVariable UUID applicationId) {
        return ApiResponse.ok(reviewFacade.findForApplication(applicationId, principal.accountId()));
    }
}
