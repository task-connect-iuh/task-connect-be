package vn.taskconnect.task.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import vn.taskconnect.auth.api.AuthFacade;
import vn.taskconnect.security.CorsProperties;
import vn.taskconnect.security.JwtAuthenticationEntryPoint;
import vn.taskconnect.security.SecurityConfig;
import vn.taskconnect.security.jwt.JwtAuthenticationFilter;
import vn.taskconnect.security.jwt.JwtTokenProvider;
import vn.taskconnect.security.ratelimit.RateLimitFilter;
import vn.taskconnect.security.ratelimit.RateLimiter;
import vn.taskconnect.task.api.SuppliesStatus;
import vn.taskconnect.task.dto.response.PublicTaskItemResponse;
import vn.taskconnect.task.service.PublicTaskService;

/**
 * Kiem tra lop bao mat cua che do khach (2026-11-12) bang SecurityConfig + JwtAuthenticationFilter + RateLimitFilter THAT
 * (khong Docker/DB): chi 2 GET /api/v1/public/tasks mo cho khach chua dang nhap, moi thu khac (method khac, duong dan khac
 * cung tien to, API Tasker/User) van 401, va rate limit theo IP ap dung CHUNG cho ca danh sach lan chi tiet. PublicTaskService
 * va RateLimiter (Redis) mock - logic loc/map da co PublicTaskServiceTest.
 */
@WebMvcTest(controllers = PublicTaskController.class, properties = "app.cors.allowed-origins=http://localhost:5173")
@Import({SecurityConfig.class, JwtAuthenticationEntryPoint.class, JwtAuthenticationFilter.class, RateLimitFilter.class})
@EnableConfigurationProperties(CorsProperties.class)
class PublicTaskApiTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private PublicTaskService publicTaskService;

    @MockitoBean
    private RateLimiter rateLimiter;

    @MockitoBean
    private JwtTokenProvider jwtTokenProvider;

    @MockitoBean
    private AuthFacade authFacade;

    /** Mac dinh cho qua rate limit; test 429 tu ghi de. */
    @BeforeEach
    void allowByDefault() {
        when(rateLimiter.allow(anyString(), any(Integer.class), any(Duration.class))).thenReturn(true);
    }

    /** Gan IP nguon gia cho request - khoa rate limit tinh theo request.getRemoteAddr(). */
    private static RequestPostProcessor fromIp(String ip) {
        return request -> {
            request.setRemoteAddr(ip);
            return request;
        };
    }

    private static PublicTaskItemResponse sampleItem(UUID id) {
        return new PublicTaskItemResponse(id, UUID.randomUUID(), "Dien", "Sua o cam", "Mo ta", SuppliesStatus.FULL,
                300000L, Instant.parse("2026-11-12T03:00:00Z"), Instant.parse("2026-11-12T02:00:00Z"));
    }

    /** Khach khong co token goi duoc danh sach viec, va body khong chua truong vi tri/Poster. */
    @Test
    void should_returnList_when_guestWithoutToken() throws Exception {
        when(publicTaskService.listOpenTasks(any(), any())).thenReturn(List.of(sampleItem(UUID.randomUUID())));

        mockMvc.perform(get("/api/v1/public/tasks"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].title").value("Sua o cam"))
                .andExpect(jsonPath("$.data[0].addressText").doesNotExist())
                .andExpect(jsonPath("$.data[0].lat").doesNotExist())
                .andExpect(jsonPath("$.data[0].posterId").doesNotExist())
                .andExpect(jsonPath("$.data[0].posterName").doesNotExist());
    }

    /** Khach khong co token xem duoc chi tiet 1 viec. */
    @Test
    void should_returnDetail_when_guestWithoutToken() throws Exception {
        UUID id = UUID.randomUUID();
        when(publicTaskService.getOpenTask(id)).thenReturn(sampleItem(id));

        mockMvc.perform(get("/api/v1/public/tasks/" + id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.id").value(id.toString()));
    }

    /** Chi mo GET: POST/DELETE len cung duong dan van bi chan 401 cho khach. */
    @Test
    void should_reject_when_guestUsesNonGetMethod() throws Exception {
        mockMvc.perform(post("/api/v1/public/tasks").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(delete("/api/v1/public/tasks/" + UUID.randomUUID())).andExpect(status().isUnauthorized());
    }

    /** Khong mo ca /api/v1/public/**: duong dan khac cung tien to hoac long them cap van phai dang nhap. */
    @Test
    void should_reject_when_guestCallsOtherPublicPrefixPaths() throws Exception {
        mockMvc.perform(get("/api/v1/public/other")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/v1/public/tasks/" + UUID.randomUUID() + "/extra")).andExpect(status().isUnauthorized());
    }

    /** API da dang nhap van bi chan voi khach - che do khach khong lam thung API cu (feed Tasker, chi tiet browse, ho so). */
    @Test
    void should_stillRequireLogin_when_guestCallsProtectedApis() throws Exception {
        mockMvc.perform(get("/api/v1/tasks")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/v1/tasks/" + UUID.randomUUID() + "/browse")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/v1/users/" + UUID.randomUUID())).andExpect(status().isUnauthorized());
    }

    /** Rate limiter tra false: danh sach VA chi tiet deu 429 voi dinh dang ApiResponse thong nhat. */
    @Test
    void should_return429_when_limiterDenies() throws Exception {
        when(rateLimiter.allow(anyString(), any(Integer.class), any(Duration.class))).thenReturn(false);

        mockMvc.perform(get("/api/v1/public/tasks"))
                .andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.success").value(false));
        mockMvc.perform(get("/api/v1/public/tasks/" + UUID.randomUUID())).andExpect(status().isTooManyRequests());
    }

    /**
     * Khoa rate limit: 60 lan/phut, CHUNG 1 bo dem cho ca danh sach lan moi chi tiet (khong chua taskId - neu chua thi
     * khach doi taskId de nhan bo dem moi, vo hieu hoa gioi han), va tach theo IP.
     */
    @Test
    void should_shareOneBucketPerIp_when_hittingListAndDetail() throws Exception {
        when(publicTaskService.listOpenTasks(any(), any())).thenReturn(List.of());
        when(publicTaskService.getOpenTask(any())).thenReturn(sampleItem(UUID.randomUUID()));

        mockMvc.perform(get("/api/v1/public/tasks").with(fromIp("10.1.0.1"))).andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/public/tasks/" + UUID.randomUUID()).with(fromIp("10.1.0.1")))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/public/tasks").with(fromIp("10.1.0.2"))).andExpect(status().isOk());

        ArgumentCaptor<String> keys = ArgumentCaptor.forClass(String.class);
        verify(rateLimiter, atLeastOnce()).allow(keys.capture(), eq(60), eq(Duration.ofMinutes(1)));
        assertThat(keys.getAllValues()).containsExactly(
                "ratelimit:/api/v1/public/:10.1.0.1", "ratelimit:/api/v1/public/:10.1.0.1",
                "ratelimit:/api/v1/public/:10.1.0.2");
    }
}
