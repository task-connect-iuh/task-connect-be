package vn.taskconnect.security.jwt;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.List;
import org.springframework.http.HttpHeaders;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import vn.taskconnect.auth.api.AuthFacade;

/**
 * Doc access token o header Authorization, xac thuc va dat vao SecurityContext.
 * Token thieu hoac khong hop le: khong nem loi o day, chi bo qua - request se bi chan
 * o buoc authorizeHttpRequests().anyRequest().authenticated() va tra ve qua
 * JwtAuthenticationEntryPoint.
 */
@Component
public class JwtAuthenticationFilter extends OncePerRequestFilter {

    private static final String BEARER_PREFIX = "Bearer ";

    private final JwtTokenProvider tokenProvider;
    private final AuthFacade authFacade;

    public JwtAuthenticationFilter(JwtTokenProvider tokenProvider, AuthFacade authFacade) {
        this.tokenProvider = tokenProvider;
        this.authFacade = authFacade;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String header = request.getHeader(HttpHeaders.AUTHORIZATION);
        if (header != null && header.startsWith(BEARER_PREFIX)) {
            String token = header.substring(BEARER_PREFIX.length());
            tokenProvider.parse(token).filter(this::isSessionStillActive).ifPresent(principal -> {
                List<SimpleGrantedAuthority> authorities = principal.roles().stream()
                        .map(role -> new SimpleGrantedAuthority("ROLE_" + role))
                        .toList();
                var authentication = new UsernamePasswordAuthenticationToken(principal, null, authorities);
                SecurityContextHolder.getContext().setAuthentication(authentication);
            });
        }
        chain.doFilter(request, response);
    }

    /**
     * Access token con han chua du: phien phat ra no phai con song (chua bi dang xuat tu xa/doi mat khau/logout). Phien
     * bi thu hoi -> coi nhu token khong hop le, request di tiep thanh 401 COMMON-401-UNAUTHENTICATED, client thu
     * /auth/refresh, bi tu choi, roi tu dang xuat. Token cu khong co claim "sid" (cap truoc V109) giu hanh vi cu.
     */
    private boolean isSessionStillActive(AuthenticatedPrincipal principal) {
        return principal.sessionId() == null || authFacade.isSessionActive(principal.accountId(), principal.sessionId());
    }
}
