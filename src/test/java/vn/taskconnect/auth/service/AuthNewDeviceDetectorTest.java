package vn.taskconnect.auth.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.context.ApplicationEventPublisher;
import vn.taskconnect.auth.api.event.NewDeviceLoginEvent;
import vn.taskconnect.auth.dto.ClientInfo;
import vn.taskconnect.auth.entity.AuthAccount;
import vn.taskconnect.auth.entity.AuthKnownDevice;
import vn.taskconnect.auth.entity.AuthRefreshToken;
import vn.taskconnect.auth.repository.AuthAccountRepository;
import vn.taskconnect.auth.repository.AuthKnownDeviceRepository;
import vn.taskconnect.auth.repository.AuthRefreshTokenRepository;

/** Kiem tra AuthNewDeviceDetector: khi nao gui canh bao dang nhap tu thiet bi la, khi nao im lang (V110). */
class AuthNewDeviceDetectorTest {

    private static final String CHROME_WINDOWS =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/130.0.0.0 Safari/537.36";
    private static final String CHROME_WINDOWS_NEWER_VERSION =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36";

    private final AuthKnownDeviceRepository knownDevices = mock(AuthKnownDeviceRepository.class);
    private final AuthRefreshTokenRepository refreshTokens = mock(AuthRefreshTokenRepository.class);
    private final AuthAccountRepository accounts = mock(AuthAccountRepository.class);
    private final ApplicationEventPublisher publisher = mock(ApplicationEventPublisher.class);
    private final AuthNewDeviceDetector detector =
            new AuthNewDeviceDetector(knownDevices, refreshTokens, accounts, publisher);

    private final UUID accountId = UUID.randomUUID();
    private final Instant now = Instant.parse("2026-11-10T03:00:00Z");

    private AuthAccount account(boolean alertEnabled) {
        AuthAccount account = mock(AuthAccount.class);
        when(account.getEmail()).thenReturn("user@example.com");
        when(account.isLoginAlertEnabled()).thenReturn(alertEnabled);
        when(accounts.findById(accountId)).thenReturn(Optional.of(account));
        return account;
    }

    private SessionStartedEvent event(String app, String deviceName, String ua) {
        return new SessionStartedEvent(accountId, new ClientInfo(app, deviceName, ua, "203.0.113.7"), now);
    }

    @Test
    void sendsAlertWhenDeviceIsNewAndAccountHasOtherKnownDevices() {
        account(true);
        when(knownDevices.existsByAccountId(accountId)).thenReturn(true);
        when(knownDevices.existsByAccountIdAndDeviceKey(any(), any())).thenReturn(false);

        detector.on(event("client", null, CHROME_WINDOWS));

        ArgumentCaptor<NewDeviceLoginEvent> captor = ArgumentCaptor.forClass(NewDeviceLoginEvent.class);
        verify(publisher).publishEvent(captor.capture());
        assertThat(captor.getValue().deviceLabel()).isEqualTo("Chrome · Windows");
        assertThat(captor.getValue().ipAddress()).isEqualTo("203.0.113.7");
        assertThat(captor.getValue().email()).isEqualTo("user@example.com");
        verify(knownDevices).save(any(AuthKnownDevice.class));
    }

    @Test
    void doesNotAlertWhenAccountDisabledTheSwitchButStillRemembersDevice() {
        account(false);
        when(knownDevices.existsByAccountId(accountId)).thenReturn(true);
        when(knownDevices.existsByAccountIdAndDeviceKey(any(), any())).thenReturn(false);

        detector.on(event("client", null, CHROME_WINDOWS));

        verify(publisher, never()).publishEvent(any(Object.class));
        verify(knownDevices).save(any(AuthKnownDevice.class));
    }

    @Test
    void doesNotAlertForKnownDevice() {
        when(knownDevices.existsByAccountId(accountId)).thenReturn(true);
        when(knownDevices.existsByAccountIdAndDeviceKey(any(), any())).thenReturn(true);

        detector.on(event("client", null, CHROME_WINDOWS));

        verify(publisher, never()).publishEvent(any(Object.class));
        verify(knownDevices, never()).save(any(AuthKnownDevice.class));
    }

    @Test
    void firstEverDeviceIsRememberedSilently() {
        when(knownDevices.existsByAccountId(accountId)).thenReturn(false);
        when(refreshTokens.findByAccountId(accountId)).thenReturn(List.of());

        detector.on(event("client", null, CHROME_WINDOWS));

        verify(knownDevices).save(any(AuthKnownDevice.class));
        verify(publisher, never()).publishEvent(any(Object.class));
    }

    @Test
    void existingAccountIsSeededFromStoredRefreshTokensWithoutAlert() {
        AuthRefreshToken other = mock(AuthRefreshToken.class);
        when(other.getClientApp()).thenReturn("mobile");
        when(other.getDeviceName()).thenReturn("Pixel 8");
        when(other.getSessionStartedAt()).thenReturn(now.minusSeconds(3600));
        when(knownDevices.existsByAccountId(accountId)).thenReturn(false);
        when(refreshTokens.findByAccountId(accountId)).thenReturn(List.of(other));

        detector.on(event("client", null, CHROME_WINDOWS));

        // Thiet bi hien tai + thiet bi mobile dang co phien: 2 dong, khong canh bao.
        verify(knownDevices, org.mockito.Mockito.times(2)).save(any(AuthKnownDevice.class));
        verify(publisher, never()).publishEvent(any(Object.class));
    }

    @Test
    void browserVersionBumpIsStillTheSameDevice() {
        assertThat(AuthNewDeviceDetector.deviceKey("client",
                AuthNewDeviceDetector.deviceLabel("client", null, CHROME_WINDOWS)))
                .isEqualTo(AuthNewDeviceDetector.deviceKey("client",
                        AuthNewDeviceDetector.deviceLabel("client", null, CHROME_WINDOWS_NEWER_VERSION)));
    }

    @Test
    void sameBrowserOnDifferentAppIsADifferentDevice() {
        String label = AuthNewDeviceDetector.deviceLabel("client", null, CHROME_WINDOWS);
        assertThat(AuthNewDeviceDetector.deviceKey("client", label))
                .isNotEqualTo(AuthNewDeviceDetector.deviceKey("admin", label));
    }

    @Test
    void ignoresSessionsWithNoDeviceInformation() {
        detector.on(new SessionStartedEvent(accountId, ClientInfo.UNKNOWN, now));

        verifyNoInteractions(knownDevices, publisher);
    }
}
