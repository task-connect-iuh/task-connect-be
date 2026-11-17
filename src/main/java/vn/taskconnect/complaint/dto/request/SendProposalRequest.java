package vn.taskconnect.complaint.dto.request;

import jakarta.validation.constraints.PositiveOrZero;
import java.util.List;

/**
 * De xuat so tien hoan - POST /complaints/{id}/proposals. isRedoOffer/reworkItems them
 * 2026-11-09 - khi true day la de xuat "lam lai, khong hoan tien" (amount bi ignore o service),
 * reworkItems bat buoc khong rong.
 */
public record SendProposalRequest(
        @PositiveOrZero long amount,
        String note,
        boolean isRedoOffer,
        List<String> reworkItems
) {
}
