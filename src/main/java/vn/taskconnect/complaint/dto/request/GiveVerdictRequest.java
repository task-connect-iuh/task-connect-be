package vn.taskconnect.complaint.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import vn.taskconnect.complaint.api.VerdictType;

/** Admin ket luan 1 khieu nai dang ARBITRATION - POST /admin/complaints/{id}/verdict. */
public record GiveVerdictRequest(
        @NotNull VerdictType verdictType,
        @PositiveOrZero Long refundAmount,
        @NotBlank String reason,
        Integer sanctionDays
) {
}
