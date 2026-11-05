package vn.taskconnect.complaint.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import java.util.UUID;
import vn.taskconnect.complaint.api.ComplaintOutcome;
import vn.taskconnect.complaint.api.ComplaintReason;

/** Du lieu Poster mo 1 khieu nai moi - POST /complaints. */
public record FileComplaintRequest(
        @NotNull UUID bookingId,
        @NotNull ComplaintReason reason,
        @NotBlank String description,
        @NotNull ComplaintOutcome requestedOutcome,
        @Positive Long requestedAmount,
        @NotNull UUID refundBankAccountId
) {
}
