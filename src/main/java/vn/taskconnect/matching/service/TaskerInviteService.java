package vn.taskconnect.matching.service;

import java.time.Clock;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.taskconnect.booking.api.BookingFacade;
import vn.taskconnect.booking.api.PaymentMethod;
import vn.taskconnect.chat.api.ChatFacade;
import vn.taskconnect.chat.api.ChatSystemMessages;
import vn.taskconnect.common.exception.BusinessException;
import vn.taskconnect.common.exception.ErrorCode;
import vn.taskconnect.matching.api.TaskerInviteStatus;
import vn.taskconnect.matching.api.event.TaskerInviteAcceptedEvent;
import vn.taskconnect.matching.api.event.TaskerInviteCreatedEvent;
import vn.taskconnect.matching.api.event.TaskerInviteDeclinedEvent;
import vn.taskconnect.matching.dto.response.MyInviteResponse;
import vn.taskconnect.matching.dto.response.TaskerInviteResponse;
import vn.taskconnect.matching.entity.TaskerInvite;
import vn.taskconnect.matching.repository.TaskerInviteRepository;
import vn.taskconnect.task.api.TaskFacade;
import vn.taskconnect.task.api.TaskStatus;
import vn.taskconnect.task.api.dto.TaskSummary;
import vn.taskconnect.user.api.UserFacade;
import vn.taskconnect.user.api.dto.ServiceCategorySummary;
import vn.taskconnect.user.api.dto.UserProfileSummary;

/**
 * Nghiep vu luong "Poster moi Tasker" - mirror TaskApplicationService.confirm()/reject()
 * nhung theo huong nguoc lai (Poster chu dong moi, khong cho Tasker tu ung tuyen).
 *
 * <p>Addendum 2026-10-07 (quyet dinh nguoi dung): accept() tu dot nay CO tao Booking/escrow that
 * (truoc day chi doi trang thai Task/Invite, xem docs/TASK-MODULE-SPLIT.md) - vong doi di
 * chuyen/lam/bao xong/nghiem thu moi them o Booking can mot booking row that de bam vao, va luong
 * invite truc tiep nay dang la duong duy nhat Tasker nhan viec ma KHONG di qua
 * TaskApplicationService.confirm() (noi da tao Booking tu 2026-10-02). PaymentMethod mac dinh
 * FULL_ESCROW cho luong nay (khong co UI chon phuong thuc nhu confirm()) - xem OQ-13 trong
 * docs/OPEN-QUESTIONS.md, CHUA phai quyet dinh chinh thuc, chi la gia tri tam dung de khong chan
 * tien do.
 */
@Service
public class TaskerInviteService {

    private final TaskerInviteRepository inviteRepository;
    private final TaskFacade taskFacade;
    private final UserFacade userFacade;
    private final AiSuggestionService aiSuggestionService;
    private final ChatFacade chatFacade;
    private final BookingFacade bookingFacade;
    private final ApplicationEventPublisher eventPublisher;
    private final Clock clock;

    public TaskerInviteService(TaskerInviteRepository inviteRepository, TaskFacade taskFacade, UserFacade userFacade,
            AiSuggestionService aiSuggestionService, ChatFacade chatFacade, BookingFacade bookingFacade,
            ApplicationEventPublisher eventPublisher, Clock clock) {
        this.inviteRepository = inviteRepository;
        this.taskFacade = taskFacade;
        this.userFacade = userFacade;
        this.aiSuggestionService = aiSuggestionService;
        this.chatFacade = chatFacade;
        this.bookingFacade = bookingFacade;
        this.eventPublisher = eventPublisher;
        this.clock = clock;
    }

    /**
     * Poster tao loi moi truc tiep cho mot Tasker. Chan: task khong ton tai/khong thuoc ve
     * Poster nay (TASK_NOT_FOUND), task khong con OPEN (TASK_NOT_OPEN), da moi Tasker nay roi
     * (ALREADY_INVITED - kiem tra truoc de thong bao ro, du DB co UNIQUE constraint chan lai
     * lan nua). Xoa cache goi y cua task nay (AiSuggestionService) va publish
     * TaskerInviteCreatedEvent trong CHINH transaction dang mo, mirror dung cach
     * AuthService.issueAndDispatchVerificationOtp() publish EmailVerificationRequestedEvent.
     */
    @Transactional
    public TaskerInviteResponse create(UUID posterId, UUID taskId, UUID taskerId) {
        TaskSummary task = taskFacade.findTask(taskId)
                .filter(t -> t.posterId().equals(posterId))
                .orElseThrow(() -> new BusinessException(ErrorCode.TASK_NOT_FOUND));
        if (task.status() != TaskStatus.OPEN) {
            throw new BusinessException(ErrorCode.TASK_NOT_OPEN);
        }
        if (taskerId.equals(posterId)) {
            throw new BusinessException(ErrorCode.CANNOT_INVITE_SELF);
        }
        if (inviteRepository.findByTaskIdAndTaskerId(taskId, taskerId).isPresent()) {
            throw new BusinessException(ErrorCode.ALREADY_INVITED);
        }

        TaskerInvite invite = TaskerInvite.create(UUID.randomUUID(), taskId, taskerId, clock.instant());
        try {
            inviteRepository.saveAndFlush(invite);
        } catch (DataIntegrityViolationException e) {
            throw new BusinessException(ErrorCode.ALREADY_INVITED);
        }

        aiSuggestionService.invalidateCache(taskId);
        eventPublisher.publishEvent(new TaskerInviteCreatedEvent(invite.getId(), taskId, taskerId, posterId));
        return toResponse(invite);
    }

    /**
     * Tasker chap nhan mot loi moi - invite chuyen ACCEPTED, Task chuyen ASSIGNED qua
     * TaskFacade.assignTask() (khong tu doi trang thai Task truc tiep - module Matching
     * khong duoc sua entity cua module Task, xem ranh gioi module). Mo luon 1 kenh chat giua
     * Poster/Tasker (yeu cau nguoi dung: "khi an nhan viec thi 2 ben se mo 1 doan chat") - tao
     * 1 dong task_applications "vo chua" qua TaskFacade.createAcceptedApplicationForExternalInvite()
     * de co applicationId hop le cho ChatFacade (chat_channels.application_id la FK toi
     * task_applications, khong biet gi ve tasker_invites), roi goi notifyApplicationConfirmed()
     * y het TaskApplicationService.confirm() - lazy-create kenh + 1 SYSTEM message.
     *
     * <p>Tu 2026-10-07 (xem Javadoc class): tao luon Booking that qua BookingFacade.
     * createFromApplication() SAU khi co applicationId hop le - cung thu tu voi confirm()
     * (TaskApplicationService): tao booking/giu tien TRUOC, roi moi goi chatFacade. Nem
     * MISSING_AGREED_PRICE/MISSING_SCHEDULED_AT neu task chua co budgetAmount/scheduledAt, cung
     * 2 gate voi confirm() - loi moi truc tiep khong co buoc thuong luong gia nen fee_base luon
     * lay tu budgetAmount, khong co proposedPrice nhu don ung tuyen thuong.
     */
    @Transactional
    public TaskerInviteResponse accept(UUID taskerId, UUID taskId, UUID inviteId) {
        TaskerInvite invite = requireOwnedPendingInvite(taskerId, taskId, inviteId);
        TaskSummary task = taskFacade.findTask(taskId).orElseThrow(() -> new BusinessException(ErrorCode.TASK_NOT_FOUND));
        if (task.budgetAmount() == null) {
            throw new BusinessException(ErrorCode.MISSING_AGREED_PRICE);
        }
        if (task.scheduledAt() == null) {
            throw new BusinessException(ErrorCode.MISSING_SCHEDULED_AT);
        }

        invite.accept(clock.instant());
        taskFacade.assignTask(taskId, task.posterId());

        Instant now = clock.instant();
        UUID applicationId = taskFacade.createAcceptedApplicationForExternalInvite(taskId, taskerId, invite.getId());
        bookingFacade.createFromApplication(applicationId, taskId, task.posterId(), taskerId, task.budgetAmount(),
                PaymentMethod.FULL_ESCROW, task.scheduledAt());
        chatFacade.notifyApplicationConfirmed(applicationId,
                ChatSystemMessages.taskerConfirmed(resolveDisplayName(task.posterId())), now);
        // Bao Poster da moi biet Tasker vua nhan loi moi (2026-10-28) - task da ASSIGNED, booking da tao nen Poster khong tu thay doi gi.
        eventPublisher.publishEvent(
                new TaskerInviteAcceptedEvent(invite.getId(), taskId, applicationId, taskerId, task.posterId()));
        return toResponse(invite);
    }

    /** Ten hien thi cua 1 tai khoan, null-an-toan neu khong tim duoc profile - dung cho SYSTEM message. */
    private String resolveDisplayName(UUID accountId) {
        return userFacade.findProfile(accountId).map(UserProfileSummary::fullName).orElse(null);
    }

    /** Tasker tu choi mot loi moi - chuyen DECLINED, khong dong den Task hay cac loi moi khac. */
    @Transactional
    public TaskerInviteResponse decline(UUID taskerId, UUID taskId, UUID inviteId) {
        TaskerInvite invite = requireOwnedPendingInvite(taskerId, taskId, inviteId);
        invite.decline(clock.instant());
        // Bao Poster da moi biet Tasker vua tu choi (2026-10-28) de co the moi nguoi khac.
        TaskSummary task = taskFacade.findTask(taskId)
                .orElseThrow(() -> new BusinessException(ErrorCode.TASK_NOT_FOUND));
        eventPublisher.publishEvent(new TaskerInviteDeclinedEvent(invite.getId(), taskId, taskerId, task.posterId()));
        return toResponse(invite);
    }

    /**
     * Toan bo loi moi cua mot Task, dung cho Poster xem lai da moi ai (UI "Tasker goi y" seed
     * trang thai nut Moi/dem so da moi khi vao lai trang - xem SuggestedTaskersPanel.tsx).
     * Chan task khong thuoc ve Poster nay, mirror create().
     */
    @Transactional(readOnly = true)
    public List<TaskerInviteResponse> listInvitesForTask(UUID posterId, UUID taskId) {
        taskFacade.findTask(taskId)
                .filter(t -> t.posterId().equals(posterId))
                .orElseThrow(() -> new BusinessException(ErrorCode.TASK_NOT_FOUND));
        return inviteRepository.findByTaskId(taskId).stream().map(this::toResponse).toList();
    }

    /**
     * Toan bo loi moi (moi trang thai) ma chinh Tasker dang goi da nhan duoc - dung cho man
     * "Loi moi ban nhan duoc" (FE: getMyInvites(), xem api/matching.ts). Bo qua loi moi tro toi
     * mot Task da bi xoa/khong con doc duoc qua TaskFacade (khong nen xay ra o quy mo hien tai,
     * nhung khong de crash ca danh sach vi mot ban ghi le).
     */
    @Transactional(readOnly = true)
    public List<MyInviteResponse> listMyInvites(UUID taskerId) {
        List<TaskerInvite> invites = inviteRepository.findByTaskerIdOrderByCreatedAtDesc(taskerId);
        if (invites.isEmpty()) {
            return List.of();
        }
        Map<UUID, String> categoryNameById = userFacade.listActiveServiceCategories().stream()
                .collect(Collectors.toMap(ServiceCategorySummary::id, ServiceCategorySummary::name));
        Map<UUID, String> posterNameById = new HashMap<>();
        return invites.stream()
                .map(invite -> taskFacade.findTask(invite.getTaskId()).map(task -> {
                    String posterName = posterNameById.computeIfAbsent(task.posterId(),
                            id -> userFacade.findProfile(id).map(UserProfileSummary::fullName).orElse(null));
                    return new MyInviteResponse(invite.getId(), invite.getStatus(), invite.getCreatedAt(),
                            invite.getRespondedAt(), task.id(), task.title(), task.addressText(),
                            task.lat(), task.lng(),
                            task.budgetAmount(), task.scheduledAt(), task.status(), task.categoryId(),
                            categoryNameById.get(task.categoryId()), posterName, List.of());
                }).orElse(null))
                .filter(response -> response != null)
                .toList();
    }

    /** Kiem tra loi moi ton tai, thuoc dung Task, thuoc dung Tasker dang goi, va con PENDING. */
    private TaskerInvite requireOwnedPendingInvite(UUID taskerId, UUID taskId, UUID inviteId) {
        TaskerInvite invite = inviteRepository.findByIdAndTaskId(inviteId, taskId)
                .filter(i -> i.getTaskerId().equals(taskerId))
                .orElseThrow(() -> new BusinessException(ErrorCode.INVITE_NOT_FOUND));
        if (invite.getStatus() != TaskerInviteStatus.PENDING) {
            throw new BusinessException(ErrorCode.INVITE_NOT_PENDING);
        }
        return invite;
    }

    private TaskerInviteResponse toResponse(TaskerInvite invite) {
        UserProfileSummary profile = userFacade.findProfile(invite.getTaskerId()).orElse(null);
        return new TaskerInviteResponse(invite.getId(), invite.getTaskerId(),
                profile != null ? profile.fullName() : null, profile != null ? profile.avatarUrl() : null,
                invite.getStatus(), invite.getCreatedAt(), invite.getRespondedAt());
    }
}
