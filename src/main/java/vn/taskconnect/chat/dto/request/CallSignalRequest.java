package vn.taskconnect.chat.dto.request;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.UUID;
import vn.taskconnect.chat.api.CallSignalType;

/**
 * Mot tin bao hieu cuoc goi, dung cho POST /api/v1/chat/applications/{applicationId}/call/signal. callId do ben goi sinh
 * khi INVITE (UUID), moi tin sau mang cung callId. payload la JSON nguyen van cua SDP (OFFER/ANSWER) hoac ICE candidate
 * (CANDIDATE), server chi chuyen tiep, khong doc noi dung; null voi cac loai con lai.
 */
public record CallSignalRequest(
        @NotNull CallSignalType type,
        @NotNull UUID callId,
        @Size(max = 20000) String payload
) {
}
