package vn.taskconnect.common.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Goc URL cua task-connect-fe, doc tu {@code app.frontend-base-url} - anh xa tu bien moi truong
 * APP_FRONTEND_BASE_URL. Dung boi PaymentFacadeImpl de dung cancelUrl/returnUrl khi tao payment
 * link PayOS (xem PayOsClient.createPaymentLink()).
 */
@ConfigurationProperties(prefix = "app")
public record AppFrontendProperties(String frontendBaseUrl) {
}
