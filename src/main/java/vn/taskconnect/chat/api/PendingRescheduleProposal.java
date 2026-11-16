package vn.taskconnect.chat.api;

import java.time.Instant;
import java.util.UUID;

/**
 * Tom tat 1 de xuat doi lich (RESCHEDULE_PROPOSAL) dang PROPOSED - chua ben kia Dong y/Tu choi/
 * Thu hoi - tra ve cho module Task qua ChatFacade.findPendingRescheduleProposals(), de Task biet
 * ben nao dang cho phan hoi ma khong phai dung toi entity cua module Chat. proposerAccountId la
 * ben DA de xuat (ben CON LAI moi la ben can tra loi); proposedTime la gio lam viec moi duoc de xuat.
 */
public record PendingRescheduleProposal(UUID proposerAccountId, Instant proposedTime) {
}
