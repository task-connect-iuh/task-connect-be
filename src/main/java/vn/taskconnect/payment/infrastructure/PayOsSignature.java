package vn.taskconnect.payment.infrastructure;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.UnsupportedEncodingException;
import java.nio.charset.StandardCharsets;
import java.security.InvalidKeyException;
import java.security.NoSuchAlgorithmException;
import java.net.URLEncoder;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

/**
 * Tinh/xac thuc chu ky HMAC-SHA256 cho PayOS - port LAI (khong them dependency SDK PayOS, quyet
 * dinh nguoi dung) tu dung logic cua SDK Java chinh thuc (github.com/payOSHQ/payos-lib-java,
 * {@code CryptoProviderImpl}) de dam bao tuong thich 100% voi server PayOS. BA thuat toan KHAC
 * NHAU, khong dung lan:
 * <ul>
 * <li>{@link #forPaymentRequest} - chu ky gui KEM trong body luc tao payment-request (POST
 * /v2/payment-requests): ĐÚNG 5 field theo thu tu co dinh "amount,cancelUrl,description,
 * orderCode,returnUrl", KHONG ma hoa URL.</li>
 * <li>{@link #forPayout} - chu ky gui qua header {@code x-signature} luc tao payout (POST
 * /v1/payouts): toan bo field cua body, SAP XEP alphabet, CO ma hoa URL tung key/value
 * (encodeURIComponent-style).</li>
 * <li>{@link #verifyWebhook} - xac thuc chu ky PayOS gui kem webhook: field cua object
 * {@code data}, SAP XEP alphabet, KHONG ma hoa URL.</li>
 * </ul>
 */
final class PayOsSignature {

    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();

    private PayOsSignature() {
    }

    /** Chu ky cho body tao payment-request - 5 field co dinh, khong ma hoa URL, xem Javadoc lop. */
    static String forPaymentRequest(long amount, String cancelUrl, String description, long orderCode,
            String returnUrl, String checksumKey) {
        String data = "amount=" + amount
                + "&cancelUrl=" + cancelUrl
                + "&description=" + description
                + "&orderCode=" + orderCode
                + "&returnUrl=" + returnUrl;
        return hmacSha256Hex(data, checksumKey);
    }

    /** Chu ky header x-signature cho body tao payout - sap alphabet + ma hoa URL tung key/value, xem Javadoc lop. */
    static String forPayout(Map<String, Object> bodyFields, String checksumKey) {
        return hmacSha256Hex(toQueryString(bodyFields, true), checksumKey);
    }

    /** Xac thuc chu ky webhook - sap alphabet, KHONG ma hoa URL, so sanh voi signature PayOS gui kem, xem Javadoc lop. */
    static boolean verifyWebhook(Map<String, Object> dataFields, String signature, String checksumKey) {
        String computed = hmacSha256Hex(toQueryString(dataFields, false), checksumKey);
        return computed.equalsIgnoreCase(signature);
    }

    /**
     * Sap xep field theo alphabet (TreeMap) roi noi thanh "key1=value1&key2=value2..." - list/map
     * long duoc chuyen thanh JSON (hiem gap trong field PayOS dung nhung SDK goc co xu ly, giu lai
     * de dung logic). encode=true thi ma hoa key/value kieu encodeURIComponent cua JS (URLEncoder
     * ma hoa dau cach thanh "+", phai thay lai thanh "%20" cho dung chuan).
     */
    private static String toQueryString(Map<String, Object> fields, boolean encode) {
        TreeMap<String, Object> sorted = new TreeMap<>(fields);
        StringBuilder sb = new StringBuilder();
        boolean first = true;
        for (Map.Entry<String, Object> entry : sorted.entrySet()) {
            if (!first) {
                sb.append('&');
            }
            first = false;
            String key = entry.getKey();
            Object value = entry.getValue();
            String valueString;
            if (value == null) {
                valueString = "";
            } else if (value instanceof List || value instanceof Map) {
                valueString = toJson(value);
            } else {
                valueString = value.toString();
            }
            if (encode) {
                key = urlEncode(key);
                valueString = urlEncode(valueString);
            }
            sb.append(key).append('=').append(valueString);
        }
        return sb.toString();
    }

    private static String urlEncode(String value) {
        try {
            return URLEncoder.encode(value, StandardCharsets.UTF_8.toString()).replace("+", "%20");
        } catch (UnsupportedEncodingException e) {
            throw new IllegalStateException("UTF-8 luon duoc ho tro, khong bao gio xay ra.", e);
        }
    }

    private static String toJson(Object value) {
        try {
            return OBJECT_MAPPER.writeValueAsString(value);
        } catch (JsonProcessingException e) {
            return String.valueOf(value);
        }
    }

    private static String hmacSha256Hex(String data, String key) {
        try {
            Mac hmac = Mac.getInstance("HmacSHA256");
            hmac.init(new SecretKeySpec(key.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            byte[] bytes = hmac.doFinal(data.getBytes(StandardCharsets.UTF_8));
            StringBuilder hex = new StringBuilder(bytes.length * 2);
            for (byte b : bytes) {
                hex.append(String.format("%02x", b));
            }
            return hex.toString();
        } catch (NoSuchAlgorithmException | InvalidKeyException e) {
            throw new IllegalStateException("HmacSHA256 luon san co tren JVM chuan, khong bao gio xay ra.", e);
        }
    }
}
