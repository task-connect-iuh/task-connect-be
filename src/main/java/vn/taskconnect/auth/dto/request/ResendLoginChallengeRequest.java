package vn.taskconnect.auth.dto.request;

import jakarta.validation.constraints.NotBlank;

/** Gui lai ma OTP dang nhap buoc 2. */
public record ResendLoginChallengeRequest(@NotBlank String challengeToken) {
}
