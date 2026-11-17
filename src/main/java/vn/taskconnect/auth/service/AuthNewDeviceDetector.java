package vn.taskconnect.auth.service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.Set;
import java.util.UUID;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;
import vn.taskconnect.auth.api.event.NewDeviceLoginEvent;
import vn.taskconnect.auth.dto.ClientInfo;
import vn.taskconnect.auth.entity.AuthAccount;
import vn.taskconnect.auth.entity.AuthKnownDevice;
import vn.taskconnect.auth.entity.AuthRefreshToken;
import vn.taskconnect.auth.repository.AuthAccountRepository;
import vn.taskconnect.auth.repository.AuthKnownDeviceRepository;
import vn.taskconnect.auth.repository.AuthRefreshTokenRepository;

/**
 * Nhan ra dang nhap tu thiet bi la (V110): moi phien dang nhap moi (khong tinh refresh) duoc doi chieu voi
 * auth_known_devices; thiet bi chua co thi ghi nhan va - neu tai khoan dang bat canh bao - phat
 * {@link NewDeviceLoginEvent} de Notification gui email.
 *
 * <p>Chay DONG BO trong transaction dang nhap (@EventListener thuong) de event phat ra van nam trong transaction do -
 * listener AFTER_COMMIT cua Notification chi chay khi co transaction. Khong gui canh bao khi:
 * <ul>
 *   <li>tai khoan chua co thiet bi nao duoc ghi nhan: day la lan dau (vua dang ky/tao bang Google) hoac tai khoan cu
 *       luc trien khai tinh nang - nap san thiet bi tu cac refresh token con luu roi thoi, tranh email "la" cho
 *       thiet bi chinh chu dang dung;</li>
 *   <li>khong xac dinh duoc thiet bi (khong co X-App, ten thiet bi lan User-Agent) - khong co gi de so sanh.</li>
 * </ul>
 *
 * <p>Gioi han da biet: check-then-insert khong chan duoc 2 lan dang nhap dau tien cung luc tu 1 thiet bi moi
 * (UNIQUE constraint se tu choi lan thu hai) - rat hiem, chap nhan.
 */
@Component
class AuthNewDeviceDetector {

    private final AuthKnownDeviceRepository knownDeviceRepository;
    private final AuthRefreshTokenRepository refreshTokenRepository;
    private final AuthAccountRepository accountRepository;
    private final ApplicationEventPublisher eventPublisher;

    AuthNewDeviceDetector(AuthKnownDeviceRepository knownDeviceRepository,
            AuthRefreshTokenRepository refreshTokenRepository, AuthAccountRepository accountRepository,
            ApplicationEventPublisher eventPublisher) {
        this.knownDeviceRepository = knownDeviceRepository;
        this.refreshTokenRepository = refreshTokenRepository;
        this.accountRepository = accountRepository;
        this.eventPublisher = eventPublisher;
    }

    /** Xu ly 1 phien dang nhap moi: ghi nhan thiet bi neu chua gap, va phat canh bao neu do la thiet bi la. */
    @EventListener
    void on(SessionStartedEvent event) {
        ClientInfo client = event.client();
        if (client == null || (client.app() == null && client.deviceName() == null && client.userAgent() == null)) {
            return;
        }
        UUID accountId = event.accountId();
        String label = deviceLabel(client.app(), client.deviceName(), client.userAgent());
        String key = deviceKey(client.app(), label);

        if (!knownDeviceRepository.existsByAccountId(accountId)) {
            seedFromExistingSessions(accountId, key, label, event);
            return;
        }
        if (knownDeviceRepository.existsByAccountIdAndDeviceKey(accountId, key)) {
            return;
        }
        knownDeviceRepository.save(new AuthKnownDevice(UUID.randomUUID(), accountId, key, label, event.at()));

        AuthAccount account = accountRepository.findById(accountId).orElse(null);
        if (account != null && account.isLoginAlertEnabled()) {
            eventPublisher.publishEvent(
                    new NewDeviceLoginEvent(accountId, account.getEmail(), label, client.ipAddress(), event.at()));
        }
    }

    /** Lan dau tai khoan co thiet bi duoc ghi nhan: nap thiet bi hien tai + moi phien con luu, khong canh bao. */
    private void seedFromExistingSessions(UUID accountId, String currentKey, String currentLabel,
            SessionStartedEvent event) {
        knownDeviceRepository.save(
                new AuthKnownDevice(UUID.randomUUID(), accountId, currentKey, currentLabel, event.at()));
        Set<String> seen = new HashSet<>();
        seen.add(currentKey);
        for (AuthRefreshToken token : refreshTokenRepository.findByAccountId(accountId)) {
            if (token.getClientApp() == null && token.getDeviceName() == null && token.getUserAgent() == null) {
                continue;
            }
            String label = deviceLabel(token.getClientApp(), token.getDeviceName(), token.getUserAgent());
            String key = deviceKey(token.getClientApp(), label);
            if (seen.add(key)) {
                knownDeviceRepository.save(
                        new AuthKnownDevice(UUID.randomUUID(), accountId, key, label, token.getSessionStartedAt()));
            }
        }
    }

    /** Ten thiet bi mobile tu gui, khong co thi suy tu User-Agent - cung nhan voi man "Thiet bi dang dang nhap". */
    static String deviceLabel(String app, String deviceName, String userAgent) {
        if (deviceName != null && !deviceName.isBlank()) {
            return deviceName.strip();
        }
        return AuthSessionService.describeUserAgent(userAgent, "mobile".equals(app));
    }

    /** SHA-256 hex cua "app|nhan thiet bi" - xem V110 ly do khong dung User-Agent tho. */
    static String deviceKey(String app, String label) {
        String raw = (app == null ? "" : app) + "|" + label;
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(raw.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 khong kha dung", ex);
        }
    }
}
