package vn.taskconnect.complaint.service;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.taskconnect.admin.api.AdminFacade;
import vn.taskconnect.auth.api.AccountRole;
import vn.taskconnect.auth.api.AuthFacade;
import vn.taskconnect.auth.api.dto.AccountSummary;
import vn.taskconnect.booking.api.BookingFacade;
import vn.taskconnect.booking.api.BookingStatus;
import vn.taskconnect.booking.api.PaymentMethod;
import vn.taskconnect.booking.api.dto.BookingSummary;
import vn.taskconnect.common.config.AppFrontendProperties;
import vn.taskconnect.common.exception.BusinessException;
import vn.taskconnect.common.exception.ErrorCode;
import vn.taskconnect.common.storage.S3PresignedUploadService;
import vn.taskconnect.complaint.api.AttachmentFileType;
import vn.taskconnect.complaint.api.ComplaintFacade;
import vn.taskconnect.complaint.api.ComplaintMessageType;
import vn.taskconnect.complaint.api.ComplaintOutcome;
import vn.taskconnect.complaint.api.ComplaintReason;
import vn.taskconnect.complaint.api.ComplaintStatus;
import vn.taskconnect.complaint.api.ProposalStatus;
import vn.taskconnect.complaint.api.RefundObligationStatus;
import vn.taskconnect.complaint.api.VerdictType;
import vn.taskconnect.complaint.api.dto.ComplaintMessageSummary;
import vn.taskconnect.complaint.api.dto.ComplaintSummary;
import vn.taskconnect.complaint.api.dto.RefundObligationSummary;
import vn.taskconnect.complaint.api.event.ComplaintFiledEvent;
import vn.taskconnect.complaint.api.event.ComplaintProposalRejectedEvent;
import vn.taskconnect.complaint.api.event.ComplaintProposalSentEvent;
import vn.taskconnect.complaint.api.event.ComplaintVerdictGivenEvent;
import vn.taskconnect.complaint.entity.Complaint;
import vn.taskconnect.complaint.entity.ComplaintMessage;
import vn.taskconnect.complaint.entity.ComplaintMessageAttachment;
import vn.taskconnect.complaint.entity.RefundObligation;
import vn.taskconnect.complaint.infrastructure.ComplaintWebSocketPublisher;
import vn.taskconnect.complaint.repository.ComplaintMessageAttachmentRepository;
import vn.taskconnect.complaint.repository.ComplaintMessageRepository;
import vn.taskconnect.complaint.repository.ComplaintRepository;
import vn.taskconnect.complaint.repository.RefundObligationRepository;
import vn.taskconnect.payment.api.PaymentFacade;
import vn.taskconnect.payment.api.dto.BankAccountSummary;
import vn.taskconnect.payment.api.dto.PaymentCheckoutLinkResult;

/**
 * Trien khai duy nhat cua ComplaintFacade - khong module nao khac duoc implements interface nay.
 * Phu thuoc BookingFacade (doc trang thai/thoi diem hoan tat), PaymentFacade (tai khoan ngan hang,
 * checkout/payout PayOS), AdminFacade (tham so he thong), AuthFacade (xac dinh ADMIN khi sendMessage
 * dung chung 1 endpoint cho ca 3 vai tro - xem Javadoc requireParticipantOrAdmin()), UserFacade qua
 * sanctionUntil (giveVerdict).
 */
@Service
class ComplaintFacadeImpl implements ComplaintFacade {

    private static final int MAX_ATTACHMENTS_PER_COMPLAINT = 8;
    private static final long TASKER_REFUND_SHARE_PERCENT = 92;
    /** Cung TTL voi ChatService.ATTACHMENT_GET_URL_TTL - du dai 1 phien xem thread khieu nai. */
    private static final Duration ATTACHMENT_GET_URL_TTL = Duration.ofMinutes(15);

    private final ComplaintRepository complaintRepository;
    private final ComplaintMessageRepository messageRepository;
    private final ComplaintMessageAttachmentRepository attachmentRepository;
    private final RefundObligationRepository refundObligationRepository;
    private final BookingFacade bookingFacade;
    private final PaymentFacade paymentFacade;
    private final AdminFacade adminFacade;
    private final AuthFacade authFacade;
    private final S3PresignedUploadService s3Service;
    private final vn.taskconnect.user.api.UserFacade userFacade;
    private final ComplaintWebSocketPublisher publisher;
    private final AppFrontendProperties frontendProperties;
    private final Clock clock;
    private final ApplicationEventPublisher eventPublisher;

    ComplaintFacadeImpl(ComplaintRepository complaintRepository, ComplaintMessageRepository messageRepository,
            ComplaintMessageAttachmentRepository attachmentRepository,
            RefundObligationRepository refundObligationRepository, BookingFacade bookingFacade,
            PaymentFacade paymentFacade, AdminFacade adminFacade, AuthFacade authFacade,
            vn.taskconnect.user.api.UserFacade userFacade, ComplaintWebSocketPublisher publisher,
            AppFrontendProperties frontendProperties, Clock clock, S3PresignedUploadService s3Service,
            ApplicationEventPublisher eventPublisher) {
        this.complaintRepository = complaintRepository;
        this.messageRepository = messageRepository;
        this.attachmentRepository = attachmentRepository;
        this.refundObligationRepository = refundObligationRepository;
        this.bookingFacade = bookingFacade;
        this.paymentFacade = paymentFacade;
        this.adminFacade = adminFacade;
        this.authFacade = authFacade;
        this.userFacade = userFacade;
        this.publisher = publisher;
        this.s3Service = s3Service;
        this.frontendProperties = frontendProperties;
        this.clock = clock;
        this.eventPublisher = eventPublisher;
    }

    @Override
    @Transactional
    public ComplaintSummary fileComplaint(UUID posterId, UUID bookingId, ComplaintReason reason, String description,
            ComplaintOutcome requestedOutcome, Long requestedAmount, UUID refundBankAccountId) {
        BookingSummary booking = bookingFacade.findById(bookingId).orElseThrow(() -> new BusinessException(
                ErrorCode.CPL_BOOKING_NOT_COMPLETED));
        if (!posterId.equals(booking.posterId())) {
            throw new BusinessException(ErrorCode.CPL_NOT_PARTICIPANT);
        }
        if (booking.status() != BookingStatus.COMPLETED || booking.completedAt() == null) {
            throw new BusinessException(ErrorCode.CPL_BOOKING_NOT_COMPLETED);
        }
        Instant now = clock.instant();
        // Doc truc tiep cot snapshot complaintDeadlineAt (chot luc booking COMPLETED) thay vi
        // tinh lai tu AdminFacade.getComplaintWindowHours() hien tai - xem Javadoc
        // BookingSummary.complaintDeadlineAt() va design_handoff_system_parameters/README.md muc 2.3.
        // V134 backfill dam bao cot nay khong null cho booking COMPLETED nao.
        if (now.isAfter(booking.complaintDeadlineAt())) {
            throw new BusinessException(ErrorCode.CPL_WINDOW_EXPIRED);
        }
        if (complaintRepository.existsByBookingId(bookingId)) {
            throw new BusinessException(ErrorCode.CPL_ALREADY_EXISTS);
        }
        requireOwnedVerifiedBankAccount(posterId, refundBankAccountId);

        Instant negotiationExpiresAt = now.plus(Duration.ofHours(adminFacade.getComplaintNegotiationHours()));
        Complaint complaint = Complaint.open(UUID.randomUUID(), bookingId, posterId, booking.taskerId(), reason,
                description, requestedOutcome, requestedAmount, refundBankAccountId, negotiationExpiresAt, now);
        complaintRepository.save(complaint);
        ComplaintMessage system = saveSystemMessage(complaint.getId(), "Poster da mo khieu nai.", now);
        publisher.publishMessage(complaint.getId(), toMessageSummary(system));
        eventPublisher.publishEvent(new ComplaintFiledEvent(complaint.getId(), complaint.getTaskerId()));
        return toSummary(complaint);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<ComplaintSummary> findComplaintByBooking(UUID bookingId) {
        return complaintRepository.findByBookingId(bookingId).map(this::toSummary);
    }

    @Override
    @Transactional(readOnly = true)
    public List<ComplaintSummary> listForPoster(UUID posterId) {
        return complaintRepository.findByPosterId(posterId).stream()
                .sorted(Comparator.comparing(Complaint::getCreatedAt).reversed())
                .map(this::toSummary).toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<ComplaintSummary> listForTasker(UUID taskerId) {
        return complaintRepository.findByTaskerId(taskerId).stream()
                .sorted(Comparator.comparing(Complaint::getCreatedAt).reversed())
                .map(this::toSummary).toList();
    }

    @Override
    @Transactional(readOnly = true)
    public Page<ComplaintSummary> listForAdmin(List<ComplaintStatus> statuses, ComplaintReason reason, Pageable pageable) {
        Page<Complaint> page = reason == null ? complaintRepository.findByStatusIn(statuses, pageable)
                : complaintRepository.findByStatusInAndReason(statuses, reason, pageable);
        return page.map(this::toSummary);
    }

    @Override
    @Transactional(readOnly = true)
    public long countComplaintsInvolving(UUID accountId) {
        return complaintRepository.countByPosterIdOrTaskerId(accountId, accountId);
    }

    @Override
    @Transactional(readOnly = true)
    public long countAllComplaints() {
        return complaintRepository.count();
    }

    @Override
    @Transactional(readOnly = true)
    public long countComplaintsByStatuses(List<ComplaintStatus> statuses) {
        return complaintRepository.countByStatusIn(statuses);
    }

    @Override
    @Transactional(readOnly = true)
    public long countOpenComplaintsForPoster(UUID posterId) {
        return complaintRepository.countByPosterIdAndStatusIn(posterId,
                List.of(ComplaintStatus.NEGOTIATING, ComplaintStatus.ARBITRATION));
    }

    @Override
    @Transactional(readOnly = true)
    public long countComplaintsAgainstTasker(UUID taskerId) {
        return complaintRepository.countByTaskerId(taskerId);
    }

    @Override
    @Transactional(readOnly = true)
    public boolean isParticipantOrAdmin(UUID complaintId, UUID accountId) {
        return complaintRepository.findById(complaintId)
                .map(complaint -> isParticipant(complaint, accountId) || isAdmin(accountId))
                .orElse(false);
    }

    @Override
    @Transactional(readOnly = true)
    public long sumPendingRefundObligationAmount() {
        return refundObligationRepository.sumPendingTaskerAmount();
    }

    @Override
    @Transactional
    public void withdraw(UUID complaintId, UUID requestingUserId) {
        Complaint complaint = requireComplaint(complaintId);
        if (!complaint.getPosterId().equals(requestingUserId)) {
            throw new BusinessException(ErrorCode.CPL_NOT_PARTICIPANT);
        }
        Instant now = clock.instant();
        try {
            complaint.withdraw(now);
        } catch (IllegalStateException e) {
            throw new BusinessException(ErrorCode.CPL_CANNOT_WITHDRAW);
        }
        complaintRepository.save(complaint);
        ComplaintMessage system = saveSystemMessage(complaintId, "Poster da rut khieu nai.", now);
        publisher.publishMessage(complaintId, toMessageSummary(system));
        publisher.publishStatusChange(complaintId, toSummary(complaint));
    }

    @Override
    @Transactional
    public ComplaintSummary updateRefundBankAccount(UUID complaintId, UUID requestingUserId, UUID bankAccountId) {
        Complaint complaint = requireComplaint(complaintId);
        if (!complaint.getPosterId().equals(requestingUserId)) {
            throw new BusinessException(ErrorCode.CPL_NOT_PARTICIPANT);
        }
        requireOwnedVerifiedBankAccount(requestingUserId, bankAccountId);
        Instant now = clock.instant();
        try {
            complaint.updateRefundBankAccount(bankAccountId, now);
        } catch (IllegalStateException e) {
            throw new BusinessException(ErrorCode.CPL_CANNOT_WITHDRAW);
        }
        complaintRepository.save(complaint);
        return toSummary(complaint);
    }

    @Override
    @Transactional
    public ComplaintMessageSummary sendMessage(UUID complaintId, UUID senderId, String body,
            List<String> attachmentFileUrls) {
        if ((body == null || body.isBlank()) && (attachmentFileUrls == null || attachmentFileUrls.isEmpty())) {
            throw new BusinessException(ErrorCode.CPL_MESSAGE_EMPTY);
        }
        Complaint complaint = requireComplaint(complaintId);
        requireParticipantOrAdmin(complaint, senderId);
        requireAttachmentBudget(complaintId, attachmentFileUrls);
        Instant now = clock.instant();
        ComplaintMessage message = ComplaintMessage.message(UUID.randomUUID(), complaintId, senderId, body, now);
        messageRepository.save(message);
        saveAttachments(message.getId(), attachmentFileUrls, now);
        ComplaintMessageSummary summary = toMessageSummary(message);
        publisher.publishMessage(complaintId, summary);
        return summary;
    }

    @Override
    @Transactional
    public ComplaintMessageSummary sendProposal(UUID complaintId, UUID senderId, long amount, String note,
            boolean isRedoOffer, List<String> reworkItems) {
        Complaint complaint = requireComplaint(complaintId);
        if (isAdmin(senderId)) {
            throw new BusinessException(ErrorCode.CPL_ADMIN_CANNOT_PROPOSE);
        }
        requireParticipant(complaint, senderId);
        requireNegotiating(complaint);
        if (isRedoOffer && (reworkItems == null || reworkItems.isEmpty())) {
            throw new BusinessException(ErrorCode.CPL_REWORK_ITEMS_REQUIRED);
        }

        Instant now = clock.instant();
        messageRepository.findTopByComplaintIdAndMessageTypeAndProposalStatusOrderByCreatedAtDesc(complaintId,
                ComplaintMessageType.PROPOSAL, ProposalStatus.PENDING)
                .filter(existing -> senderId.equals(existing.getSenderAccountId()))
                .ifPresent(existing -> {
                    existing.markProposalSuperseded(now);
                    messageRepository.save(existing);
                });

        ComplaintMessage proposal = ComplaintMessage.proposal(UUID.randomUUID(), complaintId, senderId,
                isRedoOffer ? 0 : amount, note, isRedoOffer, joinReworkItems(reworkItems), now);
        messageRepository.save(proposal);
        ComplaintMessageSummary summary = toMessageSummary(proposal);
        publisher.publishMessage(complaintId, summary);
        eventPublisher.publishEvent(new ComplaintProposalSentEvent(complaintId, complaint.getPosterId(),
                complaint.getTaskerId(), senderId, senderId.equals(complaint.getPosterId()), isRedoOffer, amount));
        return summary;
    }

    @Override
    @Transactional
    public ComplaintSummary acceptProposal(UUID complaintId, UUID messageId, UUID userId) {
        Complaint complaint = requireComplaint(complaintId);
        ComplaintMessage proposal = requireProposal(complaintId, messageId);
        if (userId.equals(proposal.getSenderAccountId())) {
            throw new BusinessException(ErrorCode.CPL_CANNOT_ACCEPT_OWN_PROPOSAL);
        }
        requireParticipant(complaint, userId);

        Instant now = clock.instant();
        proposal.markProposalAccepted(now);
        messageRepository.save(proposal);
        complaint.markAgreed(now);
        if (proposal.isRedoOffer()) {
            complaint.setReworkItems(proposal.getReworkItems());
            complaintRepository.save(complaint);
            try {
                bookingFacade.startRework(complaint.getBookingId(), adminFacade.getReworkDeadlineDefaultDays());
            } catch (BusinessException e) {
                throw new BusinessException(ErrorCode.CPL_REWORK_NOT_ALLOWED);
            }
        } else {
            complaintRepository.save(complaint);
            if (proposal.getProposalAmount() != null && proposal.getProposalAmount() > 0) {
                createRefundObligation(complaint, proposal.getProposalAmount(), now);
            }
        }
        publisher.publishMessage(complaintId, toMessageSummary(proposal));
        String acceptedMessage = proposal.isRedoOffer() ? "De xuat lam lai da duoc chap nhan."
                : "De xuat hoan tien da duoc chap nhan.";
        ComplaintMessage system = saveSystemMessage(complaintId, acceptedMessage, now);
        publisher.publishMessage(complaintId, toMessageSummary(system));
        ComplaintSummary summary = toSummary(complaint);
        publisher.publishStatusChange(complaintId, summary);
        return summary;
    }

    @Override
    @Transactional
    public void rejectProposal(UUID complaintId, UUID messageId, UUID userId) {
        Complaint complaint = requireComplaint(complaintId);
        ComplaintMessage proposal = requireProposal(complaintId, messageId);
        requireParticipant(complaint, userId);

        Instant now = clock.instant();
        proposal.markProposalRejected(now);
        messageRepository.save(proposal);
        publisher.publishMessage(complaintId, toMessageSummary(proposal));
        ComplaintMessage system = saveSystemMessage(complaintId, "De xuat hoan tien da bi tu choi.", now);
        publisher.publishMessage(complaintId, toMessageSummary(system));
        UUID proposerId = proposal.getSenderAccountId();
        eventPublisher.publishEvent(new ComplaintProposalRejectedEvent(complaintId, proposerId, userId,
                proposerId.equals(complaint.getPosterId())));
    }

    @Override
    @Transactional(readOnly = true)
    public List<ComplaintMessageSummary> listMessages(UUID complaintId, UUID viewerId) {
        boolean viewerIsAdmin = isAdmin(viewerId);
        return messageRepository.findByComplaintIdOrderByCreatedAtAsc(complaintId).stream()
                .filter(m -> !m.isEvidenceRequestPrivate() || viewerIsAdmin
                        || viewerId.equals(m.getEvidenceRequestTargetUserId()))
                .map(this::toMessageSummary).toList();
    }

    @Override
    @Transactional
    public ComplaintSummary requestArbitration(UUID complaintId, UUID requestingUserId) {
        Complaint complaint = requireComplaint(complaintId);
        requireParticipant(complaint, requestingUserId);
        requireNegotiating(complaint);

        Instant now = clock.instant();
        complaint.escalateToArbitration(now);
        complaintRepository.save(complaint);
        ComplaintMessage system = saveSystemMessage(complaintId, "Mot ben da yeu cau Admin phan xu.", now);
        publisher.publishMessage(complaintId, toMessageSummary(system));
        ComplaintSummary summary = toSummary(complaint);
        publisher.publishStatusChange(complaintId, summary);
        return summary;
    }

    @Override
    @Transactional
    public void escalateToArbitration(UUID complaintId) {
        Complaint complaint = complaintRepository.findById(complaintId)
                .orElseThrow(() -> new IllegalStateException("Khieu nai " + complaintId + " khong ton tai."));
        Instant now = clock.instant();
        complaint.escalateToArbitration(now);
        complaintRepository.save(complaint);
        ComplaintMessage system = saveSystemMessage(complaintId, "Het han thuong luong, chuyen sang phan xu Admin.",
                now);
        publisher.publishMessage(complaintId, toMessageSummary(system));
        publisher.publishStatusChange(complaintId, toSummary(complaint));
    }

    @Override
    @Transactional
    public ComplaintMessageSummary sendEvidenceRequest(UUID complaintId, UUID adminId, UUID targetUserId,
            String body, Instant dueAt, boolean isPrivate) {
        Complaint complaint = requireComplaint(complaintId);
        requireArbitration(complaint);
        Instant now = clock.instant();
        ComplaintMessage request = ComplaintMessage.evidenceRequest(UUID.randomUUID(), complaintId, adminId,
                targetUserId, body, dueAt, isPrivate, now);
        messageRepository.save(request);
        ComplaintMessageSummary summary = toMessageSummary(request);
        // isPrivate = true thi KHONG broadcast qua topic chung /topic/complaint/{id} (Poster/Tasker
        // cung subscribe 1 topic, khong co co che loc theo nguoi nhan o tang WebSocket) - neu khong se
        // lo tin nhan rieng tu cho ca ben khong duoc nhac den ngay khi no vua gui. Ben duoc nhac den se
        // thay tin nhan nay o lan fetch REST ke tiep (listMessages() da loc dung o tren).
        if (!isPrivate) {
            publisher.publishMessage(complaintId, summary);
        }
        return summary;
    }

    @Override
    @Transactional
    public ComplaintSummary giveVerdict(UUID complaintId, UUID adminId, VerdictType verdictType, Long refundAmount,
            String reason, Integer sanctionDays, Integer reworkDeadlineDays, List<String> reworkItems) {
        Complaint complaint = requireComplaint(complaintId);
        requireArbitration(complaint);
        if (reason == null || reason.isBlank()) {
            throw new BusinessException(ErrorCode.CPL_VERDICT_REASON_REQUIRED);
        }
        if (sanctionDays != null && sanctionDays < 0) {
            throw new BusinessException(ErrorCode.CPL_SANCTION_DAYS_INVALID);
        }
        if (verdictType == VerdictType.REFUND_POSTER) {
            long cap = verdictAmountCap(complaint);
            if (refundAmount == null || refundAmount < 0 || refundAmount > cap) {
                throw new BusinessException(ErrorCode.CPL_VERDICT_AMOUNT_INVALID);
            }
        }
        if (verdictType == VerdictType.REQUIRE_REDO) {
            if (complaint.isReopened()) {
                throw new BusinessException(ErrorCode.CPL_REWORK_NOT_ALLOWED);
            }
            if (reworkDeadlineDays == null || reworkDeadlineDays <= 0 || reworkItems == null
                    || reworkItems.isEmpty()) {
                throw new BusinessException(ErrorCode.CPL_REWORK_ITEMS_REQUIRED);
            }
        }

        Instant now = clock.instant();
        boolean wasReopened = complaint.isReopened();
        complaint.giveVerdict(verdictType, verdictType == VerdictType.REFUND_POSTER ? refundAmount : null, reason,
                sanctionDays, verdictType == VerdictType.REQUIRE_REDO ? joinReworkItems(reworkItems) : null, now);
        complaintRepository.save(complaint);
        if (verdictType == VerdictType.REFUND_POSTER && refundAmount != null && refundAmount > 0) {
            createRefundObligation(complaint, refundAmount, now);
        }
        if (verdictType == VerdictType.REQUIRE_REDO) {
            bookingFacade.startRework(complaint.getBookingId(), reworkDeadlineDays);
        } else if (wasReopened) {
            bookingFacade.closeReworkAfterArbitration(complaint.getBookingId());
        }
        if (sanctionDays != null && sanctionDays > 0) {
            userFacade.sanctionUntil(complaint.getTaskerId(), now.plus(Duration.ofDays(sanctionDays)));
        }
        String verdictMessage = switch (verdictType) {
            case REFUND_POSTER -> "Admin ket luan: hoan tien cho Poster.";
            case REQUIRE_REDO -> "Admin ket luan: Tasker phai lam lai.";
            case REJECT_COMPLAINT -> "Admin ket luan: tu choi khieu nai.";
        };
        ComplaintMessage system = saveSystemMessage(complaintId, verdictMessage, now);
        publisher.publishMessage(complaintId, toMessageSummary(system));
        ComplaintSummary summary = toSummary(complaint);
        publisher.publishStatusChange(complaintId, summary);
        eventPublisher.publishEvent(new ComplaintVerdictGivenEvent(complaintId, complaint.getPosterId(),
                complaint.getTaskerId(), verdictType.name(),
                verdictType == VerdictType.REFUND_POSTER ? refundAmount : null));
        return summary;
    }

    @Override
    @Transactional
    public ComplaintMessageSummary recordReworkSubmission(UUID bookingId, UUID taskerId, List<String> checkedItems,
            String note, List<String> attachmentFileUrls) {
        Complaint complaint = complaintRepository.findByBookingId(bookingId)
                .orElseThrow(() -> new BusinessException(ErrorCode.CPL_NOT_FOUND));
        Instant now = clock.instant();
        String body = joinReworkItems(checkedItems) + (note == null || note.isBlank() ? "" : "\n" + note);
        ComplaintMessage message = ComplaintMessage.message(UUID.randomUUID(), complaint.getId(), taskerId, body,
                now);
        messageRepository.save(message);
        saveAttachments(message.getId(), attachmentFileUrls, now);
        ComplaintMessageSummary summary = toMessageSummary(message);
        publisher.publishMessage(complaint.getId(), summary);
        ComplaintMessage system = saveSystemMessage(complaint.getId(), "Tasker da nop ket qua lam lai.", now);
        publisher.publishMessage(complaint.getId(), toMessageSummary(system));
        return summary;
    }

    @Override
    @Transactional
    public ComplaintSummary reopenAfterRework(UUID bookingId, String reworkFailReason) {
        Complaint complaint = complaintRepository.findByBookingId(bookingId)
                .orElseThrow(() -> new BusinessException(ErrorCode.CPL_NOT_FOUND));
        Instant now = clock.instant();
        try {
            complaint.reopen(reworkFailReason, now);
        } catch (IllegalStateException e) {
            throw new BusinessException(ErrorCode.CPL_REWORK_NOT_ALLOWED);
        }
        complaintRepository.save(complaint);
        ComplaintMessage system = saveSystemMessage(complaint.getId(),
                "Poster chua dong y ket qua lam lai, khieu nai duoc mo lai de Admin phan xu.", now);
        publisher.publishMessage(complaint.getId(), toMessageSummary(system));
        ComplaintSummary summary = toSummary(complaint);
        publisher.publishStatusChange(complaint.getId(), summary);
        return summary;
    }

    @Override
    @Transactional
    public void autoRefundOnReworkMissed(UUID complaintId) {
        Complaint complaint = requireComplaint(complaintId);
        Instant now = clock.instant();
        createRefundObligation(complaint, complaint.getRequestedAmount(), now);
        ComplaintMessage system = saveSystemMessage(complaintId,
                "Tasker khong nop ket qua lam lai dung han, he thong tu dong tao nghia vu hoan tien.", now);
        publisher.publishMessage(complaintId, toMessageSummary(system));
    }

    @Override
    @Transactional
    public void escalateReworkMissedToArbitration(UUID complaintId) {
        Complaint complaint = requireComplaint(complaintId);
        Instant now = clock.instant();
        complaint.reopen("TASKER_MISSED_DEADLINE", now);
        complaintRepository.save(complaint);
        ComplaintMessage system = saveSystemMessage(complaintId,
                "Tasker khong nop ket qua lam lai dung han, khieu nai duoc chuyen cho Admin phan xu.", now);
        publisher.publishMessage(complaintId, toMessageSummary(system));
        ComplaintSummary summary = toSummary(complaint);
        publisher.publishStatusChange(complaintId, summary);
    }

    @Override
    public RefundObligationSummary requestRefundCheckoutLink(UUID complaintId, UUID taskerId) {
        RefundObligation obligation = refundObligationRepository.findByComplaintId(complaintId)
                .orElseThrow(() -> new BusinessException(ErrorCode.CPL_REFUND_OBLIGATION_NOT_FOUND));
        if (!obligation.getTaskerId().equals(taskerId)) {
            throw new BusinessException(ErrorCode.CPL_NOT_PARTICIPANT);
        }
        if (obligation.getCheckoutUrl() != null) {
            return toRefundSummary(obligation);
        }
        String cancelUrl = frontendProperties.frontendBaseUrl() + "/complaints/" + complaintId + "/refund-cancel";
        String returnUrl = frontendProperties.frontendBaseUrl() + "/complaints/" + complaintId + "/refund-return";
        PaymentCheckoutLinkResult link = paymentFacade.createGenericCheckoutLink(obligation.getTaskerPaymentAmount(),
                "TaskConnect hoan tien", cancelUrl, returnUrl);
        return attachRefundCheckoutUrl(obligation.getId(), link);
    }

    @Transactional
    RefundObligationSummary attachRefundCheckoutUrl(UUID refundObligationId, PaymentCheckoutLinkResult link) {
        RefundObligation reloaded = refundObligationRepository.findById(refundObligationId)
                .orElseThrow(() -> new BusinessException(ErrorCode.CPL_REFUND_OBLIGATION_NOT_FOUND));
        if (reloaded.getCheckoutUrl() == null) {
            reloaded.attachCheckoutUrl(link.payosOrderCode(), link.checkoutUrl());
            refundObligationRepository.save(reloaded);
        }
        return toRefundSummary(reloaded);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<RefundObligationSummary> findRefundObligation(UUID complaintId) {
        return refundObligationRepository.findByComplaintId(complaintId).map(this::toRefundSummary);
    }

    @Override
    @Transactional(readOnly = true)
    public boolean hasOverdueRefundObligation(UUID taskerId) {
        return refundObligationRepository.existsByTaskerIdAndStatus(taskerId, RefundObligationStatus.OVERDUE);
    }

    @Override
    @Transactional
    public long applyPayoutTowardRefundDebt(UUID taskerId, long payoutAmount) {
        List<RefundObligation> overdue = refundObligationRepository
                .findByTaskerIdAndStatus(taskerId, RefundObligationStatus.OVERDUE).stream()
                .sorted(Comparator.comparing(RefundObligation::getDueAt))
                .toList();
        Instant now = clock.instant();
        long remaining = payoutAmount;
        for (RefundObligation obligation : overdue) {
            if (remaining <= 0) {
                break;
            }
            long toApply = Math.min(remaining, obligation.getRemainingAmount());
            obligation.applyPartialPaymentFromPayout(toApply, now);
            refundObligationRepository.save(obligation);
            remaining -= toApply;
        }
        return remaining;
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<RefundObligationSummary> findRefundObligationByPayosOrderCode(String payosOrderCode) {
        return refundObligationRepository.findByPayosOrderCode(payosOrderCode).map(this::toRefundSummary);
    }

    @Override
    @Transactional
    public void markRefundObligationPaid(UUID refundObligationId, long webhookAmount) {
        RefundObligation obligation = refundObligationRepository.findById(refundObligationId)
                .orElseThrow(() -> new BusinessException(ErrorCode.CPL_REFUND_OBLIGATION_NOT_FOUND));
        obligation.markPaid(clock.instant());
        refundObligationRepository.save(obligation);
    }

    // ---- helpers ----

    private Complaint requireComplaint(UUID complaintId) {
        return complaintRepository.findById(complaintId)
                .orElseThrow(() -> new BusinessException(ErrorCode.CPL_NOT_FOUND));
    }

    private ComplaintMessage requireProposal(UUID complaintId, UUID messageId) {
        ComplaintMessage message = messageRepository.findById(messageId)
                .filter(m -> m.getComplaintId().equals(complaintId) && m.getMessageType() == ComplaintMessageType.PROPOSAL)
                .orElseThrow(() -> new BusinessException(ErrorCode.CPL_NO_PENDING_PROPOSAL));
        if (message.getProposalStatus() != ProposalStatus.PENDING) {
            throw new BusinessException(ErrorCode.CPL_PROPOSAL_NOT_PENDING);
        }
        return message;
    }

    private void requireParticipant(Complaint complaint, UUID userId) {
        if (!isParticipant(complaint, userId)) {
            throw new BusinessException(ErrorCode.CPL_NOT_PARTICIPANT);
        }
    }

    /**
     * sendMessage() dung CHUNG 1 endpoint/method cho ca Poster, Tasker VA Admin (xem Javadoc
     * ComplaintFacade.sendMessage()) - khac cac method khac (sendProposal/requestArbitration...)
     * chi can kiem isParticipant() vi controller cua chung da @PreAuthorize rieng cho dung 1 vai
     * tro. O day BAT BUOC tra cuu AuthFacade.findAccount() de xac nhan senderId that su mang vai
     * tro ADMIN - KHONG duoc "ngam dinh khong phai Poster/Tasker thi la Admin", vi lam vay se cho
     * phep 1 Poster/Tasker bat ky gui tin nhan vao khieu nai CUA NGUOI KHAC chi can biet complaintId.
     */
    private void requireParticipantOrAdmin(Complaint complaint, UUID senderId) {
        if (isParticipant(complaint, senderId)) {
            return;
        }
        if (isAdmin(senderId)) {
            return;
        }
        throw new BusinessException(ErrorCode.CPL_NOT_PARTICIPANT);
    }

    private boolean isParticipant(Complaint complaint, UUID userId) {
        return complaint.getPosterId().equals(userId) || complaint.getTaskerId().equals(userId);
    }

    private boolean isAdmin(UUID accountId) {
        return authFacade.findAccount(accountId)
                .map(AccountSummary::roles)
                .map(roles -> roles.contains(AccountRole.ADMIN))
                .orElse(false);
    }

    private void requireNegotiating(Complaint complaint) {
        if (complaint.getStatus() != ComplaintStatus.NEGOTIATING) {
            throw new BusinessException(ErrorCode.CPL_NOT_NEGOTIATING);
        }
    }

    private void requireArbitration(Complaint complaint) {
        if (complaint.getStatus() != ComplaintStatus.ARBITRATION) {
            throw new BusinessException(ErrorCode.CPL_NOT_IN_ARBITRATION);
        }
    }

    private void requireOwnedVerifiedBankAccount(UUID posterId, UUID bankAccountId) {
        List<BankAccountSummary> accounts = paymentFacade.listBankAccounts(posterId);
        BankAccountSummary account = accounts.stream().filter(a -> a.id().equals(bankAccountId)).findFirst()
                .orElseThrow(() -> new BusinessException(ErrorCode.CPL_BANK_ACCOUNT_NOT_OWNED));
        if (account.status() != vn.taskconnect.payment.api.BankAccountStatus.VERIFIED) {
            throw new BusinessException(ErrorCode.CPL_BANK_ACCOUNT_NOT_VERIFIED);
        }
    }

    private long verdictAmountCap(Complaint complaint) {
        if (complaint.getRequestedAmount() != null) {
            return complaint.getRequestedAmount();
        }
        return bookingFacade.findById(complaint.getBookingId()).map(BookingSummary::feeBaseAmount).orElse(0L);
    }

    private void createRefundObligation(Complaint complaint, long totalRefundAmount, Instant now) {
        if (refundObligationRepository.findByComplaintId(complaint.getId()).isPresent()) {
            return;
        }
        // FEE_ONLY_ESCROW (tien mat): he thong chua tung giu/thu gi tu khoan tien cong goc (Poster
        // da tra tay 100% cho Tasker), nen khong co phan 8% da thu de TaskConnect tu bu lai nhu
        // FULL_ESCROW - Tasker phai tra du 100% totalRefundAmount (quyet dinh nguoi dung 2026-11-07).
        // PlatformFeeObligation (phi nen tang cho booking do) la nghia vu rieng, khong bi anh huong.
        PaymentMethod paymentMethod = bookingFacade.findById(complaint.getBookingId())
                .map(BookingSummary::paymentMethod).orElse(PaymentMethod.FULL_ESCROW);
        long taskerPaymentAmount = paymentMethod == PaymentMethod.FEE_ONLY_ESCROW ? totalRefundAmount
                : totalRefundAmount * TASKER_REFUND_SHARE_PERCENT / 100;
        long platformContributionAmount = totalRefundAmount - taskerPaymentAmount;
        Instant dueAt = now.plus(Duration.ofDays(adminFacade.getRefundObligationPaymentDeadlineDays()));
        RefundObligation obligation = RefundObligation.pending(UUID.randomUUID(), complaint.getId(),
                complaint.getBookingId(), complaint.getTaskerId(), complaint.getPosterId(), totalRefundAmount,
                taskerPaymentAmount, platformContributionAmount, complaint.getRefundBankAccountId(), dueAt, now);
        refundObligationRepository.save(obligation);
    }

    private ComplaintMessage saveSystemMessage(UUID complaintId, String body, Instant now) {
        return messageRepository.save(ComplaintMessage.system(UUID.randomUUID(), complaintId, body, now));
    }

    private void requireAttachmentBudget(UUID complaintId, List<String> attachmentFileUrls) {
        if (attachmentFileUrls == null || attachmentFileUrls.isEmpty()) {
            return;
        }
        List<UUID> existingMessageIds = messageRepository.findByComplaintIdOrderByCreatedAtAsc(complaintId).stream()
                .map(ComplaintMessage::getId).toList();
        long existingCount = existingMessageIds.isEmpty() ? 0
                : attachmentRepository.countByComplaintMessageIdIn(existingMessageIds);
        if (existingCount + attachmentFileUrls.size() > MAX_ATTACHMENTS_PER_COMPLAINT) {
            throw new BusinessException(ErrorCode.CPL_MAX_ATTACHMENTS_EXCEEDED);
        }
    }

    private void saveAttachments(UUID messageId, List<String> attachmentFileUrls, Instant now) {
        if (attachmentFileUrls == null) {
            return;
        }
        for (String fileUrl : attachmentFileUrls) {
            attachmentRepository.save(ComplaintMessageAttachment.of(UUID.randomUUID(), messageId, fileUrl,
                    inferFileType(fileUrl), 0L, now));
        }
    }

    /** Suy loai tep tu duoi file trong URL - khong co thong tin content-type/kich thuoc o lop facade nay (chi nhan URL). */
    private AttachmentFileType inferFileType(String fileUrl) {
        String lower = fileUrl.toLowerCase(java.util.Locale.ROOT);
        if (lower.endsWith(".mp4") || lower.endsWith(".mov") || lower.endsWith(".avi") || lower.endsWith(".webm")) {
            return AttachmentFileType.VIDEO;
        }
        return AttachmentFileType.IMAGE;
    }

    private ComplaintSummary toSummary(Complaint complaint) {
        return new ComplaintSummary(complaint.getId(), complaint.getBookingId(), complaint.getPosterId(),
                complaint.getTaskerId(), complaint.getReason(), complaint.getDescription(),
                complaint.getRequestedOutcome(), complaint.getRequestedAmount(), verdictAmountCap(complaint),
                complaint.getRefundBankAccountId(),
                complaint.getStatus(), complaint.getVerdictType(), complaint.getVerdictRefundAmount(),
                complaint.getVerdictReason(), complaint.getVerdictSanctionDays(), complaint.getNegotiationExpiresAt(),
                complaint.getEscalatedAt(), complaint.getCreatedAt(), complaint.getUpdatedAt(),
                complaint.isReopened(), complaint.getReopenedAt(), complaint.getReworkFailReason(),
                splitReworkItems(complaint.getReworkItems()));
    }

    /** Noi danh sach hang muc lam lai bang "\n" de luu vao 1 cot TEXT - rong/null -> null. */
    private String joinReworkItems(List<String> reworkItems) {
        if (reworkItems == null || reworkItems.isEmpty()) {
            return null;
        }
        return String.join("\n", reworkItems);
    }

    /** Tach lai danh sach hang muc lam lai tu cot TEXT - null/rong -> list rong (khong null, de FE khong phai tu kiem tra). */
    private List<String> splitReworkItems(String reworkItems) {
        if (reworkItems == null || reworkItems.isBlank()) {
            return List.of();
        }
        return List.of(reworkItems.split("\n"));
    }

    /**
     * a.getFileUrl() thuc ra la objectKey rieng tu (prefix "complaint-attachments/...", khong
     * public-read - xem ComplaintAttachmentUploadService), khong phai URL doc duoc truc tiep.
     * Phai ky lai thanh presigned GET MOI lan goi (cung mau ChatService.toAttachmentResponse()),
     * neu khong FE nhan nguyen objectKey roi gan vao <img src>/<video src> se khong hien gi ca -
     * bug thuc te da gap (nguoi dung bao "Bang chung" van khong hien du dem file > 0).
     */
    private ComplaintMessageSummary toMessageSummary(ComplaintMessage message) {
        List<ComplaintMessageSummary.AttachmentSummary> attachments = attachmentRepository
                .findByComplaintMessageId(message.getId()).stream()
                .map(a -> new ComplaintMessageSummary.AttachmentSummary(a.getId(),
                        s3Service.createPresignedGetUrl(a.getFileUrl(), ATTACHMENT_GET_URL_TTL),
                        a.getFileType().name(), a.getFileSizeBytes()))
                .toList();
        return new ComplaintMessageSummary(message.getId(), message.getComplaintId(), message.getSenderAccountId(),
                message.getMessageType(), message.getBody(), message.getProposalAmount(),
                message.getProposalStatus(), message.getEvidenceRequestTargetUserId(),
                message.getEvidenceRequestDueAt(), message.isEvidenceRequestAnswered(),
                message.isEvidenceRequestPrivate(), attachments, message.getCreatedAt(), message.isRedoOffer(),
                splitReworkItems(message.getReworkItems()));
    }

    private RefundObligationSummary toRefundSummary(RefundObligation obligation) {
        return new RefundObligationSummary(obligation.getId(), obligation.getComplaintId(), obligation.getBookingId(),
                obligation.getTaskerId(), obligation.getPosterId(), obligation.getTotalRefundAmount(),
                obligation.getTaskerPaymentAmount(), obligation.getPlatformContributionAmount(),
                obligation.getPaidAmount(), obligation.getStatus(), obligation.getDueAt(), obligation.getCheckoutUrl(),
                obligation.getCreatedAt(), obligation.getPaidAt(), obligation.getRefundedAt());
    }
}
