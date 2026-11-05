package vn.taskconnect.complaint.dto.request;

import jakarta.validation.constraints.PositiveOrZero;

/** De xuat so tien hoan - POST /complaints/{id}/proposals. */
public record SendProposalRequest(
        @PositiveOrZero long amount,
        String note
) {
}
