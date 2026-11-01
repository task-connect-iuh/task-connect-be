package vn.taskconnect.payment.controller;

import java.util.Map;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import vn.taskconnect.payment.service.PaymentWebhookService;

/**
 * Nhan webhook PayOS kenh THU HO - khong JWT (xem SecurityConfig PUBLIC_ENDPOINTS), tu xac thuc
 * bang chu ky HMAC rieng trong PaymentWebhookService. Luon tra 200 OK cho du xu ly bi bo qua
 * (dedupe/khong tim thay hold) de PayOS khong retry vo ich - CHI loi 401 khi chu ky sai that su
 * (xem GlobalExceptionHandler bat BusinessException).
 */
@RestController
@RequestMapping("/api/v1/payment/webhooks")
public class PayOsWebhookController {

    private final PaymentWebhookService webhookService;

    public PayOsWebhookController(PaymentWebhookService webhookService) {
        this.webhookService = webhookService;
    }

    /** Webhook kenh thu ho (payment-requests) - xem Javadoc PaymentWebhookService.handlePaymentRequestWebhook(). */
    @PostMapping("/payos")
    public ResponseEntity<Void> payos(@RequestBody Map<String, Object> payload) {
        webhookService.handlePaymentRequestWebhook(payload);
        return ResponseEntity.ok().build();
    }
}
