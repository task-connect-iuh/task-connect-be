package vn.taskconnect.payment.infrastructure;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

/**
 * Goi truc tiep REST API cua PayOS (api-merchant.payos.vn) - payment-requests (thu ho) va
 * payouts (chi ho). Dung {@link RestClient} co san trong spring-web, khong them dependency
 * Maven moi (quyet dinh nguoi dung) - cung cach VietMapClient/GroqChatClient dang lam. Logic ky
 * chu ky port lai tu SDK Java chinh thuc cua PayOS, xem {@link PayOsSignature}. BAT BUOC goi
 * NGOAI {@code @Transactional} (xem .claude/rules/14-payment-escrow.md "cam goi API ben ngoai
 * trong transaction dang mo") - lop nay khong tu mo transaction, trach nhiem cua PaymentFacadeImpl
 * goi dung thu tu (ghi PENDING + commit truoc, goi PayOS sau). Nem {@link PayOsApiException} khi
 * goi that bai hoac PayOS tra ve code khac "00" - PaymentFacadeImpl la noi bat va quyet dinh xu
 * ly (vd giu ban ghi PENDING, de job doi soat kiem tra lai), lop nay khong tu quyet dinh fallback.
 */
@Component
public class PayOsClient {

    private static final String SUCCESS_CODE = "00";

    private final PayOsProperties properties;
    private final RestClient restClient;

    public PayOsClient(PayOsProperties properties) {
        this.properties = properties;
        this.restClient = RestClient.create();
    }

    /**
     * Tao 1 payment-request (POST /v2/payment-requests) - dung kenh THU HO. orderCode phai la so
     * nguyen duong nam trong gioi han "safe number" cua PayOS (an toan voi long cua Java, khong
     * can validate them o day). Chu ky gui KEM trong body (khac payout - xem forPayout). Ban
     * KHONG co expiredAt - link song vo thoi han ve phia PayOS, CHI dung cho cac loai thu tien
     * ma tien ve muon VAN duoc chao don (vd nop phi nen tang - nghia vu con do, tra luc nao cung
     * ghi nhan duoc). Loai co han cung ngan (giu tien escrow, nap chi phi phat sinh) PHAI dung
     * ban 6 tham so ben duoi.
     */
    public PaymentLink createPaymentLink(long orderCode, long amount, String description, String cancelUrl,
            String returnUrl) {
        return createPaymentLink(orderCode, amount, description, cancelUrl, returnUrl, null);
    }

    /**
     * Nhu tren nhung gui kem {@code expiredAt} (unix epoch GIAY, khong phai milli) - PayOS tu
     * dong dong link khi qua thoi diem nay, Poster khong con chuyen khoan duoc nua. BAT BUOC cho
     * moi loai thu tien co han cung ngan phia TaskConnect: neu khong gui, link PayOS song mai va
     * tien co the ve SAU khi job doi soat da ket luan het han, sinh ra khoan tien that khong con
     * cho nao de ghi nhan (xem PaymentWebhookService.handleHoldPayment() nhanh FAILED). Dat DUNG
     * BANG han cua minh, KHONG dat tre hon - tre hon bao nhieu la chua dung cua so mat tien bay
     * nhieu. Chu ky KHONG doi: PayOsSignature.forPaymentRequest() chi ky 5 field co dinh
     * (amount/cancelUrl/description/orderCode/returnUrl), expiredAt khong nam trong do.
     *
     * <p>CHUA XAC MINH TREN SANDBOX: gioi han min/max cua expiredAt phia PayOS (vd "phai cach
     * hien tai it nhat N phut"). Neu PayOS tu choi, PayOsApiException bay len va PaymentFacadeImpl
     * boc thanh PAY-503-PAYOS_UNAVAILABLE - ban ghi PENDING giu nguyen, job het han van ket luan
     * dung, KHONG mat tien. Can test tay tren sandbox roi ghi lai ket qua vao
     * docs/PROGRESS-PAYMENT-MODULE.md.
     */
    public PaymentLink createPaymentLink(long orderCode, long amount, String description, String cancelUrl,
            String returnUrl, Long expiredAt) {
        String signature = PayOsSignature.forPaymentRequest(amount, cancelUrl, description, orderCode, returnUrl,
                properties.collection().checksumKey());
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("orderCode", orderCode);
        body.put("amount", amount);
        body.put("description", description);
        body.put("cancelUrl", cancelUrl);
        body.put("returnUrl", returnUrl);
        if (expiredAt != null) {
            body.put("expiredAt", expiredAt);
        }
        body.put("signature", signature);

        PayOsEnvelope<PaymentLink> envelope = restClient.post()
                .uri(properties.baseUrl() + "/v2/payment-requests")
                .header("x-client-id", properties.collection().clientId())
                .header("x-api-key", properties.collection().apiKey())
                .body(body)
                .retrieve()
                .body(new org.springframework.core.ParameterizedTypeReference<PayOsEnvelope<PaymentLink>>() {
                });
        return unwrap(envelope, "createPaymentLink");
    }

    /** Doc lai 1 payment-request theo orderCode (GET /v2/payment-requests/{orderCode}) - dung doi soat khi webhook bi tre/mat. */
    public PaymentLink getPaymentLinkByOrderCode(long orderCode) {
        PayOsEnvelope<PaymentLink> envelope = restClient.get()
                .uri(properties.baseUrl() + "/v2/payment-requests/" + orderCode)
                .header("x-client-id", properties.collection().clientId())
                .header("x-api-key", properties.collection().apiKey())
                .retrieve()
                .body(new org.springframework.core.ParameterizedTypeReference<PayOsEnvelope<PaymentLink>>() {
                });
        return unwrap(envelope, "getPaymentLinkByOrderCode");
    }

    /**
     * Tao 1 lenh chi ho (POST /v1/payouts) - dung kenh CHI HO (bo khoa rieng, khac thu ho). Chu
     * ky gui qua header x-signature (khac payment-request - xem forPayout), tinh tren TOAN BO
     * body. idempotencyKey BAT BUOC duy nhat/lan goi that (dung lai idempotency_key da luu o
     * payment_withdraw_requests/payment_escrow_holds khi goi lai do mat mang, xem
     * PayOsSignature va .claude/rules/14-payment-escrow.md muc nhat quan).
     */
    public Payout createPayout(String referenceId, long amount, String description, String toBin,
            String toAccountNumber, String idempotencyKey) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("referenceId", referenceId);
        body.put("amount", amount);
        body.put("description", description);
        body.put("toBin", toBin);
        body.put("toAccountNumber", toAccountNumber);
        String signature = PayOsSignature.forPayout(body, properties.payout().checksumKey());

        PayOsEnvelope<Payout> envelope = restClient.post()
                .uri(properties.baseUrl() + "/v1/payouts")
                .header("x-client-id", properties.payout().clientId())
                .header("x-api-key", properties.payout().apiKey())
                .header("x-idempotency-key", idempotencyKey)
                .header("x-signature", signature)
                .body(body)
                .retrieve()
                .body(new org.springframework.core.ParameterizedTypeReference<PayOsEnvelope<Payout>>() {
                });
        return unwrap(envelope, "createPayout");
    }

    /** Doc lai trang thai 1 lenh chi ho theo id (GET /v1/payouts/{id}) - dung doi soat/poll khi chua co webhook payout. */
    public Payout getPayout(String payoutId) {
        PayOsEnvelope<Payout> envelope = restClient.get()
                .uri(properties.baseUrl() + "/v1/payouts/" + payoutId)
                .header("x-client-id", properties.payout().clientId())
                .header("x-api-key", properties.payout().apiKey())
                .retrieve()
                .body(new org.springframework.core.ParameterizedTypeReference<PayOsEnvelope<Payout>>() {
                });
        return unwrap(envelope, "getPayout");
    }

    /**
     * Xac thuc chu ky 1 webhook thu ho PayOS gui toi - dung checksum key kenh THU HO (webhook
     * chi phat sinh tu luong thu tien, khong lien quan kenh chi ho). dataFields la cac field
     * trong object "data" cua payload webhook (xem PayOsWebhookPayload), KHONG phai ca payload.
     */
    public boolean verifyWebhookSignature(Map<String, Object> dataFields, String signature) {
        return PayOsSignature.verifyWebhook(dataFields, signature, properties.collection().checksumKey());
    }

    /** Sinh 1 orderCode so nguyen duong moi, an toan lam Long - ghep epoch millis (36 bit thap) voi so ngau nhien (16 bit) de tranh trung khi goi lien tiep. */
    public long generateOrderCode() {
        long millis = System.currentTimeMillis() & 0xFFFFFFFFFL;
        long random = UUID.randomUUID().getLeastSignificantBits() & 0xFFFFL;
        return (millis << 16) | random;
    }

    private <T> T unwrap(PayOsEnvelope<T> envelope, String operation) {
        if (envelope == null) {
            throw new PayOsApiException(operation, "null", "Phan hoi rong tu PayOS");
        }
        if (!SUCCESS_CODE.equals(envelope.code())) {
            throw new PayOsApiException(operation, envelope.code(), envelope.desc());
        }
        return envelope.data();
    }

    /** Bao boc chuan {code, desc, data, signature} cua moi response PayOS - xem APIResponse cua SDK chinh thuc. */
    @JsonIgnoreProperties(ignoreUnknown = true)
    record PayOsEnvelope<T>(String code, String desc, T data, String signature) {
    }

    /** Ket qua tao/doc 1 payment-request - chi lay field can dung, bo qua field con lai (items, buyer...). */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record PaymentLink(
            String bin,
            String accountNumber,
            String accountName,
            Long amount,
            String description,
            Long orderCode,
            String currency,
            @JsonProperty("paymentLinkId") String paymentLinkId,
            String status,
            Long expiredAt,
            String checkoutUrl,
            String qrCode) {
    }

    /** Ket qua tao/doc 1 lenh chi ho - xem PayoutApprovalState cua SDK chinh thuc cho cac gia tri approvalState. */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Payout(
            String id,
            String referenceId,
            List<PayoutTransaction> transactions,
            String approvalState,
            String createdAt) {
    }

    /** 1 giao dich con trong lenh chi ho - PayOS co the tach 1 payout thanh nhieu transaction. */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record PayoutTransaction(
            String id,
            String referenceId,
            Long amount,
            String toBin,
            String toAccountNumber,
            String toAccountName,
            String reference,
            String errorMessage,
            String errorCode,
            String state) {
    }
}
