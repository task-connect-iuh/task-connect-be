package vn.taskconnect.complaint.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import java.util.List;
import vn.taskconnect.complaint.api.VerdictType;

/**
 * Admin ket luan 1 khieu nai dang ARBITRATION - POST /admin/complaints/{id}/verdict.
 * reworkDeadlineDays/reworkItems them 2026-11-09 - bat buoc (service tu validate) khi
 * verdictType == REQUIRE_REDO, bi ignore cho 2 verdictType khac.
 */
public record GiveVerdictRequest(
        @NotNull VerdictType verdictType,
        @PositiveOrZero Long refundAmount,
        @NotBlank String reason,
        Integer sanctionDays,
        Integer reworkDeadlineDays,
        List<String> reworkItems
) {
}
