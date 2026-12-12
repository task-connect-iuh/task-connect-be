package vn.taskconnect.support;

import org.springframework.beans.factory.config.BeanFactoryPostProcessor;
import org.springframework.beans.factory.support.BeanDefinitionRegistry;
import org.springframework.beans.factory.support.RootBeanDefinition;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.core.task.SyncTaskExecutor;

/**
 * Thay bean "notificationExecutor" (ThreadPoolTaskExecutor that, xem
 * NotificationAsyncConfig) bang SyncTaskExecutor trong test: method
 * {@code @Async("notificationExecutor")} chay dong bo tren cung luong goi, ket qua co
 * ngay khi method service tra ve - khong can Awaitility hay Thread.sleep de cho luong
 * bat dong bo (rule 40 cam Thread.sleep).
 *
 * <p>KHONG khai bao {@code @Bean("notificationExecutor")} trung ten nhu truoc (sua 2026-11-22):
 * cau hinh {@code @Import} tu lop test duoc dang ky TRUOC khi component scan quet toi
 * NotificationAsyncConfig, nen voi allow-bean-definition-overriding bean THAT dang ky sau
 * lai ghi de bean test (log "Overriding bean definition for bean 'notificationExecutor'...
 * replacing [... SyncMailTestConfig] with [... NotificationAsyncConfig]"). Ket qua: mail van
 * gui tren luong ntf-mail-*, test doc mock ngay sau khi service tra ve bi race (vd
 * AuthPasswordResetServiceTest.should_revokeAllRefreshTokens_when_resetSucceeds "zero
 * interactions"). BeanFactoryPostProcessor chay sau khi MOI dinh nghia bean da dang ky xong
 * va truoc khi bean nao duoc tao, nen thay the o day luon co hieu luc.
 */
@TestConfiguration
public class SyncMailTestConfig {

    private static final String NOTIFICATION_EXECUTOR = "notificationExecutor";

    /** Static de Spring tao som, khong ep khoi tao som chinh lop cau hinh nay. */
    @Bean
    static BeanFactoryPostProcessor syncNotificationExecutorPostProcessor() {
        return beanFactory -> {
            BeanDefinitionRegistry registry = (BeanDefinitionRegistry) beanFactory;
            if (registry.containsBeanDefinition(NOTIFICATION_EXECUTOR)) {
                registry.removeBeanDefinition(NOTIFICATION_EXECUTOR);
            }
            registry.registerBeanDefinition(NOTIFICATION_EXECUTOR, new RootBeanDefinition(SyncTaskExecutor.class));
        };
    }
}
