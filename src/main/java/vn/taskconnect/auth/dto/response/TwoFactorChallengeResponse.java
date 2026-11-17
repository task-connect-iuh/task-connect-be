package vn.taskconnect.auth.dto.response;

/**
 * Tra ve tu POST /auth/login khi tai khoan bat xac thuc hai lop - chua co token nao. FE hien buoc nhap OTP roi goi
 * POST /auth/login/two-factor voi challengeToken nay.
 *
 * @param twoFactorRequired     luon true - FE dung co nay de phan biet voi TokenResponse
 * @param challengeToken        chuoi ngau nhien dinh danh thu thach (server chi luu hash)
 * @param maskedEmail           email da che (vd kh***@gmail.com) de nguoi dung biet ma gui toi dau
 * @param expiresInSeconds      thoi han cua ma vua gui
 * @param resendCooldownSeconds so giay phai cho truoc khi gui lai ma
 */
public record TwoFactorChallengeResponse(
        boolean twoFactorRequired,
        String challengeToken,
        String maskedEmail,
        long expiresInSeconds,
        long resendCooldownSeconds
) {
}
