package vn.taskconnect.task.infrastructure;

import java.time.Clock;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import vn.taskconnect.payment.api.PaymentFacade;
import vn.taskconnect.payment.api.dto.PendingEscrowEvent;
import vn.taskconnect.task.entity.TaskProcessedMessage;
import vn.taskconnect.task.repository.TaskProcessedMessageRepository;
import vn.taskconnect.task.service.TaskApplicationService;

/**
 * Doc dinh ky cac su kien PaymentHeld/PaymentFailed chua xu ly tu outbox cua module Payment (qua
 * PaymentFacade.pollUnpublishedEscrowEvents(), Task -> Payment dong bo da cho phep san) roi tu xu
 * ly TRUC TIEP trong cung process - THAY THE PaymentEscrowEventConsumer cu (dua tren
 * @RabbitListener, DA XOA cung RabbitMQ, quyet dinh nguoi dung 2026-10-15: modular monolith chay 1
 * tien trinh duy nhat khong can broker mang de goi ham noi bo giua 2 module). Van giu NGUYEN co
 * che dedupe (task_processed_messages, messageId = id dong outbox) - mo hinh phan phoi van la
 * "it nhat 1 lan" (2 tick quet co the cung nhat 1 dong chua danh dau xu ly xong neu lan truoc loi
 * giua chung), nen van bat buoc idempotent giong truoc, chi khac la "keo" (poll) thay vi "day"
 * (push qua broker).
 *
 * <p>Addendum (bao cao nguoi dung 2026-10-15: "bo RabbitMQ thi retry vo han, khac ban cu toi da 6
 * lan roi vao Dead Letter Queue") - poll() gio bat loi RIENG TUNG su kien (truoc day 1 su kien
 * loi se chan ca batch, cac su kien con lai phai cho den tick sau), va bao loi qua
 * PaymentFacade.recordEscrowEventFailure() de Payment tu quyet dinh khi nao bo cuoc (xem
 * OutboxPublisher.MAX_ATTEMPTS) - khoi phuc dung y nghia "thu toi da N lan roi dung spam" ma
 * khong can broker.
 */
@Component
class PaymentEscrowEventPollingJob {

    private static final int BATCH_SIZE = 50;

    private static final Logger log = LoggerFactory.getLogger(PaymentEscrowEventPollingJob.class);

    private final PaymentFacade paymentFacade;
    private final TaskApplicationService applicationService;
    private final TaskProcessedMessageRepository processedMessageRepository;
    private final Clock clock;

    PaymentEscrowEventPollingJob(PaymentFacade paymentFacade, TaskApplicationService applicationService,
            TaskProcessedMessageRepository processedMessageRepository, Clock clock) {
        this.paymentFacade = paymentFacade;
        this.applicationService = applicationService;
        this.processedMessageRepository = processedMessageRepository;
        this.clock = clock;
    }

    /**
     * Chay moi 2 giay (cung nhip voi PaymentOutboxRelayJob cu) - toi da 50 su kien moi lan. Bat
     * loi RIENG TUNG su kien (khac ban truoc 2026-10-15 chi co 1 vong for khong try/catch, 1 su
     * kien loi se nem exception thoat vong lap, chan luon cac su kien con lai trong batch den tick
     * sau) - 1 su kien loi KHONG duoc lam cac su kien tot khac phai cho.
     */
    @Scheduled(fixedDelay = 2000)
    public void poll() {
        List<PendingEscrowEvent> pending = paymentFacade.pollUnpublishedEscrowEvents(BATCH_SIZE);
        for (PendingEscrowEvent event : pending) {
            try {
                processOne(event);
            } catch (RuntimeException e) {
                log.warn("Xu ly su kien outbox that bai (se tu dong thu lai cho den khi het nguong) "
                        + "eventId={}, eventType={}, bookingId={}: {}", event.id(), event.eventType(),
                        event.bookingId(), e.getMessage());
                paymentFacade.recordEscrowEventFailure(event.id(), truncate(e.getMessage()));
            }
        }
    }

    /**
     * Xu ly dung 1 su kien trong 1 transaction duy nhat (dedupe-insert + nghiep vu that +
     * danh dau da xu ly) - neu buoc nghiep vu nem loi, CA transaction nay rollback (ke ca dong
     * dedupe vua insert), lan quet sau (2 giay) se thay lai dung su kien nay va thu lai tu dau
     * (tru khi da het nguong MAX_ATTEMPTS, xem poll()/OutboxPublisher.recordFailure()). Day la
     * atomic HON ban RabbitMQ cu (truoc day dedupe-insert va nghiep vu la 1 transaction, nhung
     * "danh dau published" lai la 1 transaction KHAC, tach roi o module Payment - co the lech neu
     * job cu crash giua chung).
     */
    @Transactional
    void processOne(PendingEscrowEvent event) {
        if (processedMessageRepository.existsById(event.id())) {
            return;
        }
        try {
            processedMessageRepository.saveAndFlush(TaskProcessedMessage.of(event.id(), clock.instant()));
        } catch (DataIntegrityViolationException e) {
            // 2 luot quet gan nhu dong thoi cung nhat trung 1 su kien - ben thua UNIQUE constraint
            // coi nhu ben kia dang/da xu ly, bo qua, khong goi nghiep vu lan 2.
            return;
        }
        switch (event.eventType()) {
            case "PaymentHeld" -> applicationService.finalizeAfterEscrowHeld(event.bookingId());
            case "PaymentFailed" -> applicationService.cancelAfterEscrowFailed(event.bookingId());
            default -> throw new IllegalStateException("eventType khong biet: " + event.eventType());
        }
        paymentFacade.markEscrowEventProcessed(event.id());
    }

    /** Cat gon thong diep loi cho vua cot payment_outbox_messages.last_error (VARCHAR(500)). */
    private String truncate(String message) {
        if (message == null) {
            return null;
        }
        return message.length() <= 500 ? message : message.substring(0, 500);
    }
}
