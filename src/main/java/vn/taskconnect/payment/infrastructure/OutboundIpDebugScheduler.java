package vn.taskconnect.payment.infrastructure;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

/**
 * TAM THOI: log IP outbound cua BE moi phut de kiem tra Render co doi IP hay
 * khong truoc khi whitelist o PayOS. Xoa file nay sau khi theo doi xong.
 */
@Component
public class OutboundIpDebugScheduler {

    private static final Logger log = LoggerFactory.getLogger(OutboundIpDebugScheduler.class);

    private final RestClient restClient = RestClient.create();

    @Scheduled(fixedRate = 60_000)
    public void logOutboundIp() {
        try {
            String ip = restClient.get()
                    .uri("https://api.ipify.org")
                    .retrieve()
                    .body(String.class);
            log.info("Outbound IP check: {}", ip);
        } catch (Exception e) {
            log.warn("Outbound IP check failed: {}", e.getMessage());
        }
    }
}
