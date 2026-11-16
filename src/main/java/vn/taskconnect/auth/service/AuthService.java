package vn.taskconnect.auth.service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.taskconnect.auth.api.AccountRole;
import vn.taskconnect.auth.api.AccountStatus;
import vn.taskconnect.auth.api.event.EmailChangeNewOtpRequestedEvent;
import vn.taskconnect.auth.api.event.EmailChangeOldOtpRequestedEvent;
import vn.taskconnect.auth.api.event.EmailChangedEvent;
import vn.taskconnect.auth.api.event.EmailVerificationRequestedEvent;
import vn.taskconnect.auth.api.event.LoginOtpRequestedEvent;
import vn.taskconnect.auth.api.event.PasswordChangedEvent;
import vn.taskconnect.auth.api.event.PasswordResetRequestedEvent;
import vn.taskconnect.auth.dto.ClientInfo;
import vn.taskconnect.auth.dto.LoginResult;
import vn.taskconnect.auth.dto.request.ChangePasswordRequest;
import vn.taskconnect.auth.dto.request.CheckPhoneRequest;
import vn.taskconnect.auth.dto.request.ForgotPasswordRequest;
import vn.taskconnect.auth.dto.request.GoogleLoginRequest;
import vn.taskconnect.auth.dto.request.GrantAdminRoleRequest;
import vn.taskconnect.auth.dto.request.LoginRequest;
import vn.taskconnect.auth.dto.request.RegisterRequest;
import vn.taskconnect.auth.dto.request.RequestNewEmailRequest;
import vn.taskconnect.auth.dto.request.ResendVerificationRequest;
import vn.taskconnect.auth.dto.request.ResetPasswordRequest;
import vn.taskconnect.auth.dto.request.RevokeAdminRoleRequest;
import vn.taskconnect.auth.dto.request.UpdatePhoneRequest;
import vn.taskconnect.auth.dto.request.UpdateLoginAlertRequest;
import vn.taskconnect.auth.dto.request.UpdateTwoFactorRequest;
import vn.taskconnect.auth.dto.request.VerifyEmailChangeOtpRequest;
import vn.taskconnect.auth.dto.request.VerifyEmailRequest;
import vn.taskconnect.auth.dto.request.VerifyLoginChallengeRequest;
import vn.taskconnect.auth.dto.response.ForgotPasswordResponse;
import vn.taskconnect.auth.dto.response.ResendVerificationResponse;
import vn.taskconnect.auth.dto.response.SecuritySettingsResponse;
import vn.taskconnect.auth.dto.response.TokenResponse;
import vn.taskconnect.auth.dto.response.TwoFactorChallengeResponse;
import vn.taskconnect.auth.entity.AuthAccount;
import vn.taskconnect.auth.entity.AuthAccountRole;
import vn.taskconnect.auth.entity.AuthEmailChangeToken;
import vn.taskconnect.auth.entity.AuthEmailVerificationToken;
import vn.taskconnect.auth.entity.AuthLoginChallenge;
import vn.taskconnect.auth.entity.AuthPasswordResetToken;
import vn.taskconnect.auth.entity.AuthRefreshToken;
import vn.taskconnect.auth.entity.AuthRefreshToken.RevokedReason;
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
import vn.taskconnect.security.firebase.FirebasePhoneProfile;
import vn.taskconnect.security.firebase.FirebaseTokenVerifierService;
import vn.taskconnect.security.google.GoogleProfile;
import vn.taskconnect.security.google.GoogleTokenVerifierService;
import vn.taskconnect.security.jwt.JwtProperties;
import vn.taskconnect.security.jwt.JwtTokenProvider;
import vn.taskconnect.user.api.UserFacade;

/**
 * Nghiep vu dang ky, dang nhap, refresh, logout va xac minh email cua module Auth.
 */
@Service
public class AuthService {

    private static final Logger log = LoggerFactory.getLogger(AuthService.class);

    /**
     * TODO: cac nguong nay phai doc tu admin.system_parameters (xem
     * .claude/rules/02-source-of-truth.md - "Ngưỡng nghiệp vụ không bao giờ hardcode").
     * Hardcode tam vi module Admin chua duoc tao, da thong nhat voi nguoi dung trong
     * phien lam viec ngay tao file nay. Chuyen sang doc tu DB ngay khi Admin co bang nay.
     */
    private static final int MAX_FAILED_LOGIN_ATTEMPTS = 5;
    private static final Duration LOCK_DURATION = Duration.ofMinutes(15);

    /**
     * TODO: cung ly do TODO tren - hardcode tam, da thong nhat voi nguoi dung.
     */
    private static final Duration OTP_TTL = Duration.ofMinutes(5);
    private static final Duration OTP_RESEND_COOLDOWN = Duration.ofSeconds(60);
    private static final int MAX_OTP_ATTEMPTS = 5;
    private static final int OTP_BOUND = 1_000_000;

    /**
     * Dang so dien thoai dia phuong Viet Nam (0xxxxxxxxx, 10 so) - khop dung PHONE_PATTERN o
     * PhoneVerificationFlow.tsx ben FE. Dung de nhan dien dinh danh dang nhap la email hay
     * SDT truoc khi chon tim theo findByEmail hay findByPhone, xem login().
     */
    private static final Pattern LOCAL_PHONE_PATTERN = Pattern.compile("^0\\d{9}$");

    private final AuthAccountRepository accountRepository;
    private final AuthAccountRoleRepository accountRoleRepository;
    private final AuthRefreshTokenRepository refreshTokenRepository;
    private final AuthEmailVerificationTokenRepository verificationTokenRepository;
    private final AuthPasswordResetTokenRepository passwordResetTokenRepository;
    private final AuthEmailChangeTokenRepository emailChangeTokenRepository;
    private final AuthLoginChallengeRepository loginChallengeRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtTokenProvider tokenProvider;
    private final UserFacade userFacade;
    private final GoogleTokenVerifierService googleTokenVerifier;
    private final FirebaseTokenVerifierService firebaseTokenVerifier;
    private final ApplicationEventPublisher eventPublisher;
    private final Clock clock;
    private final Duration refreshTokenTtl;
    private final String superAdminEmail;
    private final SecureRandom secureRandom = new SecureRandom();

    public AuthService(AuthAccountRepository accountRepository, AuthAccountRoleRepository accountRoleRepository,
            AuthRefreshTokenRepository refreshTokenRepository,
            AuthEmailVerificationTokenRepository verificationTokenRepository,
            AuthPasswordResetTokenRepository passwordResetTokenRepository,
            AuthEmailChangeTokenRepository emailChangeTokenRepository,
            AuthLoginChallengeRepository loginChallengeRepository, PasswordEncoder passwordEncoder,
            JwtTokenProvider tokenProvider, GoogleTokenVerifierService googleTokenVerifier,
            FirebaseTokenVerifierService firebaseTokenVerifier,
            JwtProperties jwtProperties, AdminProperties adminProperties, UserFacade userFacade,
            ApplicationEventPublisher eventPublisher, Clock clock) {
        this.accountRepository = accountRepository;
        this.accountRoleRepository = accountRoleRepository;
        this.refreshTokenRepository = refreshTokenRepository;
        this.verificationTokenRepository = verificationTokenRepository;
        this.passwordResetTokenRepository = passwordResetTokenRepository;
        this.emailChangeTokenRepository = emailChangeTokenRepository;
        this.loginChallengeRepository = loginChallengeRepository;
        this.passwordEncoder = passwordEncoder;
        this.tokenProvider = tokenProvider;
        this.userFacade = userFacade;
        this.googleTokenVerifier = googleTokenVerifier;
        this.firebaseTokenVerifier = firebaseTokenVerifier;
        this.eventPublisher = eventPublisher;
        this.clock = clock;
        this.refreshTokenTtl = Duration.ofDays(jwtProperties.refreshTokenTtlDays());
        this.superAdminEmail = normalizeEmail(adminProperties.superAdminEmail());
    }

    /**
     * Check-then-insert o duoi khong du chong race condition (2 request dang ky cung email
     * gan nhu dong thoi). UNIQUE constraint tren auth_accounts.email/phone (xem
     * V1__create_auth_tables.sql) la lop chan cuoi cung - saveAndFlush() de bat duoc
     * DataIntegrityViolationException ngay tai day va convert thanh loi nghiep vu ro rang,
     * thay vi de lo loi DB tho hoac roi vao COMMON-409-DATA_CONFLICT chung chung.
     *
     * <p>Khong cap token o day: tai khoan vua tao dang UNVERIFIED, va login() gio chan
     * hoan toan trang thai nay - cap token ngay luc dang ky se cho phep dung app ma khong
     * can xac minh email, di nguoc quyet dinh chan UNVERIFIED. Nguoi dung phai xac minh OTP
     * roi tu dang nhap that qua login().
     */
    @Transactional
    public void register(RegisterRequest request) {
        if (request.roles().contains(AccountRole.ADMIN)) {
            throw new BusinessException(ErrorCode.VALIDATION_FAILED, "Không thể tự đăng ký vai trò Admin.");
        }
        if (!request.password().equals(request.confirmPassword())) {
            throw new BusinessException(ErrorCode.VALIDATION_FAILED, "Mật khẩu xác nhận không khớp.");
        }

        String email = normalizeEmail(request.email());

        if (accountRepository.existsByEmail(email)) {
            throw new BusinessException(ErrorCode.EMAIL_EXISTS);
        }

        Instant now = clock.instant();
        // phone khong con thu thap luc dang ky (quyet dinh da chot) - nguoi dung bat buoc xac
        // minh so dien thoai qua Firebase Phone Auth truoc khi vao duoc he thong, xem
        // PhoneVerificationGatePage.tsx ben FE va issueTokens()/TokenResponse.needsPhoneVerification duoi day.
        AuthAccount account = new AuthAccount(UUID.randomUUID(), email, null,
                passwordEncoder.encode(request.password()), AccountStatus.UNVERIFIED, now);
        try {
            accountRepository.saveAndFlush(account);
        } catch (DataIntegrityViolationException ex) {
            throw duplicateAccountError(ex);
        }

        for (AccountRole role : request.roles()) {
            accountRoleRepository.save(new AuthAccountRole(UUID.randomUUID(), account.getId(), role, now));
        }

        userFacade.createInitialProfile(account.getId(), request.fullName().trim());

        issueAndDispatchVerificationOtp(account, now);
    }

    /**
     * Dang nhap hoac dang ky tai khoan moi bang Google (ID token cua Google Identity
     * Services, xem 16-api-contract.md - khong dung Authorization Code redirect flow, khong
     * can Client Secret). Uu tien tim theo google_id (da tung dang nhap Google truoc do);
     * khong co thi tim theo email - trung mot tai khoan mat khau cu thi KHONG tu lien ket
     * ngam dinh, nem loi rieng de FE hoi lai nguoi dung qua man xac nhan kieu GitHub roi goi
     * confirmGoogleLink(); khong trung ai ca thi tao tai khoan moi, vao thang ACTIVE (bo qua
     * OTP vi Google da tu xac thuc email truoc khi phat token).
     */
    @Transactional(noRollbackFor = BusinessException.class)
    public TokenResponse loginWithGoogle(GoogleLoginRequest request) {
        return loginWithGoogle(request, ClientInfo.UNKNOWN);
    }

    /**
     * Nhu loginWithGoogle(request), kem thong tin thiet bi cho phien moi (V109). Khong qua buoc OTP 2 lop du tai
     * khoan co bat: Google vua tu xac thuc chinh email do, gui them OTP vao cung hop thu khong tang bao mat.
     */
    @Transactional(noRollbackFor = BusinessException.class)
    public TokenResponse loginWithGoogle(GoogleLoginRequest request, ClientInfo client) {
        GoogleProfile profile = googleTokenVerifier.verify(request.idToken());
        if (!profile.emailVerified()) {
            throw new BusinessException(ErrorCode.GOOGLE_EMAIL_NOT_VERIFIED);
        }

        Optional<AuthAccount> byGoogleId = accountRepository.findByGoogleId(profile.googleId());
        if (byGoogleId.isPresent()) {
            return signInGoogleAccount(byGoogleId.get(), client);
        }

        String email = normalizeEmail(profile.email());
        if (accountRepository.findByEmail(email).isPresent()) {
            throw new BusinessException(ErrorCode.GOOGLE_LINK_CONFIRMATION_REQUIRED);
        }

        return createGoogleAccount(email, profile.googleId(), profile.name(), client);
    }

    /**
     * Xac nhan gan google_id vao mot tai khoan mat khau da co san, chi chay sau khi nguoi
     * dung dong y o man hoi lai o FE (khac loginWithGoogle(): buoc nay CHAC CHAN lien ket,
     * khong nem GOOGLE_LINK_CONFIRMATION_REQUIRED nua). Verify lai token tu dau thay vi tai
     * su dung ket qua cua lan goi loginWithGoogle() truoc do - khong tin tuong gia tri cache
     * o FE giua 2 lan goi.
     */
    @Transactional(noRollbackFor = BusinessException.class)
    public TokenResponse confirmGoogleLink(GoogleLoginRequest request) {
        return confirmGoogleLink(request, ClientInfo.UNKNOWN);
    }

    /** Nhu confirmGoogleLink(request), kem thong tin thiet bi cho phien moi (V109). */
    @Transactional(noRollbackFor = BusinessException.class)
    public TokenResponse confirmGoogleLink(GoogleLoginRequest request, ClientInfo client) {
        GoogleProfile profile = googleTokenVerifier.verify(request.idToken());
        if (!profile.emailVerified()) {
            throw new BusinessException(ErrorCode.GOOGLE_EMAIL_NOT_VERIFIED);
        }

        AuthAccount account = accountRepository.findByEmail(normalizeEmail(profile.email()))
                .orElseThrow(() -> new BusinessException(ErrorCode.ACCOUNT_NOT_FOUND));

        account.linkGoogleId(profile.googleId(), clock.instant());
        accountRepository.save(account);

        return signInGoogleAccount(account, client);
    }

    /**
     * Kiem tra trang thai roi cap token cho mot tai khoan Google da xac dinh duoc danh
     * tinh (da co google_id khop san, hoac vua duoc confirmGoogleLink() gan xong) - dung
     * chung cho ca 2 truong hop, cung dieu kien chan SUSPENDED/LOCKED nhu login() thuong.
     */
    private TokenResponse signInGoogleAccount(AuthAccount account, ClientInfo client) {
        Instant now = clock.instant();
        if (account.getStatus() == AccountStatus.SUSPENDED) {
            throw new BusinessException(ErrorCode.ACCOUNT_SUSPENDED);
        }
        if (account.isLocked(now)) {
            throw new BusinessException(ErrorCode.ACCOUNT_LOCKED);
        }

        account.recordSuccessfulLogin(now);
        accountRepository.save(account);

        return issueTokens(account, rolesOf(account.getId()), client, null);
    }

    /**
     * Tao tai khoan Google moi (chua tung dang nhap Google, khong trung email ai ca), gan du
     * 2 role TASK_POSTER + TASKER giong register() (quyet dinh da chot: tai khoan tu dang ky
     * luon mang ca 2 vai tro), roi cap token ngay - khong qua OTP.
     *
     * <p>Tao luon ho so ban dau (createInitialProfile) giong register(), dung claim "name"
     * cua Google (xem GoogleProfile/GoogleTokenVerifierService) lam fullName neu Google co
     * tra ve; fallback ve email khi claim nay null/rong (token phat voi scope thu hep) - nguoi
     * dung van sua lai ten tren trang Ho so duoc sau do.
     *
     * <p>Goi recordSuccessfulLogin() ngay tai day de ghi nhan lastLoginAt/reset
     * failedLoginCount giong moi duong cap token khac, dam bao nhat quan cho lan dang nhap
     * Google KE TIEP. needsPhoneVerification cua TokenResponse khong phu thuoc gia tri nay -
     * tai khoan moi tao luon co phone null nen issueTokens() tu tra ve true, bat buoc di qua
     * cong xac minh SDT ngay sau khi tao tai khoan.
     */
    private TokenResponse createGoogleAccount(String email, String googleId, String name, ClientInfo client) {
        Instant now = clock.instant();
        AuthAccount account = AuthAccount.createFromGoogle(UUID.randomUUID(), email, googleId, now);
        try {
            accountRepository.saveAndFlush(account);
        } catch (DataIntegrityViolationException ex) {
            throw duplicateAccountError(ex);
        }

        for (AccountRole role : List.of(AccountRole.TASK_POSTER, AccountRole.TASKER)) {
            accountRoleRepository.save(new AuthAccountRole(UUID.randomUUID(), account.getId(), role, now));
        }

        String fullName = (name != null && !name.isBlank()) ? name.trim() : email;
        userFacade.createInitialProfile(account.getId(), fullName);
        account.recordSuccessfulLogin(now);
        accountRepository.save(account);

        return issueTokens(account, rolesOf(account.getId()), client, null);
    }

    /**
     * Dang nhap chi thanh cong voi tai khoan da ACTIVE - chan UNVERIFIED (chua xac minh
     * email), LOCKED (dang trong thoi gian khoa) va SUSPENDED. Quyet dinh sua doi tu cho
     * phep UNVERIFIED dang nhap sang chan hoan toan da xac nhan voi nguoi dung.
     *
     * <p>Mat khau duoc kiem TRUOC khi bao EMAIL_NOT_VERIFIED (khac thu tu cu: truoc day
     * UNVERIFIED bi chan ngay sau khi tim thay tai khoan, khong can dung mat khau) - da
     * thong nhat voi nguoi dung: chi ai nhap dung mat khau moi duoc dua sang man xac minh
     * OTP, tranh truong hop biet email nguoi khac (dang UNVERIFIED) la du de tu kich hoat
     * gui lai OTP va tiep can man xac minh ma khong can biet mat khau that. He qua: sai
     * mat khau tren tai khoan UNVERIFIED gio cung duoc tinh vao failed_login_count/khoa
     * tai khoan giong het tai khoan ACTIVE, thay vi bo qua hoan toan nhu truoc.
     *
     * <p>{@code noRollbackFor}: nhanh sai mat khau luu failed_login_count roi nem
     * BusinessException ngay sau - mac dinh Spring se rollback ca thay doi do, khien
     * so lan sai khong bao gio duoc ghi nhan that va tai khoan khong bao gio bi khoa.
     *
     * <p>Dinh danh dang nhap (request.email()) nhan ca email hoac so dien thoai da xac minh -
     * nhan dien qua looksLikePhone() roi tim bang repository tuong ung, xem LoginRequest
     * javadoc. Khong phan biet 2 nhanh nay trong thong bao loi: ca hai cung chi tra
     * AUTH-401-INVALID_CREDENTIALS khi khong tim thay, giong tinh than "khong lo tai khoan
     * nao ton tai" da ap dung cho email.
     */
    @Transactional(noRollbackFor = BusinessException.class)
    public LoginResult login(LoginRequest request) {
        return login(request, ClientInfo.UNKNOWN);
    }

    /**
     * Nhu login(request), kem thong tin thiet bi cho phien moi (V109). Tai khoan bat xac thuc hai lop: dung mat khau
     * xong KHONG cap token ma tao thu thach + gui OTP qua email (LoginResult.challenge), nguoi dung doi token that o
     * verifyLoginChallenge(). lastLoginAt/failedLoginCount chi ghi nhan "dang nhap thanh cong" sau khi qua buoc 2.
     */
    @Transactional(noRollbackFor = BusinessException.class)
    public LoginResult login(LoginRequest request, ClientInfo client) {
        String identifier = request.email().trim();
        AuthAccount account = (looksLikePhone(identifier)
                ? accountRepository.findByPhone(identifier)
                : accountRepository.findByEmail(normalizeEmail(identifier)))
                .orElseThrow(() -> new BusinessException(ErrorCode.INVALID_CREDENTIALS));

        Instant now = clock.instant();
        if (account.getStatus() == AccountStatus.SUSPENDED) {
            throw new BusinessException(ErrorCode.ACCOUNT_SUSPENDED);
        }
        if (account.isLocked(now)) {
            throw new BusinessException(ErrorCode.ACCOUNT_LOCKED);
        }
        if (!passwordEncoder.matches(request.password(), account.getPasswordHash())) {
            account.registerFailedLogin(now, MAX_FAILED_LOGIN_ATTEMPTS, LOCK_DURATION);
            accountRepository.save(account);
            // Khong tra thong diep rieng theo so lan sai (vd "con N lan thu"): tai khoan
            // khong ton tai thi khong co failedLoginCount de dem, message se khac nhau giua
            // 2 truong hop va lo ngay email nao da dang ky - xem PROGRESS.md muc kiem chung
            // "khong lo email nao da dang ky". Canh bao truoc-khoa hien o FE, dua tren so
            // lan submit sai lien tiep tai form, khong dua vao phan hoi backend.
            if (account.isLocked(now)) {
                throw new BusinessException(ErrorCode.ACCOUNT_LOCKED);
            }
            throw new BusinessException(ErrorCode.INVALID_CREDENTIALS);
        }
        if (account.getStatus() == AccountStatus.UNVERIFIED) {
            throw new BusinessException(ErrorCode.EMAIL_NOT_VERIFIED);
        }

        if (account.isTwoFactorEnabled()) {
            return LoginResult.ofChallenge(startLoginChallenge(account, now));
        }

        account.recordSuccessfulLogin(now);
        accountRepository.save(account);

        return LoginResult.ofTokens(issueTokens(account, rolesOf(account.getId()), client, null));
    }

    /**
     * Tao thu thach buoc 2 + gui OTP qua email (publish trong transaction dang mo cua login(), listener chay
     * AFTER_COMMIT nhu moi OTP khac). Tra challengeToken dang tho cho FE, DB chi giu hash.
     */
    private TwoFactorChallengeResponse startLoginChallenge(AuthAccount account, Instant now) {
        String rawChallenge = randomToken();
        String otp = generateOtp();
        loginChallengeRepository.save(new AuthLoginChallenge(UUID.randomUUID(), account.getId(), hash(rawChallenge),
                passwordEncoder.encode(otp), now.plus(OTP_TTL), now));
        eventPublisher.publishEvent(new LoginOtpRequestedEvent(account.getId(), account.getEmail(), otp, OTP_TTL));
        return new TwoFactorChallengeResponse(true, rawChallenge, maskEmail(account.getEmail()),
                OTP_TTL.toSeconds(), OTP_RESEND_COOLDOWN.toSeconds());
    }

    /**
     * Buoc 2 dang nhap: doi challengeToken + OTP email lay token that. Sai qua MAX_OTP_ATTEMPTS lan thi dot thu
     * thach, phai dang nhap lai tu mat khau. noRollbackFor giong verifyEmail() - nhanh sai ma phai luu duoc
     * attempt_count. Kiem tra lai trang thai tai khoan (co the vua bi khoa/dinh chi trong luc cho nhap ma).
     */
    @Transactional(noRollbackFor = BusinessException.class)
    public TokenResponse verifyLoginChallenge(VerifyLoginChallengeRequest request, ClientInfo client) {
        Instant now = clock.instant();
        AuthLoginChallenge challenge = loginChallengeRepository
                .findByChallengeHashForUpdate(hash(request.challengeToken()))
                .filter(found -> found.isUsable(now))
                .orElseThrow(() -> new BusinessException(ErrorCode.INVALID_LOGIN_CHALLENGE));

        if (!passwordEncoder.matches(request.otp(), challenge.getOtpHash())) {
            boolean burned = challenge.registerFailedAttempt(now, MAX_OTP_ATTEMPTS);
            loginChallengeRepository.save(challenge);
            throw new BusinessException(burned ? ErrorCode.TOO_MANY_LOGIN_OTP_ATTEMPTS : ErrorCode.INVALID_LOGIN_OTP);
        }

        AuthAccount account = accountRepository.findById(challenge.getAccountId())
                .orElseThrow(() -> new BusinessException(ErrorCode.INVALID_LOGIN_CHALLENGE));
        if (account.getStatus() == AccountStatus.SUSPENDED) {
            throw new BusinessException(ErrorCode.ACCOUNT_SUSPENDED);
        }
        if (account.isLocked(now)) {
            throw new BusinessException(ErrorCode.ACCOUNT_LOCKED);
        }

        challenge.markUsed(now);
        loginChallengeRepository.save(challenge);
        account.recordSuccessfulLogin(now);
        accountRepository.save(account);

        return issueTokens(account, rolesOf(account.getId()), client, null);
    }

    /**
     * Gui lai OTP dang nhap buoc 2 cho cung thu thach. Trong cooldown 60s thi bo qua im lang (giu ma dang co), giong
     * resendVerification(). Thu thach het han/da dung thi bao INVALID_LOGIN_CHALLENGE de FE dua ve form mat khau.
     */
    @Transactional
    public TwoFactorChallengeResponse resendLoginChallenge(String rawChallenge) {
        Instant now = clock.instant();
        AuthLoginChallenge challenge = loginChallengeRepository.findByChallengeHashForUpdate(hash(rawChallenge))
                .filter(found -> found.isUsable(now))
                .orElseThrow(() -> new BusinessException(ErrorCode.INVALID_LOGIN_CHALLENGE));
        AuthAccount account = accountRepository.findById(challenge.getAccountId())
                .orElseThrow(() -> new BusinessException(ErrorCode.INVALID_LOGIN_CHALLENGE));

        if (challenge.getOtpSentAt().plus(OTP_RESEND_COOLDOWN).isBefore(now)) {
            String otp = generateOtp();
            challenge.reissueOtp(passwordEncoder.encode(otp), now.plus(OTP_TTL), now);
            loginChallengeRepository.save(challenge);
            eventPublisher.publishEvent(new LoginOtpRequestedEvent(account.getId(), account.getEmail(), otp, OTP_TTL));
        }
        return new TwoFactorChallengeResponse(true, rawChallenge, maskEmail(account.getEmail()),
                OTP_TTL.toSeconds(), OTP_RESEND_COOLDOWN.toSeconds());
    }

    /** Trang thai bao mat cua chinh minh - man Cai dat -> Tai khoan & bao mat. */
    @Transactional(readOnly = true)
    public SecuritySettingsResponse getSecuritySettings(UUID accountId) {
        AuthAccount account = accountRepository.findById(accountId)
                .orElseThrow(() -> new BusinessException(ErrorCode.UNAUTHENTICATED));
        return new SecuritySettingsResponse(account.getEmail(), account.getPhone(),
                account.getPhoneVerifiedAt() != null, account.getPasswordHash() != null,
                account.getGoogleId() != null, account.isTwoFactorEnabled(), account.isLoginAlertEnabled(),
                account.getCreatedAt());
    }

    /**
     * Bat/tat email canh bao khi dang nhap tu thiet bi la (V110). Khong bat mat khau xac nhan (khac updateTwoFactor):
     * day khong doi thong tin dang nhap va tai khoan chi dang nhap bang Google khong co mat khau de hoi.
     */
    @Transactional
    public SecuritySettingsResponse updateLoginAlert(UUID accountId, UpdateLoginAlertRequest request) {
        AuthAccount account = accountRepository.findById(accountId)
                .orElseThrow(() -> new BusinessException(ErrorCode.UNAUTHENTICATED));
        account.setLoginAlertEnabled(request.enabled(), clock.instant());
        accountRepository.save(account);
        return getSecuritySettings(accountId);
    }

    /**
     * Bat/tat xac thuc hai lop qua email - ca bat lan tat deu bat buoc mat khau hien tai (tat 2FA la ha muc bao mat,
     * khong cho 1 phien bi chiem doat tu tat). Tai khoan chua co mat khau (tao bang Google) khong co duong dang nhap
     * mat khau nao de bao ve nen bao TWO_FACTOR_REQUIRES_PASSWORD.
     */
    @Transactional
    public SecuritySettingsResponse updateTwoFactor(UUID accountId, UpdateTwoFactorRequest request) {
        AuthAccount account = accountRepository.findById(accountId)
                .orElseThrow(() -> new BusinessException(ErrorCode.UNAUTHENTICATED));
        if (account.getPasswordHash() == null) {
            throw new BusinessException(ErrorCode.TWO_FACTOR_REQUIRES_PASSWORD);
        }
        if (!passwordEncoder.matches(request.currentPassword(), account.getPasswordHash())) {
            throw new BusinessException(ErrorCode.INVALID_CURRENT_PASSWORD);
        }
        account.setTwoFactorEnabled(request.enabled(), clock.instant());
        accountRepository.save(account);
        return getSecuritySettings(accountId);
    }

    /**
     * Xoay vong refresh token: thu hoi token cu, phat access token va refresh token moi.
     * {@code rawRefreshToken} den tu cookie httpOnly - null/blank nghia la client khong
     * gui kem cookie (het han o tang browser, bi xoa tay...), coi nhu phien khong hop le
     * thay vi de NullPointerException lot ra ngoai.
     *
     * <p>Reuse detection: token da bi revoke (da rotate qua roi hoac da bi logout) ma van
     * bi dem len day chi co the la do client dung ban cu (vd tab khac chua kip cap nhat
     * cookie) hoac do bi danh cap raw token tu truoc. Khong the phan biet chac chan 2 truong
     * hop nay, nen xu ly theo huong an toan: thu hoi toan bo phien con hieu luc khac cua tai
     * khoan, ep moi thiet bi (ke ca ke tan cong neu co) phai dang nhap lai bang mat khau
     * that. Tha lam phien nguoi dung that con hon de ke tan cong tiep tuc dung ngam session.
     *
     * <p>{@code noRollbackFor}: nhanh reuse detection o tren ghi nhan revoke roi moi throw
     * BusinessException ngay sau - mac dinh Spring se rollback ca thay doi do, khien token
     * khong bao gio thuc su bi thu hoi.
     *
     * <p>Dung {@code findByTokenHashForUpdate} (SELECT ... FOR UPDATE) thay vi
     * findByTokenHash thuong: chan race condition khi 2 request refresh cung token toi gan
     * nhu dong thoi (vd StrictMode goi effect 2 lan o FE) - neu khong khoa, ca hai co the
     * cung doc duoc trang thai "chua revoke" va cung rotate thanh cong, sinh 2 token con
     * hieu luc tu 1 token goc thay vi 1.
     */
    @Transactional(noRollbackFor = BusinessException.class)
    public TokenResponse refresh(String rawRefreshToken) {
        return refresh(rawRefreshToken, ClientInfo.UNKNOWN);
    }

    /**
     * Nhu refresh(raw), kem thong tin thiet bi (V109): token moi giu nguyen sessionId/thoi diem bat dau cua phien
     * cu, cap nhat IP. Reuse detection chi ap dung cho token bi thu hoi do XOAY VONG (ROTATED, hoac dong cu chua co
     * ly do) - token bi dang xuat chu dong (LOGOUT/REMOTE/PASSWORD) dem len chi bi tu choi, khong keo theo dang xuat
     * moi thiet bi khac (vd thiet bi vua bi chinh chu dang xuat tu xa tu dong refresh lai).
     */
    @Transactional(noRollbackFor = BusinessException.class)
    public TokenResponse refresh(String rawRefreshToken, ClientInfo client) {
        if (rawRefreshToken == null || rawRefreshToken.isBlank()) {
            throw new BusinessException(ErrorCode.INVALID_REFRESH_TOKEN);
        }

        AuthRefreshToken stored = refreshTokenRepository.findByTokenHashForUpdate(hash(rawRefreshToken))
                .orElseThrow(() -> new BusinessException(ErrorCode.INVALID_REFRESH_TOKEN));

        Instant now = clock.instant();

        if (stored.getRevokedAt() != null) {
            RevokedReason reason = stored.getRevokedReason();
            if (reason == null || reason == RevokedReason.ROTATED) {
                log.warn("Phat hien tai su dung refresh token da bi thu hoi - accountId={}, thu hoi toan bo phien",
                        stored.getAccountId());
                refreshTokenRepository.findByAccountIdAndRevokedAtIsNull(stored.getAccountId())
                        .forEach(token -> token.revoke(now, RevokedReason.REUSE));
            }
            throw new BusinessException(ErrorCode.INVALID_REFRESH_TOKEN);
        }

        if (stored.getExpiresAt().isBefore(now)) {
            throw new BusinessException(ErrorCode.INVALID_REFRESH_TOKEN);
        }

        AuthAccount account = accountRepository.findById(stored.getAccountId())
                .orElseThrow(() -> new BusinessException(ErrorCode.INVALID_REFRESH_TOKEN));

        stored.revoke(now, RevokedReason.ROTATED);

        // needsPhoneVerification duoc issueTokens() tinh lai TU DAU theo account vua doc tu DB
        // (khong hardcode false nhu firstLogin truoc day) - bat buoc de RoleGuard ben FE tiep
        // tuc chan nguoi dung chua xac minh SDT ngay ca qua vong xoay refresh token ngam (vd F5,
        // access token het han giua luc dang dung app), khong chi dung mot lan luc login.
        return issueTokens(account, rolesOf(account.getId()), client, stored);
    }

    /**
     * Thu hoi refresh token hien tai. Idempotent va khoan dung voi rawRefreshToken null
     * (client goi logout khi da khong con cookie) - khong bao loi, chi don gian khong co
     * gi de thu hoi.
     */
    @Transactional
    public void logout(String rawRefreshToken) {
        if (rawRefreshToken == null || rawRefreshToken.isBlank()) {
            return;
        }
        refreshTokenRepository.findByTokenHash(hash(rawRefreshToken))
                .ifPresent(token -> {
                    token.revoke(clock.instant(), RevokedReason.LOGOUT);
                    refreshTokenRepository.save(token);
                });
    }

    /**
     * Idempotent: tai khoan da ACTIVE nghia la nguoi dung bam xac minh lai (vd double-click)
     * - tra ve thanh cong, khong bao loi.
     *
     * <p>Tra cuu ma OTP dinh pham vi theo tai khoan (khong tra cuu toan cuc theo hash):
     * OTP 6 chu so chi co khong gian 10^6 gia tri, tra cuu toan cuc se cho phep ke tan cong
     * doan dai mot ma bat ky va khop trung ma cua bat ky tai khoan nao dang cho xac minh.
     *
     * <p>{@code noRollbackFor}: nhanh sai ma tang attempt_count roi nem BusinessException
     * ngay sau - dung bay da gap o login(). Day la lop chan brute-force chinh cho OTP,
     * mat no la mat luon gioi han 5 lan nhap sai.
     *
     * <p>Thu tu kiem tra: het han va so lan sai duoc kiem truoc, so sanh BCrypt (~100ms)
     * lam sau cung, de mot ma da het han/da bi dot khong ep server ton CPU vo ich.
     */
    @Transactional(noRollbackFor = BusinessException.class)
    public void verifyEmail(VerifyEmailRequest request) {
        AuthAccount account = accountRepository.findByEmail(normalizeEmail(request.email()))
                .orElseThrow(() -> new BusinessException(ErrorCode.INVALID_VERIFICATION_OTP));

        if (account.getStatus() == AccountStatus.ACTIVE) {
            return;
        }
        if (account.getStatus() != AccountStatus.UNVERIFIED) {
            throw new BusinessException(ErrorCode.INVALID_VERIFICATION_OTP);
        }

        Instant now = clock.instant();
        AuthEmailVerificationToken token = verificationTokenRepository
                .findFirstByAccountIdAndUsedAtIsNullOrderByCreatedAtDesc(account.getId())
                .orElseThrow(() -> new BusinessException(ErrorCode.INVALID_VERIFICATION_OTP));

        if (token.isExpired(now)) {
            throw new BusinessException(ErrorCode.EXPIRED_VERIFICATION_OTP);
        }

        if (!passwordEncoder.matches(request.otp(), token.getTokenHash())) {
            boolean burned = token.registerFailedAttempt(now, MAX_OTP_ATTEMPTS);
            verificationTokenRepository.save(token);
            throw new BusinessException(
                    burned ? ErrorCode.TOO_MANY_OTP_ATTEMPTS : ErrorCode.INVALID_VERIFICATION_OTP);
        }

        token.markUsed(now);
        verificationTokenRepository.save(token);

        account.activate(now);
        accountRepository.save(account);
    }

    /**
     * Khong bao gio bao loi khi email khong ton tai hoac da xac minh, tranh lo thong tin
     * email nao da dang ky (user enumeration). Cung vi ly do do, luon tra ve cung mot
     * {@link ResendVerificationResponse} bat ke email co ton tai, da xac minh, hay dang
     * trong thoi gian cooldown hay khong - phia frontend tu quan ly nut "gui lai" bang
     * dem nguoc 60 giay co dinh, khong dua vao noi dung phan hoi de biet con bao lau.
     *
     * <p>Vo hieu hoa moi ma cu chua dung truoc khi phat ma moi, tranh nhieu ma cung song
     * hieu luc cho cung mot tai khoan.
     */
    @Transactional
    public ResendVerificationResponse resendVerification(ResendVerificationRequest request) {
        Instant now = clock.instant();
        accountRepository.findByEmail(normalizeEmail(request.email()))
                .filter(account -> account.getStatus() == AccountStatus.UNVERIFIED)
                .ifPresent(account -> {
                    boolean withinCooldown = verificationTokenRepository
                            .findFirstByAccountIdAndUsedAtIsNullOrderByCreatedAtDesc(account.getId())
                            .map(latest -> latest.getCreatedAt().plus(OTP_RESEND_COOLDOWN).isAfter(now))
                            .orElse(false);
                    if (withinCooldown) {
                        return;
                    }

                    verificationTokenRepository.findByAccountIdAndUsedAtIsNull(account.getId())
                            .forEach(oldToken -> oldToken.markUsed(now));
                    issueAndDispatchVerificationOtp(account, now);
                });

        return new ResendVerificationResponse((int) OTP_RESEND_COOLDOWN.toSeconds());
    }

    /**
     * Khong bao gio bao loi khi email khong ton tai hay tai khoan dang SUSPENDED, tranh lo
     * thong tin email nao da dang ky (user enumeration) - cung ly do nhu resendVerification.
     * Khac resendVerification o dieu kien loc: ap dung cho moi trang thai tru SUSPENDED (tai
     * khoan bi dinh chi vinh vien khong tu phuc hoi duoc), khong rieng UNVERIFIED - nguoi
     * quen mat khau co the o bat ky trang thai nao khac.
     *
     * <p>Luon tra ve cung mot {@link ForgotPasswordResponse} bat ke nhanh nao o tren co
     * chay hay khong.
     */
    @Transactional
    public ForgotPasswordResponse forgotPassword(ForgotPasswordRequest request) {
        Instant now = clock.instant();
        accountRepository.findByEmail(normalizeEmail(request.email()))
                .filter(account -> account.getStatus() != AccountStatus.SUSPENDED)
                .ifPresent(account -> {
                    boolean withinCooldown = passwordResetTokenRepository
                            .findFirstByAccountIdAndUsedAtIsNullOrderByCreatedAtDesc(account.getId())
                            .map(latest -> latest.getCreatedAt().plus(OTP_RESEND_COOLDOWN).isAfter(now))
                            .orElse(false);
                    if (withinCooldown) {
                        return;
                    }

                    passwordResetTokenRepository.findByAccountIdAndUsedAtIsNull(account.getId())
                            .forEach(oldToken -> oldToken.markUsed(now));
                    issueAndDispatchPasswordResetOtp(account, now);
                });

        return new ForgotPasswordResponse((int) OTP_RESEND_COOLDOWN.toSeconds());
    }

    /**
     * Xac minh OTP quen mat khau va dat mat khau moi. Cung bay noRollbackFor nhu
     * verifyEmail - nhanh sai OTP tang attempt_count roi nem BusinessException ngay sau,
     * mac dinh Spring se rollback ca thay doi do neu thieu no.
     *
     * <p>Dat lai thanh cong thu hoi toan bo refresh token dang hieu luc cua tai khoan (dang
     * xuat khoi moi thiet bi) - da xac nhan voi nguoi dung, vi ly do dat lai mat khau
     * thuong la nghi ngo lo mat khau, phien cu (co the da bi ke tan cong chiem) khong nen
     * tiep tuc song.
     */
    @Transactional(noRollbackFor = BusinessException.class)
    public void resetPassword(ResetPasswordRequest request) {
        if (!request.newPassword().equals(request.confirmNewPassword())) {
            throw new BusinessException(ErrorCode.VALIDATION_FAILED, "Mật khẩu xác nhận không khớp.");
        }

        AuthAccount account = accountRepository.findByEmail(normalizeEmail(request.email()))
                .orElseThrow(() -> new BusinessException(ErrorCode.INVALID_RESET_OTP));

        Instant now = clock.instant();
        AuthPasswordResetToken token = passwordResetTokenRepository
                .findFirstByAccountIdAndUsedAtIsNullOrderByCreatedAtDesc(account.getId())
                .orElseThrow(() -> new BusinessException(ErrorCode.INVALID_RESET_OTP));

        if (token.isExpired(now)) {
            throw new BusinessException(ErrorCode.EXPIRED_RESET_OTP);
        }

        if (!passwordEncoder.matches(request.otp(), token.getTokenHash())) {
            boolean burned = token.registerFailedAttempt(now, MAX_OTP_ATTEMPTS);
            passwordResetTokenRepository.save(token);
            throw new BusinessException(
                    burned ? ErrorCode.TOO_MANY_RESET_OTP_ATTEMPTS : ErrorCode.INVALID_RESET_OTP);
        }

        token.markUsed(now);
        passwordResetTokenRepository.save(token);

        account.resetPassword(passwordEncoder.encode(request.newPassword()), now);
        accountRepository.save(account);

        refreshTokenRepository.findByAccountIdAndRevokedAtIsNull(account.getId())
                .forEach(refreshToken -> refreshToken.revoke(now, RevokedReason.PASSWORD));
        // Gui email canh bao "mat khau vua duoc doi" (2026-10-28) - phong truong hop khong phai chinh chu thuc hien.
        eventPublisher.publishEvent(new PasswordChangedEvent(account.getId(), account.getEmail()));
    }

    /**
     * Doi mat khau khi da dang nhap - khac resetPassword: xac minh quyen so huu bang chinh
     * mat khau hien tai, khong can OTP email. Thanh cong thu hoi toan bo refresh token dang
     * hieu luc cua tai khoan (dang xuat khoi moi thiet bi, ke ca phien hien tai) - cung ly do
     * bao mat nhu resetPassword: mat khau vua doi thi phien cu (dung mat khau cu de dang
     * nhap lai qua refresh token) khong nen tiep tuc song, nguoi dung tu dang nhap lai bang
     * mat khau moi.
     */
    @Transactional
    public void changePassword(UUID accountId, ChangePasswordRequest request) {
        if (!request.newPassword().equals(request.confirmNewPassword())) {
            throw new BusinessException(ErrorCode.VALIDATION_FAILED, "Mật khẩu xác nhận không khớp.");
        }

        AuthAccount account = accountRepository.findById(accountId)
                .orElseThrow(() -> new BusinessException(ErrorCode.UNAUTHENTICATED));

        if (!passwordEncoder.matches(request.currentPassword(), account.getPasswordHash())) {
            throw new BusinessException(ErrorCode.INVALID_CURRENT_PASSWORD);
        }

        Instant now = clock.instant();
        account.resetPassword(passwordEncoder.encode(request.newPassword()), now);
        accountRepository.save(account);

        refreshTokenRepository.findByAccountIdAndRevokedAtIsNull(accountId)
                .forEach(refreshToken -> refreshToken.revoke(now, RevokedReason.PASSWORD));
        // Gui email canh bao "mat khau vua duoc doi" (2026-10-28) - phong truong hop phien dang nhap bi chiem doat.
        eventPublisher.publishEvent(new PasswordChangedEvent(accountId, account.getEmail()));
    }

    /**
     * Doi so dien thoai cua chinh minh - PHAI xac minh qua Firebase Phone Auth truoc khi luu
     * (dao nguoc Decision Log #31 "chi kiem tra trung, khong validate dinh dang": tu nay bat
     * buoc chung minh quyen so huu qua OTP that/test-whitelist cua Firebase, khong con duong
     * ghi phone tu do nhu truoc). Khong bao gio tin request.phone() mot minh - luon doi chieu
     * voi claim phone_number cua chinh newFirebaseIdToken da verify, tranh truong hop token
     * hop le cho MOT so nhung request lai gui kem mot so khac. Idempotent: gui lai dung so
     * hien tai (da tung xac minh) thi bo qua, khong bao loi trung voi chinh minh.
     *
     * <p>Neu tai khoan DA CO so dien thoai duoc xac minh truoc do (doi so, khac lan dau them
     * so), bat buoc kem them oldFirebaseIdToken chung minh nguoi goi van con quyen so huu so
     * HIEN TAI - chan truong hop mot phien dang nhap bi chiem doat tu doi thang sang so cua ke
     * tan cong ma khong can chung minh gi voi so cu (cung tinh than "xac minh email cu truoc"
     * cua doi email, xem requestEmailChange()/verifyOldEmailForChange()). Khac doi email: day
     * KHONG dung OTP luu server (AuthEmailChangeToken) vi Firebase Phone Auth tu quan ly toan
     * bo vong doi OTP o phia client, nen chi can verify lai chinh idToken do qua Firebase Admin
     * SDK va doi chieu voi so dang luu trong DB, khong can bang rieng.
     */
    @Transactional
    public void updatePhone(UUID accountId, UpdatePhoneRequest request) {
        AuthAccount account = accountRepository.findById(accountId)
                .orElseThrow(() -> new BusinessException(ErrorCode.UNAUTHENTICATED));

        if (account.getPhone() != null && account.getPhoneVerifiedAt() != null) {
            String oldToken = request.oldFirebaseIdToken();
            if (oldToken == null || oldToken.isBlank()) {
                throw new BusinessException(ErrorCode.OLD_PHONE_NOT_VERIFIED);
            }
            FirebasePhoneProfile oldProfile = firebaseTokenVerifier.verify(oldToken);
            if (!oldProfile.phoneNumber().equals(toE164(account.getPhone()))) {
                throw new BusinessException(ErrorCode.OLD_PHONE_NOT_VERIFIED);
            }
        }

        FirebasePhoneProfile profile = firebaseTokenVerifier.verify(request.newFirebaseIdToken());
        String phone = normalizePhone(request.phone());
        if (phone == null || !profile.phoneNumber().equals(toE164(phone))) {
            throw new BusinessException(ErrorCode.PHONE_VERIFICATION_MISMATCH);
        }

        Instant now = clock.instant();
        if (phone.equals(account.getPhone()) && account.getPhoneVerifiedAt() != null) {
            return;
        }
        if (accountRepository.existsByPhoneAndIdNot(phone, accountId)) {
            throw new BusinessException(ErrorCode.PHONE_EXISTS);
        }

        account.updatePhone(phone, now, now);
        try {
            accountRepository.saveAndFlush(account);
        } catch (DataIntegrityViolationException ex) {
            throw new BusinessException(ErrorCode.PHONE_EXISTS);
        }
    }

    /**
     * Kiem tra so dien thoai da duoc tai khoan khac dung chua - goi truoc khi gui OTP Firebase
     * o buoc nhap so (PhoneVerificationFlow.tsx), de bao AUTH-409-PHONE_EXISTS ngay khi nguoi
     * dung vua go xong so thay vi phai doi den luc xac nhan OTP moi biet (cung tinh than
     * existsByEmail() trong requestNewEmailForChange() - check-som cho email). Khong thay the
     * check lai trong updatePhone(): so co the vua bi tai khoan khac dang ky trong luc nguoi
     * dung dang cho nhap OTP (race condition), updatePhone() van la nguon su that cuoi cung.
     */
    @Transactional(readOnly = true)
    public void checkPhoneAvailable(UUID accountId, CheckPhoneRequest request) {
        String phone = normalizePhone(request.phone());
        if (phone != null && accountRepository.existsByPhoneAndIdNot(phone, accountId)) {
            throw new BusinessException(ErrorCode.PHONE_EXISTS);
        }
    }

    /**
     * Buoc 1 cua luong doi email (goi lai duoc cho nut "Gui lai ma"): gui OTP toi email
     * HIEN TAI de xac minh quyen so huu truoc khi cho nhap email moi - xem
     * AuthEmailChangeToken javadoc. Khong validate email hien tai qua duoc phep doi hay
     * khong (khac han register/login), chi can dang dang nhap (isAuthenticated() o
     * controller) la du.
     *
     * <p>Cooldown 60s (OTP_RESEND_COOLDOWN) chong spam: goi lai trong luc dang cooldown se
     * bo qua hoan toan (khong xoa, khong tao token moi, khong gui mail) - GIU NGUYEN tien do
     * dang co (vd da xac minh email cu roi, dang o buoc nhap email moi), khong reset ve dau.
     */
    @Transactional
    public void requestEmailChange(UUID accountId) {
        Instant now = clock.instant();
        Optional<AuthEmailChangeToken> existing = emailChangeTokenRepository.findByAccountId(accountId);
        if (existing.isPresent() && existing.get().getCreatedAt().plus(OTP_RESEND_COOLDOWN).isAfter(now)) {
            return;
        }

        AuthAccount account = accountRepository.findById(accountId)
                .orElseThrow(() -> new BusinessException(ErrorCode.UNAUTHENTICATED));

        emailChangeTokenRepository.deleteByAccountId(accountId);

        String otp = generateOtp();
        emailChangeTokenRepository.save(new AuthEmailChangeToken(
                UUID.randomUUID(), accountId, passwordEncoder.encode(otp), now.plus(OTP_TTL), now));
        eventPublisher.publishEvent(new EmailChangeOldOtpRequestedEvent(accountId, account.getEmail(), otp, OTP_TTL));
    }

    /**
     * Buoc 2: xac minh OTP da gui toi email hien tai. Idempotent - da xac minh roi thi bo
     * qua, khong bao loi, cho phep FE goi lai an toan. Cung bay noRollbackFor nhu
     * verifyEmail() - nhanh sai OTP tang attempt_count roi nem BusinessException ngay sau.
     */
    @Transactional(noRollbackFor = BusinessException.class)
    public void verifyOldEmailForChange(UUID accountId, VerifyEmailChangeOtpRequest request) {
        AuthEmailChangeToken token = emailChangeTokenRepository.findByAccountId(accountId)
                .orElseThrow(() -> new BusinessException(ErrorCode.EMAIL_CHANGE_NOT_REQUESTED));
        if (token.isOldVerified()) {
            return;
        }

        Instant now = clock.instant();
        if (token.isOldOtpExpired(now)) {
            throw new BusinessException(ErrorCode.EXPIRED_EMAIL_CHANGE_OTP);
        }
        if (!passwordEncoder.matches(request.otp(), token.getOldOtpHash())) {
            boolean burned = token.registerOldFailedAttempt(MAX_OTP_ATTEMPTS);
            emailChangeTokenRepository.save(token);
            if (burned) {
                emailChangeTokenRepository.deleteByAccountId(accountId);
                throw new BusinessException(ErrorCode.TOO_MANY_EMAIL_CHANGE_OTP_ATTEMPTS);
            }
            throw new BusinessException(ErrorCode.INVALID_EMAIL_CHANGE_OTP);
        }

        token.markOldVerified(now);
        emailChangeTokenRepository.save(token);
    }

    /**
     * Buoc 3: da xac minh email hien tai xong, nhan email moi ung vien va gui OTP rieng toi
     * dia chi do (goi lai duoc cho nut "Gui lai ma" o buoc 4). Chan neu trung voi email hien
     * tai hoac da duoc tai khoan khac dung - tranh nguoi dung cho het thoi gian OTP roi moi
     * biet email khong dung duoc.
     *
     * <p>Cooldown 60s giong requestEmailChange() - goi lai trong luc dang cooldown thi bo
     * qua hoan toan, khong gui lai mail. Tinh moc gui gan nhat tu newOtpExpiresAt - OTP_TTL
     * (thoi diem OTP hien tai duoc sinh ra) vi entity khong luu rieng "new_otp_created_at".
     */
    @Transactional
    public void requestNewEmailForChange(UUID accountId, RequestNewEmailRequest request) {
        AuthEmailChangeToken token = emailChangeTokenRepository.findByAccountId(accountId)
                .orElseThrow(() -> new BusinessException(ErrorCode.EMAIL_CHANGE_NOT_REQUESTED));
        if (!token.isOldVerified()) {
            throw new BusinessException(ErrorCode.OLD_EMAIL_NOT_VERIFIED);
        }

        Instant now = clock.instant();
        if (token.getNewOtpExpiresAt() != null
                && token.getNewOtpExpiresAt().minus(OTP_TTL).plus(OTP_RESEND_COOLDOWN).isAfter(now)) {
            return;
        }

        AuthAccount account = accountRepository.findById(accountId)
                .orElseThrow(() -> new BusinessException(ErrorCode.UNAUTHENTICATED));
        String newEmail = normalizeEmail(request.newEmail());
        if (newEmail.equals(normalizeEmail(account.getEmail()))) {
            throw new BusinessException(ErrorCode.NEW_EMAIL_SAME_AS_CURRENT);
        }
        if (accountRepository.existsByEmail(newEmail)) {
            throw new BusinessException(ErrorCode.EMAIL_EXISTS);
        }

        String otp = generateOtp();
        token.challengeNewEmail(newEmail, passwordEncoder.encode(otp), now.plus(OTP_TTL));
        emailChangeTokenRepository.save(token);
        eventPublisher.publishEvent(new EmailChangeNewOtpRequestedEvent(accountId, newEmail, otp, OTP_TTL));
    }

    /**
     * Buoc 4 (cuoi): xac minh OTP da gui toi email moi - thanh cong thi thuc su doi
     * auth_accounts.email va phat EmailChangedEvent de Notification bao cho ca 2 dia chi.
     * Kiem tra existsByEmail them lan nua (khong chi luc requestNewEmailForChange): email
     * moi co the vua duoc tai khoan khac dang ky xong trong luc cho nhap OTP.
     */
    @Transactional(noRollbackFor = BusinessException.class)
    public void confirmEmailChange(UUID accountId, VerifyEmailChangeOtpRequest request) {
        AuthEmailChangeToken token = emailChangeTokenRepository.findByAccountId(accountId)
                .orElseThrow(() -> new BusinessException(ErrorCode.EMAIL_CHANGE_NOT_REQUESTED));
        if (token.getNewEmail() == null || token.getNewOtpHash() == null) {
            throw new BusinessException(ErrorCode.EMAIL_CHANGE_NOT_REQUESTED);
        }

        Instant now = clock.instant();
        if (token.isNewOtpExpired(now)) {
            throw new BusinessException(ErrorCode.EXPIRED_EMAIL_CHANGE_OTP);
        }
        if (!passwordEncoder.matches(request.otp(), token.getNewOtpHash())) {
            boolean burned = token.registerNewFailedAttempt(MAX_OTP_ATTEMPTS);
            emailChangeTokenRepository.save(token);
            if (burned) {
                emailChangeTokenRepository.deleteByAccountId(accountId);
                throw new BusinessException(ErrorCode.TOO_MANY_EMAIL_CHANGE_OTP_ATTEMPTS);
            }
            throw new BusinessException(ErrorCode.INVALID_EMAIL_CHANGE_OTP);
        }

        String newEmail = token.getNewEmail();
        if (accountRepository.existsByEmail(newEmail)) {
            throw new BusinessException(ErrorCode.EMAIL_EXISTS);
        }

        AuthAccount account = accountRepository.findById(accountId)
                .orElseThrow(() -> new BusinessException(ErrorCode.UNAUTHENTICATED));
        String oldEmail = account.getEmail();
        account.changeEmail(newEmail, now);
        try {
            accountRepository.saveAndFlush(account);
        } catch (DataIntegrityViolationException ex) {
            throw new BusinessException(ErrorCode.EMAIL_EXISTS);
        }

        emailChangeTokenRepository.deleteByAccountId(accountId);
        eventPublisher.publishEvent(new EmailChangedEvent(accountId, oldEmail, newEmail));
    }

    /**
     * Gan role ADMIN cho tai khoan co email trong request. Chi super-admin (tai khoan co
     * email khop app.admin.super-admin-email) duoc goi - kiem tra ngay tai day thay vi chi
     * dua vao @PreAuthorize("hasRole('ADMIN')") o controller, vi admin thuong cung mang
     * ROLE_ADMIN nhung khong duoc phep gan/thu hoi quyen cua tai khoan khac (xem
     * docs/PROGRESS-ADMIN-MODULE.md "Mo hinh phan quyen: mot super-admin duy nhat").
     */
    @Transactional
    public void grantAdminRole(UUID actorAccountId, GrantAdminRoleRequest request) {
        requireSuperAdmin(actorAccountId);

        AuthAccount target = accountRepository.findByEmail(normalizeEmail(request.email()))
                .orElseThrow(() -> new BusinessException(ErrorCode.ACCOUNT_NOT_FOUND));

        if (accountRoleRepository.existsByAccountIdAndRole(target.getId(), AccountRole.ADMIN)) {
            throw new BusinessException(ErrorCode.ROLE_ALREADY_GRANTED);
        }

        accountRoleRepository.save(
                new AuthAccountRole(UUID.randomUUID(), target.getId(), AccountRole.ADMIN, clock.instant()));
    }

    /**
     * Thu hoi role ADMIN cua tai khoan co email trong request. Chan cung neu dich la chinh
     * super-admin - tai khoan nay khong bao gio duoc phep mat role ADMIN qua endpoint, tranh
     * he thong tu khoa mat kha nang quan tri (xem quyet dinh da chot). Kiem tra bang so sanh
     * email truoc, khong can tra DB - nhanh hon va van dung ke ca super-admin tu doi email
     * cho chinh minh trong request truoc khi tim thay trong DB.
     */
    @Transactional
    public void revokeAdminRole(UUID actorAccountId, RevokeAdminRoleRequest request) {
        requireSuperAdmin(actorAccountId);

        String targetEmail = normalizeEmail(request.email());
        if (targetEmail.equals(superAdminEmail)) {
            throw new BusinessException(ErrorCode.CANNOT_REVOKE_SUPER_ADMIN);
        }

        AuthAccount target = accountRepository.findByEmail(targetEmail)
                .orElseThrow(() -> new BusinessException(ErrorCode.ACCOUNT_NOT_FOUND));

        long deleted = accountRoleRepository.deleteByAccountIdAndRole(target.getId(), AccountRole.ADMIN);
        if (deleted == 0) {
            throw new BusinessException(ErrorCode.ROLE_NOT_ASSIGNED);
        }
    }

    /**
     * Xac minh tai khoan dang goi la super-admin duy nhat, nhan dien bang email khop
     * app.admin.super-admin-email - khong dua vao role trong JWT vi admin thuong cung mang
     * ROLE_ADMIN nhung khong duoc phep thao tac 2 endpoint gan/thu hoi role.
     */
    private void requireSuperAdmin(UUID actorAccountId) {
        AuthAccount actor = accountRepository.findById(actorAccountId)
                .orElseThrow(() -> new BusinessException(ErrorCode.UNAUTHENTICATED));
        if (!normalizeEmail(actor.getEmail()).equals(superAdminEmail)) {
            throw new BusinessException(ErrorCode.NOT_SUPER_ADMIN);
        }
    }

    /**
     * Sinh ma OTP, luu duoi dang BCrypt roi publish su kien yeu cau gui mail. Publish
     * BAT BUOC nam trong transaction dang mo cua caller (register/resendVerification):
     * EmailVerificationRequestedListener dung @TransactionalEventListener(AFTER_COMMIT),
     * chi dang ky duoc khi co transaction dang chay, va chi thuc thi sau khi transaction
     * do commit thanh cong. Nho vay SMTP khong bao gio nam trong transaction nghiep vu.
     */
    private void issueAndDispatchVerificationOtp(AuthAccount account, Instant now) {
        String otp = generateOtp();
        verificationTokenRepository.save(new AuthEmailVerificationToken(
                UUID.randomUUID(), account.getId(), passwordEncoder.encode(otp), now.plus(OTP_TTL), now));
        eventPublisher.publishEvent(
                new EmailVerificationRequestedEvent(account.getId(), account.getEmail(), otp, OTP_TTL));
    }

    /**
     * Cung co che voi issueAndDispatchVerificationOtp, cho luong quen mat khau - xem
     * Javadoc do de biet ly do publish phai nam trong transaction dang mo.
     */
    private void issueAndDispatchPasswordResetOtp(AuthAccount account, Instant now) {
        String otp = generateOtp();
        passwordResetTokenRepository.save(new AuthPasswordResetToken(
                UUID.randomUUID(), account.getId(), passwordEncoder.encode(otp), now.plus(OTP_TTL), now));
        eventPublisher.publishEvent(
                new PasswordResetRequestedEvent(account.getId(), account.getEmail(), otp, OTP_TTL));
    }

    /**
     * SecureRandom#nextInt(int) dung rejection sampling nen phan bo deu voi moi bound -
     * bias chi xuat hien neu lay nextInt() % 1_000_000 hoac chia du tu nextBytes(), khong
     * lam nhu vay o day. Locale.ROOT bat buoc: %06d o mot so locale (vd ar) sinh chu so
     * khong phai ASCII.
     */
    String generateOtp() {
        return String.format(Locale.ROOT, "%06d", secureRandom.nextInt(OTP_BOUND));
    }

    /**
     * Phat access token + refresh token moi cho mot tai khoan, dung chung cho moi duong cap
     * token (login, Google, refresh). needsPhoneVerification tinh TU DAU tu
     * account.getPhoneVerifiedAt() ngay tai day - mot nguon su that duy nhat, khong nhan tham
     * so rieng tu caller, nen khong bao gio lech giua cac duong goi.
     */
    private TokenResponse issueTokens(AuthAccount account, Set<AccountRole> roles, ClientInfo client,
            AuthRefreshToken previous) {
        Instant now = clock.instant();
        ClientInfo info = client != null ? client : ClientInfo.UNKNOWN;
        // V109: refresh giu nguyen phien cu (sessionId + thoi diem dang nhap goc); thong tin thiet bi lay theo request
        // hien tai, thieu thi ke thua tu token truoc (vd request refresh khong gui X-Device-Name).
        UUID tokenId = UUID.randomUUID();
        UUID sessionId = previous != null ? previous.getSessionId() : tokenId;
        Instant sessionStartedAt = previous != null ? previous.getSessionStartedAt() : now;
        String app = firstNonBlank(info.app(), previous != null ? previous.getClientApp() : null);
        String deviceName = firstNonBlank(info.deviceName(), previous != null ? previous.getDeviceName() : null);
        String userAgent = firstNonBlank(info.userAgent(), previous != null ? previous.getUserAgent() : null);
        String ipAddress = firstNonBlank(info.ipAddress(), previous != null ? previous.getIpAddress() : null);

        Set<String> roleNames = roles.stream().map(Enum::name).collect(Collectors.toSet());
        String accessToken = tokenProvider.generateAccessToken(account.getId(), roleNames, sessionId);

        String rawRefreshToken = randomToken();
        AuthRefreshToken refreshToken = new AuthRefreshToken(tokenId, account.getId(), sessionId, sessionStartedAt,
                app, deviceName, userAgent, ipAddress, hash(rawRefreshToken), now.plus(refreshTokenTtl), now);
        refreshTokenRepository.save(refreshToken);

        if (previous == null) {
            // Phien dang nhap MOI (khong phai refresh) - AuthNewDeviceDetector kiem tra thiet bi la (V110).
            eventPublisher.publishEvent(new SessionStartedEvent(account.getId(), info, now));
        }

        boolean needsPhoneVerification = account.getPhoneVerifiedAt() == null;
        return new TokenResponse(accessToken, rawRefreshToken, "Bearer", tokenProvider.accessTokenTtlSeconds(),
                account.getId(), account.getStatus(), roles, needsPhoneVerification);
    }

    private Set<AccountRole> rolesOf(UUID accountId) {
        return accountRoleRepository.findByAccountId(accountId).stream()
                .map(AuthAccountRole::getRole)
                .collect(Collectors.toCollection(LinkedHashSet::new));
    }

    private String normalizeEmail(String email) {
        return email.trim().toLowerCase(Locale.ROOT);
    }

    /** Gia tri dau tien khong rong, null neu ca hai rong. */
    private static String firstNonBlank(String first, String second) {
        if (first != null && !first.isBlank()) {
            return first;
        }
        return (second != null && !second.isBlank()) ? second : null;
    }

    /** Che email de hien o buoc nhap OTP: "khanh@gmail.com" -> "kh***@gmail.com". */
    static String maskEmail(String email) {
        if (email == null) {
            return null;
        }
        int at = email.indexOf('@');
        if (at <= 0) {
            return "***";
        }
        String local = email.substring(0, at);
        String visible = local.length() <= 2 ? local.substring(0, 1) : local.substring(0, 2);
        return visible + "***" + email.substring(at);
    }

    /** True neu dinh danh dang nhap khop dang so dien thoai dia phuong (0xxxxxxxxx) - xem login(). */
    private boolean looksLikePhone(String identifier) {
        return LOCAL_PHONE_PATTERN.matcher(identifier).matches();
    }

    private String normalizePhone(String phone) {
        if (phone == null || phone.isBlank()) {
            return null;
        }
        return phone.trim();
    }

    /**
     * Quy doi so dang dia phuong (0xxxxxxxxx, dung PHONE_PATTERN ben FE) sang E.164
     * (+84xxxxxxxxx) - dang Firebase luon tra ve trong claim phone_number cua ID token, dung
     * de doi chieu voi request.phone() trong updatePhone(). Chi ho tro dau so Viet Nam (+84),
     * du pham vi tinh nang hien tai (xac minh so dien thoai qua whitelist Firebase de demo).
     */
    private String toE164(String localPhone) {
        return "+84" + localPhone.substring(1);
    }

    private BusinessException duplicateAccountError(DataIntegrityViolationException ex) {
        String message = ex.getMostSpecificCause().getMessage();
        if (message != null && message.toLowerCase(Locale.ROOT).contains("phone")) {
            return new BusinessException(ErrorCode.PHONE_EXISTS);
        }
        return new BusinessException(ErrorCode.EMAIL_EXISTS);
    }

    private String randomToken() {
        byte[] bytes = new byte[32];
        secureRandom.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    private String hash(String raw) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hashed = digest.digest(raw.getBytes(StandardCharsets.UTF_8));
            return Base64.getUrlEncoder().withoutPadding().encodeToString(hashed);
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 khong kha dung", ex);
        }
    }
}
