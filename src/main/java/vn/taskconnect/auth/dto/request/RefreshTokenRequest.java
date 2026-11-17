package vn.taskconnect.auth.dto.request;

/**
 * Refresh token goc gui qua body, dung cho ca /auth/refresh va /auth/logout - truoc het
 * cho mobile (X-App: mobile), vi RN fetch khong co cookie jar dung duoc nen phai tu luu
 * token trong expo-secure-store roi gui lai thu cong. Web (admin/client) KHONG gui body
 * nay, van dua hoan toan vao cookie httpOnly - controller doc cookie TRUOC, body nay chi
 * la fallback. refreshToken duoc phep null (khong @NotBlank): mobile co the goi logout()
 * khi da mat token cuc bo, van phai la no-op thay vi 400. Xem OQ-14, docs/OPEN-QUESTIONS.md.
 */
public record RefreshTokenRequest(String refreshToken) {
}
