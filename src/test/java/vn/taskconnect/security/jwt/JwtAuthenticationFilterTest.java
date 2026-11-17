package vn.taskconnect.security.jwt;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.context.SecurityContextHolder;
import vn.taskconnect.auth.api.AuthFacade;

/** Kiem tra JwtAuthenticationFilter tu choi access token cua phien da bi thu hoi (dang xuat tu xa/doi mat khau). */
class JwtAuthenticationFilterTest {

    private final JwtTokenProvider tokenProvider = mock(JwtTokenProvider.class);
    private final AuthFacade authFacade = mock(AuthFacade.class);
    private final JwtAuthenticationFilter filter = new JwtAuthenticationFilter(tokenProvider, authFacade);

    private final UUID accountId = UUID.randomUUID();
    private final UUID sessionId = UUID.randomUUID();

    /** Don SecurityContext sau moi test de khong ro ri xac thuc sang test khac. */
    @AfterEach
    void clearContext() {
        SecurityContextHolder.clearContext();
    }

    /** Chay filter voi 1 request mang header Bearer gia. */
    private void runFilter() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader("Authorization", "Bearer token");
        filter.doFilter(request, new MockHttpServletResponse(), new MockFilterChain());
    }

    /** Phien con song: request duoc xac thuc binh thuong. */
    @Test
    void authenticatesWhenSessionIsActive() throws Exception {
        when(tokenProvider.parse("token"))
                .thenReturn(Optional.of(new AuthenticatedPrincipal(accountId, Set.of("TASKER"), sessionId)));
        when(authFacade.isSessionActive(accountId, sessionId)).thenReturn(true);

        runFilter();

        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNotNull();
    }

    /** Phien da bi thu hoi: JWT con han van KHONG duoc xac thuc, de request bi 401 va client tu dang xuat. */
    @Test
    void rejectsWhenSessionWasRevoked() throws Exception {
        when(tokenProvider.parse("token"))
                .thenReturn(Optional.of(new AuthenticatedPrincipal(accountId, Set.of("TASKER"), sessionId)));
        when(authFacade.isSessionActive(accountId, sessionId)).thenReturn(false);

        runFilter();

        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
    }

    /** Token cu khong co claim sid (cap truoc V109): giu hanh vi cu, khong tra cuu phien. */
    @Test
    void legacyTokenWithoutSessionIdSkipsSessionCheck() throws Exception {
        when(tokenProvider.parse("token"))
                .thenReturn(Optional.of(new AuthenticatedPrincipal(accountId, Set.of("TASKER"), null)));

        runFilter();

        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNotNull();
        verify(authFacade, never()).isSessionActive(accountId, null);
    }
}
