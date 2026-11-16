package vn.taskconnect.chat.dto.response;

import java.util.UUID;
import vn.taskconnect.chat.api.CallSignalType;

/**
 * Tin bao hieu cuoc goi server day toi 1 tai khoan qua "/user/queue/call". fromAccountId/fromName la ben phat sinh tin
 * (null voi tin do server tu phat: BUSY/UNAVAILABLE/MISSED); payload la SDP/ICE candidate cho OFFER/ANSWER/CANDIDATE.
 */
public record CallPushMessage(
        CallSignalType type,
        UUID applicationId,
        UUID callId,
        UUID fromAccountId,
        String fromName,
        String payload
) {
}
