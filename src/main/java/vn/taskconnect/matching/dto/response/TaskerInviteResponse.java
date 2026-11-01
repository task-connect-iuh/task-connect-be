package vn.taskconnect.matching.dto.response;

import java.time.Instant;
import java.util.UUID;
import vn.taskconnect.matching.api.TaskerInviteStatus;

/**
 * Mot loi moi nhin tu ca hai phia (Poster vua tao, hoac Tasker xem/phan hoi) - mirror
 * TaskApplicationResponse.java cua module Task. applicationId/checkoutUrl (moi, tich hop PayOS
 * thuc) CHI khac null tren ket qua cua accept() - applicationId de controller goi tiep
 * BookingFacade.requestEscrowCheckoutLink(), checkoutUrl do controller gan vao sau khi goi xong
 * (cung pattern voi ConfirmApplicationResponse.withCheckoutUrl()).
 */
public record TaskerInviteResponse(
        UUID id,
        UUID taskerId,
        String taskerName,
        String taskerAvatarUrl,
        TaskerInviteStatus status,
        Instant createdAt,
        Instant respondedAt,
        UUID applicationId,
        String checkoutUrl
) {
    /** Tra ve 1 ban sao kem checkoutUrl - dung boi controller sau khi goi requestEscrowCheckoutLink(). */
    public TaskerInviteResponse withCheckoutUrl(String checkoutUrl) {
        return new TaskerInviteResponse(id, taskerId, taskerName, taskerAvatarUrl, status, createdAt, respondedAt,
                applicationId, checkoutUrl);
    }
}
