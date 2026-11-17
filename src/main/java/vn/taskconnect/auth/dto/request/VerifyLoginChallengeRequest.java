package vn.taskconnect.auth.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

/** Buoc 2 dang nhap: challengeToken tu TwoFactorChallengeResponse + ma OTP 6 so gui qua email. */
public record VerifyLoginChallengeRequest(
        @NotBlank String challengeToken,
        @NotBlank @Pattern(regexp = "\\d{6}", message = "Mã xác minh gồm 6 chữ số.") String otp
) {
}
