package vn.taskconnect.auth.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.cookie;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import java.util.List;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import vn.taskconnect.notification.infrastructure.EmailSender;
import vn.taskconnect.support.AbstractIntegrationTest;

/**
 * Kiem tra nhanh "mobile" (X-App: mobile) cua OQ-14 - khac AuthCookieApiTest (hanh vi
 * admin/client, khong doi): mobile nhan them refreshToken ngay trong JSON body (khong
 * co cookie jar ben vung qua lan tat/mo app), va /auth/refresh + /auth/logout phai chap
 * nhan token gui qua body khi khong kem cookie nao ca. Xem docs/OPEN-QUESTIONS.md OQ-14.
 */
@AutoConfigureMockMvc
class AuthMobileTokenApiTest extends AbstractIntegrationTest {

    private static final Pattern SIX_DIGITS = Pattern.compile("\\d{6}");
    private static final String PASSWORD = "Password123";

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private EmailSender emailSender;

    @Test
    void should_includeRefreshTokenInBody_when_loginSucceeds_withMobileHeader() throws Exception {
        String email = uniqueEmail();
        registerAndVerify(email);

        mockMvc.perform(post("/api/v1/auth/login")
                        .header("X-App", "mobile")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(loginBody(email)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.refreshToken").isNotEmpty())
                .andExpect(cookie().exists("refresh_token_mobile"));
    }

    @Test
    void should_refreshUsingBodyToken_when_noCookieSent_withMobileHeader() throws Exception {
        String email = uniqueEmail();
        registerAndVerify(email);

        MvcResult loginResult = mockMvc.perform(post("/api/v1/auth/login")
                        .header("X-App", "mobile")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(loginBody(email)))
                .andExpect(status().isOk())
                .andReturn();

        String refreshToken = JsonPath.read(loginResult.getResponse().getContentAsString(), "$.data.refreshToken");

        mockMvc.perform(post("/api/v1/auth/refresh")
                        .header("X-App", "mobile")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"refreshToken\":\"" + refreshToken + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.refreshToken").isNotEmpty())
                .andExpect(cookie().exists("refresh_token_mobile"));
    }

    @Test
    void should_logoutUsingBodyToken_when_noCookieSent_withMobileHeader() throws Exception {
        String email = uniqueEmail();
        registerAndVerify(email);

        MvcResult loginResult = mockMvc.perform(post("/api/v1/auth/login")
                        .header("X-App", "mobile")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(loginBody(email)))
                .andExpect(status().isOk())
                .andReturn();

        String refreshToken = JsonPath.read(loginResult.getResponse().getContentAsString(), "$.data.refreshToken");
        String logoutBody = "{\"refreshToken\":\"" + refreshToken + "\"}";

        mockMvc.perform(post("/api/v1/auth/logout")
                        .header("X-App", "mobile")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(logoutBody))
                .andExpect(status().isOk())
                .andExpect(cookie().maxAge("refresh_token_mobile", 0));

        // Token da bi thu hoi luc logout - dung lai qua body (khong kem cookie) phai bi tu choi.
        mockMvc.perform(post("/api/v1/auth/refresh")
                        .header("X-App", "mobile")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(logoutBody))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.errorCode").value("AUTH-401-INVALID_REFRESH_TOKEN"));
    }

    @Test
    void should_stillHideRefreshToken_when_loginSucceeds_withClientHeader() throws Exception {
        String email = uniqueEmail();
        registerAndVerify(email);

        mockMvc.perform(post("/api/v1/auth/login")
                        .header("X-App", "client")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(loginBody(email)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.refreshToken").doesNotExist())
                .andExpect(cookie().exists("refresh_token_client"));
    }

    private void registerAndVerify(String email) throws Exception {
        mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(registerBody(email)))
                .andExpect(status().isCreated());

        String otp = captureLatestOtp(email);

        mockMvc.perform(post("/api/v1/auth/verify-email")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"otp\":\"" + otp + "\"}"))
                .andExpect(status().isOk());
    }

    private String captureLatestOtp(String email) {
        ArgumentCaptor<String> bodyCaptor = ArgumentCaptor.forClass(String.class);
        verify(emailSender, atLeastOnce()).send(eq(email), any(), bodyCaptor.capture());
        List<String> bodies = bodyCaptor.getAllValues();
        return extractOtp(bodies.get(bodies.size() - 1));
    }

    private String extractOtp(String emailBody) {
        Matcher matcher = SIX_DIGITS.matcher(emailBody);
        if (!matcher.find()) {
            throw new IllegalStateException("Khong tim thay ma OTP 6 chu so trong noi dung email test");
        }
        return matcher.group();
    }

    private String registerBody(String email) {
        return "{\"fullName\":\"Nguyen Van A\",\"email\":\"" + email + "\",\"password\":\"" + PASSWORD + "\","
                + "\"confirmPassword\":\"" + PASSWORD + "\",\"roles\":[\"TASK_POSTER\"]}";
    }

    private String loginBody(String email) {
        return "{\"email\":\"" + email + "\",\"password\":\"" + PASSWORD + "\"}";
    }

    private String uniqueEmail() {
        return "mobile-token-test-" + UUID.randomUUID() + "@example.com";
    }
}
