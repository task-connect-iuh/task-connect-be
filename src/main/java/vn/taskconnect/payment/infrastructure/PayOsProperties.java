package vn.taskconnect.payment.infrastructure;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Cau hinh goi PayOS (payos.vn), doc tu prefix {@code payos.*} trong application.yml. PayOS
 * cap 2 kenh RIENG BIET cho cung 1 merchant - kenh thu ho (collection, dung tao payment-request
 * giu tien escrow) va kenh chi ho (payout, dung hoan tien + Tasker rut tien) co Client ID/API
 * Key/Checksum Key KHAC NHAU (xem docs/PROGRESS-PAYMENT-MODULE.md) - anh xa tu bien moi truong
 * PAYOS_CLIENT_ID/PAYOS_API_KEY/PAYOS_CHECKSUM_KEY (thu ho) va PAYOS_PAYOUT_CLIENT_ID/
 * PAYOS_PAYOUT_API_KEY/PAYOS_PAYOUT_CHECKSUM_KEY (chi ho) qua .env. Khong co gia tri default
 * (fail-fast giong GEMINI_API_KEY/VIETMAP_API_KEY) vi day la khoa goi API tien that ra ngoai.
 *
 * @param baseUrl goc URL merchant API cua PayOS, mac dinh https://api-merchant.payos.vn.
 * @param collection bo khoa kenh thu ho (payment-requests).
 * @param payout bo khoa kenh chi ho (payouts).
 */
@ConfigurationProperties(prefix = "payos")
public record PayOsProperties(String baseUrl, Collection collection, Payout payout) {

    /** Bo khoa kenh thu ho - dung cho POST /v2/payment-requests va xac thuc webhook. */
    public record Collection(String clientId, String apiKey, String checksumKey) {
    }

    /** Bo khoa kenh chi ho - dung cho POST /v1/payouts. */
    public record Payout(String clientId, String apiKey, String checksumKey) {
    }
}
