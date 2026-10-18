package vn.taskconnect.review.dto.request;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import java.util.List;

/** Yeu cau gui 1 danh gia (UC15) - score bat buoc 1-5, comment va tags (tag nhanh da chon) deu tuy chon. */
public record SubmitReviewRequest(@NotNull @Min(1) @Max(5) Integer score, String comment, List<String> tags) {
}
