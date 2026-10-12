package vn.taskconnect.payment.infrastructure;

import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.DirectExchange;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.QueueBuilder;
import org.springframework.amqp.core.TopicExchange;
import org.springframework.amqp.rabbit.config.RetryInterceptorBuilder;
import org.springframework.amqp.rabbit.config.SimpleRabbitListenerContainerFactory;
import org.springframework.amqp.rabbit.connection.ConnectionFactory;
import org.springframework.amqp.rabbit.retry.RejectAndDontRequeueRecoverer;
import org.springframework.boot.autoconfigure.amqp.SimpleRabbitListenerContainerFactoryConfigurer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Topology RabbitMQ cho luong thanh toan - exchange/queue dat ten dung theo
 * .claude/rules/13-async-messaging.md ("Exchange: taskconnect.payment", "Queue:
 * taskconnect.payment.held"). RabbitMQ la ha tang NOI BO trong cung 1 tien trinh (khong phai
 * event bus giua cac service - xem 00-architecture.md), publisher la PaymentOutboxRelayJob,
 * consumer duy nhat dot nay la PaymentEscrowEventConsumer (module Task, xem Javadoc class do ve
 * ly do dat o Task thay vi Booking). Moi queue co dead-letter queue rieng (DLQ) - vuot so lan
 * retry cua Spring AMQP se roi vao day de kiem tra thu cong, khong nuot loi.
 */
@Configuration
class PaymentRabbitConfig {

    static final String EXCHANGE = "taskconnect.payment";
    static final String ROUTING_HELD = "payment.held";
    static final String ROUTING_FAILED = "payment.failed";
    static final String QUEUE_HELD = "taskconnect.payment.held";
    static final String QUEUE_FAILED = "taskconnect.payment.failed";

    private static final String DLX = "taskconnect.payment.dlx";
    private static final String QUEUE_HELD_DLQ = QUEUE_HELD + ".dlq";
    private static final String QUEUE_FAILED_DLQ = QUEUE_FAILED + ".dlq";

    /**
     * Thay the container factory mac dinh cua Spring Boot (cung ten bean
     * "rabbitListenerContainerFactory", @ConditionalOnMissingBean nen dinh nghia lai o day se
     * duoc uu tien, ap dung cho MOI @RabbitListener trong toan ung dung - hien tai chi
     * PaymentEscrowEventConsumer, module Task) - them retry co backoff va day sang DLQ sau khi
     * het so lan thu, dung .claude/rules/13-async-messaging.md ("Retry co backoff, so lan lay tu
     * cau hinh. Vuot so lan: day sang dead letter queue de kiem tra thu cong, khong nuot loi").
     * Khong co dong nay, mac dinh Spring AMQP se requeue NGAY LAP TUC vo thoi han khi consumer
     * nem loi (vong lap redelivery lien tuc, "poison message") - cac queue da cau hinh
     * x-dead-letter-exchange tu truoc (xem paymentHeldQueue()/paymentFailedQueue()) nhung CHUA
     * bao gio duoc dung toi neu thieu RejectAndDontRequeueRecoverer nay.
     */
    @Bean
    SimpleRabbitListenerContainerFactory rabbitListenerContainerFactory(
            SimpleRabbitListenerContainerFactoryConfigurer configurer, ConnectionFactory connectionFactory) {
        SimpleRabbitListenerContainerFactory factory = new SimpleRabbitListenerContainerFactory();
        configurer.configure(factory, connectionFactory);
        factory.setAdviceChain(RetryInterceptorBuilder.stateless()
                .maxAttempts(5)
                .backOffOptions(1000, 2.0, 30_000)
                .recoverer(new RejectAndDontRequeueRecoverer())
                .build());
        return factory;
    }

    @Bean
    TopicExchange paymentExchange() {
        return new TopicExchange(EXCHANGE, true, false);
    }

    @Bean
    DirectExchange paymentDeadLetterExchange() {
        return new DirectExchange(DLX, true, false);
    }

    @Bean
    Queue paymentHeldQueue() {
        return QueueBuilder.durable(QUEUE_HELD)
                .withArgument("x-dead-letter-exchange", DLX)
                .withArgument("x-dead-letter-routing-key", QUEUE_HELD_DLQ)
                .build();
    }

    @Bean
    Queue paymentFailedQueue() {
        return QueueBuilder.durable(QUEUE_FAILED)
                .withArgument("x-dead-letter-exchange", DLX)
                .withArgument("x-dead-letter-routing-key", QUEUE_FAILED_DLQ)
                .build();
    }

    @Bean
    Queue paymentHeldDeadLetterQueue() {
        return QueueBuilder.durable(QUEUE_HELD_DLQ).build();
    }

    @Bean
    Queue paymentFailedDeadLetterQueue() {
        return QueueBuilder.durable(QUEUE_FAILED_DLQ).build();
    }

    @Bean
    Binding paymentHeldBinding(Queue paymentHeldQueue, TopicExchange paymentExchange) {
        return BindingBuilder.bind(paymentHeldQueue).to(paymentExchange).with(ROUTING_HELD);
    }

    @Bean
    Binding paymentFailedBinding(Queue paymentFailedQueue, TopicExchange paymentExchange) {
        return BindingBuilder.bind(paymentFailedQueue).to(paymentExchange).with(ROUTING_FAILED);
    }

    @Bean
    Binding paymentHeldDeadLetterBinding(Queue paymentHeldDeadLetterQueue, DirectExchange paymentDeadLetterExchange) {
        return BindingBuilder.bind(paymentHeldDeadLetterQueue).to(paymentDeadLetterExchange).with(QUEUE_HELD_DLQ);
    }

    @Bean
    Binding paymentFailedDeadLetterBinding(Queue paymentFailedDeadLetterQueue,
            DirectExchange paymentDeadLetterExchange) {
        return BindingBuilder.bind(paymentFailedDeadLetterQueue).to(paymentDeadLetterExchange)
                .with(QUEUE_FAILED_DLQ);
    }
}
