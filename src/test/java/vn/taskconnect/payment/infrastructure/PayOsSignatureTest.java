package vn.taskconnect.payment.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.LinkedHashMap;
import java.util.Map;
import org.junit.jupiter.api.Test;

/**
 * Doi chieu {@link PayOsSignature} voi gia tri HMAC-SHA256 tinh DOC LAP bang .NET
 * System.Security.Cryptography.HMACSHA256 (khong dung lai code Java dang test) - phat hien
 * sai lech thuat toan (sai thu tu field, thieu/thua ma hoa URL) truoc khi goi PayOS that.
 */
class PayOsSignatureTest {

    private static final String CHECKSUM_KEY = "test-checksum-key";

    @Test
    void should_matchIndependentlyComputedHmac_when_signingPaymentRequest() {
        String signature = PayOsSignature.forPaymentRequest(1000L, "https://a.com/cancel",
                "Thanh toan don 1", 123L, "https://a.com/return", CHECKSUM_KEY);

        assertThat(signature).isEqualTo("b25643ea41aa590250e60864350dbe9138767826b9ea384c1685d6ad4eadd40f");
    }

    @Test
    void should_matchIndependentlyComputedHmac_when_signingPayoutWithUrlEncoding() {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("referenceId", "ref-001");
        body.put("amount", 50000L);
        body.put("description", "Rut tien");
        body.put("toBin", "970422");
        body.put("toAccountNumber", "0977123456");

        String signature = PayOsSignature.forPayout(body, CHECKSUM_KEY);

        assertThat(signature).isEqualTo("fdda377c23e8c3e1a046e46da2982f118a9d0e58b76a54478177a848b4db8e1e");
    }

    @Test
    void should_matchIndependentlyComputedHmac_when_verifyingWebhookWithoutUrlEncoding() {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("referenceId", "ref-001");
        data.put("amount", 50000L);
        data.put("description", "Rut tien");
        data.put("toBin", "970422");
        data.put("toAccountNumber", "0977123456");

        boolean valid = PayOsSignature.verifyWebhook(data,
                "6d1a0941631c97c8ecdecd2052621effd367b052278ca18e3e13434d6a88e4c9", CHECKSUM_KEY);

        assertThat(valid).isTrue();
    }

    @Test
    void should_rejectWebhook_when_signatureDoesNotMatch() {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("orderCode", 123L);
        data.put("amount", 1000L);

        boolean valid = PayOsSignature.verifyWebhook(data, "chu-ky-sai", CHECKSUM_KEY);

        assertThat(valid).isFalse();
    }

    @Test
    void should_produceDifferentSignature_when_fieldOrderInMapDiffersButSortedResultSame() {
        Map<String, Object> inOrder = new LinkedHashMap<>();
        inOrder.put("amount", 1000L);
        inOrder.put("orderCode", 123L);

        Map<String, Object> reversed = new LinkedHashMap<>();
        reversed.put("orderCode", 123L);
        reversed.put("amount", 1000L);

        String signature1 = PayOsSignature.forPayout(inOrder, CHECKSUM_KEY);
        String signature2 = PayOsSignature.forPayout(reversed, CHECKSUM_KEY);

        // Sap xep alphabet TRUOC khi ky nen thu tu insert vao Map khong anh huong ket qua.
        assertThat(signature1).isEqualTo(signature2);
    }
}
