package vn.taskconnect.complaint.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import vn.taskconnect.complaint.api.ComplaintMessageType;
import vn.taskconnect.complaint.api.ProposalStatus;

/**
 * 1 dong trong luong thuong luong/phan xu cua 1 khieu nai - loai SYSTEM (senderAccountId null,
 * tu dong sinh vd "Da chuyen sang phan xu Admin"), MESSAGE (van ban tu do), PROPOSAL (de xuat so
 * tien, co proposalStatus rieng), EVIDENCE_REQUEST (Admin yeu cau 1 ben bo sung bang chung).
 */
@Entity
@Table(name = "complaint_messages")
public class ComplaintMessage {

    @Id
    @JdbcTypeCode(SqlTypes.BINARY)
    @Column(name = "id", columnDefinition = "BINARY(16)", nullable = false, updatable = false)
    private UUID id;

    @JdbcTypeCode(SqlTypes.BINARY)
    @Column(name = "complaint_id", columnDefinition = "BINARY(16)", nullable = false, updatable = false)
    private UUID complaintId;

    @JdbcTypeCode(SqlTypes.BINARY)
    @Column(name = "sender_account_id", columnDefinition = "BINARY(16)", updatable = false)
    private UUID senderAccountId;

    @Enumerated(EnumType.STRING)
    @Column(name = "message_type", nullable = false, length = 20, updatable = false)
    private ComplaintMessageType messageType;

    @Column(name = "body", length = 4000, updatable = false)
    private String body;

    @Column(name = "proposal_amount")
    private Long proposalAmount;

    @Enumerated(EnumType.STRING)
    @Column(name = "proposal_status", length = 20)
    private ProposalStatus proposalStatus;

    @JdbcTypeCode(SqlTypes.BINARY)
    @Column(name = "evidence_request_target_user_id", columnDefinition = "BINARY(16)", updatable = false)
    private UUID evidenceRequestTargetUserId;

    @Column(name = "evidence_request_due_at")
    private Instant evidenceRequestDueAt;

    @Column(name = "evidence_request_answered", nullable = false)
    private boolean evidenceRequestAnswered;

    // Chi co y nghia khi messageType = EVIDENCE_REQUEST: true neu Admin chon "rieng tu" - chi
    // nguoi bi evidenceRequestTargetUserId nhac den va Admin duoc thay tin nhan nay, loc o
    // ComplaintFacadeImpl.listMessages() truoc khi tra ve cho Poster/Tasker con lai.
    @Column(name = "evidence_request_private", nullable = false)
    private boolean evidenceRequestPrivate;

    // Chi co y nghia khi messageType = PROPOSAL: true neu day la de xuat "lam lai, khong hoan
    // tien" (them 2026-11-09) thay vi de xuat so tien hoan thong thuong.
    @Column(name = "is_redo_offer", nullable = false)
    private boolean isRedoOffer;

    @Column(name = "rework_items", length = 4000)
    private String reworkItems;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected ComplaintMessage() {
        // JPA
    }

    /** Tin nhan he thong tu dong sinh - senderAccountId null. */
    public static ComplaintMessage system(UUID id, UUID complaintId, String body, Instant now) {
        ComplaintMessage message = new ComplaintMessage();
        message.id = id;
        message.complaintId = complaintId;
        message.messageType = ComplaintMessageType.SYSTEM;
        message.body = body;
        message.createdAt = now;
        return message;
    }

    /** Tin nhan van ban tu do tu Poster/Tasker/Admin. */
    public static ComplaintMessage message(UUID id, UUID complaintId, UUID senderAccountId, String body,
            Instant now) {
        ComplaintMessage message = new ComplaintMessage();
        message.id = id;
        message.complaintId = complaintId;
        message.senderAccountId = senderAccountId;
        message.messageType = ComplaintMessageType.MESSAGE;
        message.body = body;
        message.createdAt = now;
        return message;
    }

    /**
     * De xuat so tien hoan - luon bat dau PENDING, chi Poster/Tasker duoc gui (kiem o service).
     * isRedoOffer/reworkItems them 2026-11-09 - khi isRedoOffer=true day la de xuat "lam lai,
     * khong hoan tien", proposalAmount luon 0 (bi ignore o ComplaintFacadeImpl.sendProposal()).
     */
    public static ComplaintMessage proposal(UUID id, UUID complaintId, UUID senderAccountId, long proposalAmount,
            String note, boolean isRedoOffer, String reworkItems, Instant now) {
        ComplaintMessage message = new ComplaintMessage();
        message.id = id;
        message.complaintId = complaintId;
        message.senderAccountId = senderAccountId;
        message.messageType = ComplaintMessageType.PROPOSAL;
        message.body = note;
        message.proposalAmount = proposalAmount;
        message.proposalStatus = ProposalStatus.PENDING;
        message.isRedoOffer = isRedoOffer;
        message.reworkItems = reworkItems;
        message.createdAt = now;
        return message;
    }

    /** Admin yeu cau 1 ben bo sung bang chung - isPrivate=true thi chi targetUserId va Admin thay. */
    public static ComplaintMessage evidenceRequest(UUID id, UUID complaintId, UUID adminAccountId,
            UUID targetUserId, String body, Instant dueAt, boolean isPrivate, Instant now) {
        ComplaintMessage message = new ComplaintMessage();
        message.id = id;
        message.complaintId = complaintId;
        message.senderAccountId = adminAccountId;
        message.messageType = ComplaintMessageType.EVIDENCE_REQUEST;
        message.body = body;
        message.evidenceRequestTargetUserId = targetUserId;
        message.evidenceRequestDueAt = dueAt;
        message.evidenceRequestAnswered = false;
        message.evidenceRequestPrivate = isPrivate;
        message.createdAt = now;
        return message;
    }

    /** Ben kia (nguoi gui de xuat nay) chap nhan - PENDING -> ACCEPTED. */
    public void markProposalAccepted(Instant now) {
        requireProposalStatus(ProposalStatus.PENDING);
        this.proposalStatus = ProposalStatus.ACCEPTED;
    }

    /** Ben kia tu choi - PENDING -> REJECTED. */
    public void markProposalRejected(Instant now) {
        requireProposalStatus(ProposalStatus.PENDING);
        this.proposalStatus = ProposalStatus.REJECTED;
    }

    /** Chinh nguoi gui gui 1 de xuat moi hon trong luc de xuat nay van PENDING - sieu thanh SUPERSEDED. */
    public void markProposalSuperseded(Instant now) {
        requireProposalStatus(ProposalStatus.PENDING);
        this.proposalStatus = ProposalStatus.SUPERSEDED;
    }

    /** Nguoi duoc Admin yeu cau bo sung bang chung da phan hoi (gui them MESSAGE/attachment). */
    public void markEvidenceAnswered(Instant now) {
        this.evidenceRequestAnswered = true;
    }

    private void requireProposalStatus(ProposalStatus expected) {
        if (messageType != ComplaintMessageType.PROPOSAL) {
            throw new IllegalStateException("Tin nhan " + id + " khong phai PROPOSAL.");
        }
        if (proposalStatus != expected) {
            throw new IllegalStateException("De xuat " + id + " khong o trang thai " + expected + ".");
        }
    }

    public UUID getId() {
        return id;
    }

    public UUID getComplaintId() {
        return complaintId;
    }

    public UUID getSenderAccountId() {
        return senderAccountId;
    }

    public ComplaintMessageType getMessageType() {
        return messageType;
    }

    public String getBody() {
        return body;
    }

    public Long getProposalAmount() {
        return proposalAmount;
    }

    public ProposalStatus getProposalStatus() {
        return proposalStatus;
    }

    public UUID getEvidenceRequestTargetUserId() {
        return evidenceRequestTargetUserId;
    }

    public Instant getEvidenceRequestDueAt() {
        return evidenceRequestDueAt;
    }

    public boolean isEvidenceRequestAnswered() {
        return evidenceRequestAnswered;
    }

    public boolean isEvidenceRequestPrivate() {
        return evidenceRequestPrivate;
    }

    public boolean isRedoOffer() {
        return isRedoOffer;
    }

    public String getReworkItems() {
        return reworkItems;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
