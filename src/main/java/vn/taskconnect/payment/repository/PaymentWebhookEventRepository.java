package vn.taskconnect.payment.repository;

import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import vn.taskconnect.payment.entity.PaymentWebhookEvent;

/**
 * Truy xuat du lieu bang payment_webhook_events (dedupe webhook). Chi module Payment duoc
 * inject truc tiep repository nay - module khac phai goi qua PaymentFacade.
 */
public interface PaymentWebhookEventRepository extends JpaRepository<PaymentWebhookEvent, UUID> {

    /** Kiem tra 1 webhook da duoc nhan truoc do chua, theo dung khoa dedupe UNIQUE(provider, order_code, payload_hash). */
    boolean existsByProviderAndOrderCodeAndPayloadHash(String provider, String orderCode, String payloadHash);
}
