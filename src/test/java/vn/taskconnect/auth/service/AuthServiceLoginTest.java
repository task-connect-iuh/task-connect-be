package vn.taskconnect.auth.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.crypto.password.PasswordEncoder;
import vn.taskconnect.auth.api.AccountStatus;
import vn.taskconnect.auth.api.event.LoginOtpRequestedEvent;
import vn.taskconnect.auth.dto.ClientInfo;
import vn.taskconnect.auth.dto.LoginResult;
import vn.taskconnect.auth.dto.request.LoginRequest;
import vn.taskconnect.auth.dto.request.VerifyLoginChallengeRequest;
import vn.taskconnect.auth.dto.response.TokenResponse;
import vn.taskconnect.auth.entity.AuthAccount;
import vn.taskconnect.auth.entity.AuthLoginChallenge;
import vn.taskconnect.auth.entity.AuthRefreshToken;
import vn.taskconnect.auth.repository.AuthAccountRepository;
import vn.taskconnect.auth.repository.AuthAccountRoleRepository;
import vn.taskconnect.auth.repository.AuthEmailChangeTokenRepository;
import vn.taskconnect.auth.repository.AuthEmailVerificationTokenRepository;
import vn.taskconnect.auth.repository.AuthLoginChallengeRepository;
import vn.taskconnect.auth.repository.AuthPasswordResetTokenRepository;
import vn.taskconnect.auth.repository.AuthRefreshTokenRepository;
import vn.taskconnect.common.exception.BusinessException;
import vn.taskconnect.common.exception.ErrorCode;
import vn.taskconnect.security.AdminProperties;
import vn.taskconnect.security.firebase.FirebaseTokenVerifierService;
import vn.taskconnect.security.google.GoogleTokenVerifierService;
import vn.taskconnect.security.jwt.JwtProperties;
import vn.taskconnect.security.jwt.JwtTokenProvider;
import vn.taskconnect.user.api.UserFacade;

/**
 * Unit test thuan tuy (khong DB, khong Spring context) cho AuthService.login()/refresh() -
 * tap trung vao 2 thay doi moi: dang nhap bang email HOAC so dien thoai, va
 * TokenResponse.needsPhoneVerification tinh lai tu account.getPhoneVerifiedAt() tren MOI lan
 * cap token thay vi chi dung mot lan luc "lan dang nhap dau tien" (firstLogin cu).
 */
class AuthServiceLoginTest {

    private static final String SUPER_ADMIN_EMAIL = "super-admin@taskconnect.vn";
    private static final Instant FIXED_NOW = Instant.parse("2026-10-06T10:00:00Z");
    private static final String EMAIL = "khanh@example.com";
    private static final String PHONE = "0912345678";
    private static final String PASSWORD = "Matkhau@123";

    private final AuthAccountRepository accountRepository = mock(AuthAccountRepository.class);
    private final AuthAccountRoleRepository accountRoleRepository = mock(AuthAccountRoleRepository.class);
    private final PasswordEncoder passwordEncoder = mock(PasswordEncoder.class);
    private final AuthRefreshTokenRepository refreshTokenRepository = mock(AuthRefreshTokenRepository.class);
    private final AuthLoginChallengeRepository loginChallengeRepository = mock(AuthLoginChallengeRepository.class);
    private final ApplicationEventPublisher eventPublisher = mock(ApplicationEventPublisher.class);
    private final Clock clock = Clock.fixed(FIXED_NOW, ZoneOffset.UTC);

    private final AuthService service = new AuthService(
            accountRepository,
            accountRoleRepository,
            refreshTokenRepository,
            mock(AuthEmailVerificationTokenRepository.class),
            mock(AuthPasswordResetTokenRepository.class),
            mock(AuthEmailChangeTokenRepository.class),
            loginChallengeRepository,
            passwordEncoder,
            mock(JwtTokenProvider.class),
            mock(GoogleTokenVerifierService.class),
            mock(FirebaseTokenVerifierService.class),
            new JwtProperties("test-secret", 15, 15, false),
            new AdminProperties(SUPER_ADMIN_EMAIL),
            mock(UserFacade.class),
            eventPublisher,
            clock);

    private AuthAccount activeAccountWithUnverifiedPhone() {
        AuthAccount account = new AuthAccount(UUID.randomUUID(), EMAIL, PHONE, "hash", AccountStatus.ACTIVE, FIXED_NOW);
        return account;
    }

    private AuthAccount activeAccountWithVerifiedPhone() {
        AuthAccount account = new AuthAccount(UUID.randomUUID(), EMAIL, null, "hash", AccountStatus.ACTIVE, FIXED_NOW);
        account.updatePhone(PHONE, FIXED_NOW, FIXED_NOW);
        return account;
    }

    @Test
    void should_findAccountByEmail_when_identifierIsNotPhoneShaped() {
        AuthAccount account = activeAccountWithVerifiedPhone();
        when(accountRepository.findByEmail(EMAIL)).thenReturn(Optional.of(account));
        when(passwordEncoder.matches(PASSWORD, "hash")).thenReturn(true);

        service.login(new LoginRequest(EMAIL, PASSWORD));

        verify(accountRepository).findByEmail(EMAIL);
        verify(accountRepository, never()).findByPhone(any());
    }

    @Test
    void should_findAccountByPhone_when_identifierIsLocalPhoneFormat() {
        AuthAccount account = activeAccountWithVerifiedPhone();
        when(accountRepository.findByPhone(PHONE)).thenReturn(Optional.of(account));
        when(passwordEncoder.matches(PASSWORD, "hash")).thenReturn(true);

        TokenResponse tokens = service.login(new LoginRequest(PHONE, PASSWORD)).tokens();

        verify(accountRepository).findByPhone(PHONE);
        verify(accountRepository, never()).findByEmail(any());
        assertThat(tokens.needsPhoneVerification()).isFalse();
    }

    @Test
    void should_rejectWithInvalidCredentials_when_noAccountMatchesIdentifier() {
        when(accountRepository.findByPhone(PHONE)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.login(new LoginRequest(PHONE, PASSWORD)))
                .isInstanceOf(BusinessException.class)
                .extracting(ex -> ((BusinessException) ex).errorCode())
                .isEqualTo(ErrorCode.INVALID_CREDENTIALS);
    }

    @Test
    void should_returnNeedsPhoneVerificationTrue_when_accountHasNoVerifiedPhone() {
        AuthAccount account = activeAccountWithUnverifiedPhone();
        when(accountRepository.findByEmail(EMAIL)).thenReturn(Optional.of(account));
        when(passwordEncoder.matches(PASSWORD, "hash")).thenReturn(true);

        TokenResponse tokens = service.login(new LoginRequest(EMAIL, PASSWORD)).tokens();

        assertThat(tokens.needsPhoneVerification()).isTrue();
    }

    @Test
    void should_returnNeedsPhoneVerificationFalse_when_accountHasVerifiedPhone() {
        AuthAccount account = activeAccountWithVerifiedPhone();
        when(accountRepository.findByEmail(EMAIL)).thenReturn(Optional.of(account));
        when(passwordEncoder.matches(PASSWORD, "hash")).thenReturn(true);

        TokenResponse tokens = service.login(new LoginRequest(EMAIL, PASSWORD)).tokens();

        assertThat(tokens.needsPhoneVerification()).isFalse();
    }

    @Test
    void should_recomputeNeedsPhoneVerificationFromAccount_when_refreshing() {
        AuthAccount account = activeAccountWithUnverifiedPhone();
        UUID accountId = account.getId();
        var storedToken = mock(vn.taskconnect.auth.entity.AuthRefreshToken.class);
        when(storedToken.getAccountId()).thenReturn(accountId);
        when(storedToken.getRevokedAt()).thenReturn(null);
        when(storedToken.getExpiresAt()).thenReturn(FIXED_NOW.plusSeconds(3600));
        when(refreshTokenRepository.findByTokenHashForUpdate(any())).thenReturn(Optional.of(storedToken));
        when(accountRepository.findById(accountId)).thenReturn(Optional.of(account));

        TokenResponse tokens = service.refresh("raw-refresh-token");

        // refresh() khong con hardcode needsPhoneVerification=false nhu firstLogin truoc day -
        // phai phan anh dung trang thai CHUA xac minh SDT cua account vua doc tu DB.
        assertThat(tokens.needsPhoneVerification()).isTrue();
    }

    @Test
    void should_returnChallengeWithoutTokens_when_twoFactorEnabled() {
        AuthAccount account = activeAccountWithVerifiedPhone();
        account.setTwoFactorEnabled(true, FIXED_NOW);
        when(accountRepository.findByEmail(EMAIL)).thenReturn(Optional.of(account));
        when(passwordEncoder.matches(PASSWORD, "hash")).thenReturn(true);
        when(passwordEncoder.encode(any())).thenReturn("otp-hash");

        LoginResult result = service.login(new LoginRequest(EMAIL, PASSWORD));

        assertThat(result.tokens()).isNull();
        assertThat(result.challenge().twoFactorRequired()).isTrue();
        assertThat(result.challenge().maskedEmail()).isEqualTo("kh***@example.com");
        verify(loginChallengeRepository).save(any(AuthLoginChallenge.class));
        verify(eventPublisher).publishEvent(any(LoginOtpRequestedEvent.class));
        // Chua qua buoc 2 thi chua tinh la dang nhap thanh cong.
        assertThat(account.getLastLoginAt()).isNull();
    }

    @Test
    void should_issueTokens_when_loginChallengeOtpMatches() {
        AuthAccount account = activeAccountWithVerifiedPhone();
        AuthLoginChallenge challenge = new AuthLoginChallenge(UUID.randomUUID(), account.getId(), "c-hash",
                "otp-hash", FIXED_NOW.plusSeconds(300), FIXED_NOW);
        when(loginChallengeRepository.findByChallengeHashForUpdate(any())).thenReturn(Optional.of(challenge));
        when(passwordEncoder.matches("123456", "otp-hash")).thenReturn(true);
        when(accountRepository.findById(account.getId())).thenReturn(Optional.of(account));

        TokenResponse tokens = service.verifyLoginChallenge(
                new VerifyLoginChallengeRequest("raw-challenge", "123456"), ClientInfo.UNKNOWN);

        assertThat(tokens).isNotNull();
        assertThat(challenge.isUsable(FIXED_NOW)).isFalse();
        assertThat(account.getLastLoginAt()).isEqualTo(FIXED_NOW);
    }

    @Test
    void should_rejectExpiredChallenge_when_verifyingLoginOtp() {
        AuthLoginChallenge challenge = new AuthLoginChallenge(UUID.randomUUID(), UUID.randomUUID(), "c-hash",
                "otp-hash", FIXED_NOW.minusSeconds(1), FIXED_NOW.minusSeconds(301));
        when(loginChallengeRepository.findByChallengeHashForUpdate(any())).thenReturn(Optional.of(challenge));

        assertThatThrownBy(() -> service.verifyLoginChallenge(
                new VerifyLoginChallengeRequest("raw-challenge", "123456"), ClientInfo.UNKNOWN))
                .isInstanceOf(BusinessException.class)
                .extracting(ex -> ((BusinessException) ex).errorCode())
                .isEqualTo(ErrorCode.INVALID_LOGIN_CHALLENGE);
    }

    @Test
    void should_notRevokeOtherSessions_when_remotelyRevokedTokenIsReused() {
        AuthRefreshToken stored = new AuthRefreshToken(UUID.randomUUID(), UUID.randomUUID(), "h",
                FIXED_NOW.plusSeconds(3600), FIXED_NOW);
        stored.revoke(FIXED_NOW, AuthRefreshToken.RevokedReason.REMOTE);
        when(refreshTokenRepository.findByTokenHashForUpdate(any())).thenReturn(Optional.of(stored));

        assertThatThrownBy(() -> service.refresh("raw-refresh-token"))
                .isInstanceOf(BusinessException.class)
                .extracting(ex -> ((BusinessException) ex).errorCode())
                .isEqualTo(ErrorCode.INVALID_REFRESH_TOKEN);
        verify(refreshTokenRepository, never()).findByAccountIdAndRevokedAtIsNull(any());
    }

    @Test
    void should_revokeAllSessions_when_rotatedTokenIsReused() {
        UUID accountId = UUID.randomUUID();
        AuthRefreshToken stored = new AuthRefreshToken(UUID.randomUUID(), accountId, "h",
                FIXED_NOW.plusSeconds(3600), FIXED_NOW);
        stored.revoke(FIXED_NOW, AuthRefreshToken.RevokedReason.ROTATED);
        AuthRefreshToken other = new AuthRefreshToken(UUID.randomUUID(), accountId, "h2",
                FIXED_NOW.plusSeconds(3600), FIXED_NOW);
        when(refreshTokenRepository.findByTokenHashForUpdate(any())).thenReturn(Optional.of(stored));
        when(refreshTokenRepository.findByAccountIdAndRevokedAtIsNull(accountId)).thenReturn(List.of(other));

        assertThatThrownBy(() -> service.refresh("raw-refresh-token")).isInstanceOf(BusinessException.class);
        assertThat(other.getRevokedReason()).isEqualTo(AuthRefreshToken.RevokedReason.REUSE);
    }
}
