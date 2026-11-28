package vn.taskconnect.review.controller;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import java.util.UUID;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import vn.taskconnect.booking.api.BookingFacade;
import vn.taskconnect.booking.api.dto.PosterPerformance;
import vn.taskconnect.booking.api.dto.TaskerPerformance;
import vn.taskconnect.common.response.ApiResponse;
import vn.taskconnect.complaint.api.ComplaintFacade;
import vn.taskconnect.review.api.ReputationRole;
import vn.taskconnect.review.api.ReviewFacade;
import vn.taskconnect.review.dto.response.MyReputationResponse;
import vn.taskconnect.security.jwt.AuthenticatedPrincipal;

/**
 * Endpoint doc diem uy tin va chi so hieu suat (OQ-06, 2026-11-09; /me/performance them 2026-11-10). Tu 2026-11-11 (yeu cau
 * nguoi dung: Tasker bam avatar Poster de xem ho so cong khai cua Poster) them 2 endpoint theo accountId de man xem ho so
 * nguoi khac hien diem + so viec hoan tat - chi can da dang nhap, cung muc lo voi GET /users/{accountId}. Khong
 * @PreAuthorize theo role - tai khoan nao cung co diem cua minh.
 */
@RestController
@RequestMapping("/api/v1/reviews/reputation")
public class ReputationController {

    private final ReviewFacade reviewFacade;
    private final BookingFacade bookingFacade;
    private final ComplaintFacade complaintFacade;

    public ReputationController(ReviewFacade reviewFacade, BookingFacade bookingFacade, ComplaintFacade complaintFacade) {
        this.reviewFacade = reviewFacade;
        this.bookingFacade = bookingFacade;
        this.complaintFacade = complaintFacade;
    }

    /**
     * Ghep openComplaintsCount THAT (qua ComplaintFacade) vao PosterPerformance tra tu
     * BookingFacade (luon la 0 o do, tranh circular bean dependency Booking<->Complaint) -
     * 2026-11-28, the UY TIN CHI TRA.
     */
    private PosterPerformance withOpenComplaints(PosterPerformance base, UUID posterId) {
        return new PosterPerformance(base.completedCount(), base.bookedCount(), base.onTimePayoutRatePercent(),
                base.avgPayoutHours(), complaintFacade.countOpenComplaintsForPoster(posterId));
    }

    /**
     * Tinh lai completionRatePercent THAT (qua ComplaintFacade) cho TaskerPerformance tra tu
     * BookingFacade (o do la gia tri tam, luon = 100, tranh circular bean dependency Booking<->
     * Complaint) - 2026-11-28, doi dinh nghia sang "% hoan thanh khong bi khieu nai".
     */
    private TaskerPerformance withComplaintAdjustedCompletion(TaskerPerformance base, UUID taskerId) {
        if (base.completedCount() == 0) {
            return new TaskerPerformance(0, null, base.onTimeRatePercent());
        }
        long complaints = complaintFacade.countComplaintsAgainstTasker(taskerId);
        long successful = Math.max(base.completedCount() - complaints, 0);
        int rate = (int) Math.round(successful * 100.0 / base.completedCount());
        return new TaskerPerformance(base.completedCount(), rate, base.onTimeRatePercent());
    }

    /** Diem uy tin cua tai khoan dang goi, tach theo vai Tasker/Poster - xem Javadoc ReviewFacade.getReputation(). */
    @GetMapping("/me")
    public ApiResponse<MyReputationResponse> getMine(@AuthenticationPrincipal AuthenticatedPrincipal principal) {
        return ApiResponse.ok(new MyReputationResponse(
                reviewFacade.getReputation(principal.accountId(), ReputationRole.TASKER),
                reviewFacade.getReputation(principal.accountId(), ReputationRole.POSTER)));
    }

    /**
     * Chi so hieu suat khi lam Tasker cua tai khoan dang goi: so viec hoan tat, % hoan tat, % dung gio (ho so cong
     * khai phia Tasker) - dinh nghia xem Javadoc TaskerPerformance.
     */
    @GetMapping("/me/performance")
    public ApiResponse<TaskerPerformance> getMyPerformance(@AuthenticationPrincipal AuthenticatedPrincipal principal) {
        return ApiResponse.ok(withComplaintAdjustedCompletion(bookingFacade.getTaskerPerformance(principal.accountId()),
                principal.accountId()));
    }

    /** So viec da hoan tat khi lam Poster cua tai khoan dang goi (ho so cong khai phia Poster) - xem Javadoc PosterPerformance. */
    @GetMapping("/me/poster-performance")
    public ApiResponse<PosterPerformance> getMyPosterPerformance(@AuthenticationPrincipal AuthenticatedPrincipal principal) {
        return ApiResponse.ok(withOpenComplaints(bookingFacade.getPosterPerformance(principal.accountId()), principal.accountId()));
    }

    /** Diem uy tin cua MOT TAI KHOAN BAT KY (tach theo vai) - man xem ho so cong khai cua nguoi khac. */
    @GetMapping("/{accountId}")
    public ApiResponse<MyReputationResponse> getOf(@PathVariable UUID accountId) {
        return ApiResponse.ok(new MyReputationResponse(
                reviewFacade.getReputation(accountId, ReputationRole.TASKER),
                reviewFacade.getReputation(accountId, ReputationRole.POSTER)));
    }

    /** Chi so hieu suat khi lam Tasker cua MOT TAI KHOAN BAT KY - man Poster xem ho so cong khai cua Tasker (vd tu khung chat). */
    @GetMapping("/{accountId}/performance")
    public ApiResponse<TaskerPerformance> getPerformanceOf(@PathVariable UUID accountId) {
        return ApiResponse.ok(withComplaintAdjustedCompletion(bookingFacade.getTaskerPerformance(accountId), accountId));
    }

    /** So viec hoan tat khi lam Poster cua MOT TAI KHOAN BAT KY - man Tasker xem ho so cong khai cua Poster. */
    @GetMapping("/{accountId}/poster-performance")
    public ApiResponse<PosterPerformance> getPosterPerformanceOf(@PathVariable UUID accountId) {
        return ApiResponse.ok(withOpenComplaints(bookingFacade.getPosterPerformance(accountId), accountId));
    }
}
