package vn.taskconnect.auth.dto;

import vn.taskconnect.auth.dto.response.TokenResponse;
import vn.taskconnect.auth.dto.response.TwoFactorChallengeResponse;

/**
 * Ket qua dang nhap bang mat khau: hoac cap token ngay (tokens != null), hoac can buoc 2 OTP email vi tai khoan bat
 * xac thuc hai lop (challenge != null) - dung 1 trong 2 khac null.
 */
public record LoginResult(TokenResponse tokens, TwoFactorChallengeResponse challenge) {

    /** Dang nhap xong ngay, co token. */
    public static LoginResult ofTokens(TokenResponse tokens) {
        return new LoginResult(tokens, null);
    }

    /** Can buoc 2 OTP email. */
    public static LoginResult ofChallenge(TwoFactorChallengeResponse challenge) {
        return new LoginResult(null, challenge);
    }
}
