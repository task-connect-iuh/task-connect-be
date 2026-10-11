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
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.crypto.password.PasswordEncoder;
import vn.taskconnect.auth.api.AccountStatus;
import vn.taskconnect.auth.dto.request.LoginRequest;
import vn.taskconnect.auth.dto.response.TokenResponse;
import vn.taskconnect.auth.entity.AuthAccount;
import vn.taskconnect.auth.repository.AuthAccountRepository;
import vn.taskconnect.auth.repository.AuthAccountRoleRepository;
import vn.taskconnect.auth.repository.AuthEmailChangeTokenRepository;
import vn.taskconnect.auth.repository.AuthEmailVerificationTokenRepository;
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
    private final Clock clock = Clock.fixed(FIXED_NOW, ZoneOffset.UTC);

    private final AuthService service = new AuthService(
            accountRepository,
            accountRoleRepository,
            refreshTokenRepository,
            mock(AuthEmailVerificationTokenRepository.class),
            mock(AuthPasswordResetTokenRepository.class),
            mock(AuthEmailChangeTokenRepository.class),
            passwordEncoder,
            mock(JwtTokenProvider.class),
            mock(GoogleTokenVerifierService.class),
            mock(FirebaseTokenVerifierService.class),
            new JwtProperties("test-secret", 15, 15, false),
            new AdminProperties(SUPER_ADMIN_EMAIL),
            mock(UserFacade.class),
            mock(ApplicationEventPublisher.class),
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

        TokenResponse tokens = service.login(new LoginRequest(PHONE, PASSWORD));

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

        TokenResponse tokens = service.login(new LoginRequest(EMAIL, PASSWORD));

        assertThat(tokens.needsPhoneVerification()).isTrue();
    }

    @Test
    void should_returnNeedsPhoneVerificationFalse_when_accountHasVerifiedPhone() {
        AuthAccount account = activeAccountWithVerifiedPhone();
        when(accountRepository.findByEmail(EMAIL)).thenReturn(Optional.of(account));
        when(passwordEncoder.matches(PASSWORD, "hash")).thenReturn(true);

        TokenResponse tokens = service.login(new LoginRequest(EMAIL, PASSWORD));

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
}
