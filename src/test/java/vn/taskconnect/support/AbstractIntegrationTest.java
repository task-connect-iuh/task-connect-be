package vn.taskconnect.support;

import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Import;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.MariaDBContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;

/**
 * Base cho integration test: DB va Redis that qua Testcontainers, khong dung H2
 * (rule 40 - FULLTEXT va kieu du lieu khac nhau, test xanh ma production do).
 *
 * <p>Container tinh (static), dung chung cho ca lop test con de khoi dong mot lan.
 * Khong con RabbitMQ (bo 2026-10-15, quyet dinh nguoi dung - modular monolith chay 1 tien trinh
 * duy nhat khong can broker mang de goi ham noi bo giua Payment va Task, xem
 * PaymentEscrowEventPollingJob/OutboxPublisher).
 */
@Testcontainers
@SpringBootTest
@Import(SyncMailTestConfig.class)
public abstract class AbstractIntegrationTest {

    @Container
    @ServiceConnection
    static final MariaDBContainer<?> MARIADB = new MariaDBContainer<>(DockerImageName.parse("mariadb:11.4"));

    @Container
    @ServiceConnection
    static final GenericContainer<?> REDIS =
            new GenericContainer<>(DockerImageName.parse("redis:7-alpine")).withExposedPorts(6379);
}
