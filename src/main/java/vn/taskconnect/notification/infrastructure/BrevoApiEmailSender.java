package vn.taskconnect.notification.infrastructure;

import jakarta.annotation.PostConstruct;
import java.util.List;
import java.util.Map;
import org.springframework.boot.autoconfigure.condition.ConditionalOnExpression;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

/**
 * Gui email that qua Brevo Transactional Email API (HTTPS cong 443) thay vi SMTP. Dung khi
 * moi truong deploy chan cong SMTP ra ngoai (Railway duoi goi Pro va Render free chan 25/465/587, 2525 cung
 * timeout - xac nhan 2026-12-12). Chi duoc tao khi {@code app.mail.enabled=true} va
 * {@code app.mail.provider=brevo-api}; cung nguoi gui/noi dung voi {@link SmtpEmailSender}.
 */
@Component
@ConditionalOnExpression("${app.mail.enabled:false} and '${app.mail.provider:smtp}' == 'brevo-api'")
class BrevoApiEmailSender implements EmailSender {

    private static final String SEND_URL = "https://api.brevo.com/v3/smtp/email";
    // Cung muc 5s nhu timeout SMTP trong application.yml - tranh treo luong notificationExecutor.
    private static final int TIMEOUT_MILLIS = 5000;

    private final NotificationMailProperties properties;
    private final RestClient restClient;

    /** Tao RestClient co timeout ket noi/doc, RestClient.create() mac dinh khong gioi han. */
    BrevoApiEmailSender(NotificationMailProperties properties) {
        this.properties = properties;
        SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
        requestFactory.setConnectTimeout(TIMEOUT_MILLIS);
        requestFactory.setReadTimeout(TIMEOUT_MILLIS);
        this.restClient = RestClient.builder().requestFactory(requestFactory).build();
    }

    /** Fail-fast luc khoi dong neu bat brevo-api ma quen set BREVO_API_KEY. */
    @PostConstruct
    void requireApiKey() {
        String apiKey = properties.brevoApiKey();
        if (apiKey == null || apiKey.isBlank()) {
            throw new IllegalStateException(
                    "BREVO_API_KEY bat buoc khi app.mail.provider=brevo-api (xem .env.example)");
        }
    }

    /** Gui 1 email text thuan; moi loi HTTP/mang boc thanh EmailDeliveryException. */
    @Override
    public void send(String toAddress, String subject, String plainTextBody) {
        Map<String, Object> body = Map.of(
                "sender", Map.of("name", properties.fromName(), "email", properties.fromAddress()),
                "to", List.of(Map.of("email", toAddress)),
                "subject", subject,
                "textContent", plainTextBody);
        try {
            restClient.post()
                    .uri(SEND_URL)
                    .header("api-key", properties.brevoApiKey())
                    .contentType(MediaType.APPLICATION_JSON)
                    .accept(MediaType.APPLICATION_JSON)
                    .body(body)
                    .retrieve()
                    .toBodilessEntity();
        } catch (RestClientException ex) {
            throw new EmailDeliveryException(ex);
        }
    }
}
