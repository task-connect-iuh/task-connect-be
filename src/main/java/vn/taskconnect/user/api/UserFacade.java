package vn.taskconnect.user.api;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import vn.taskconnect.user.api.dto.ServiceCategorySummary;
import vn.taskconnect.user.api.dto.TaskerLocationSummary;
import vn.taskconnect.user.api.dto.TaskerMatchCandidateSummary;
import vn.taskconnect.user.api.dto.UrgentTaskerCandidate;
import vn.taskconnect.user.api.dto.UserProfileSummary;
import vn.taskconnect.user.api.dto.VerifiedIdentitySummary;
import vn.taskconnect.user.api.dto.ViolationOutcome;

/**
 * Be mat cong khai duy nhat cua module User. Module khac chi duoc goi qua day, cam import
 * entity trong {@code user.entity} hoac inject repository cua module User.
 */
public interface UserFacade {

    /**
     * Doc thong tin toi thieu ho so ca nhan theo accountId. Rong neu tai khoan chua tung
     * tao ho so (xem quyet dinh lazy-create trong docs/PROGRESS-USER-MODULE.md).
     */
    Optional<UserProfileSummary> findProfile(UUID accountId);

    /**
     * Danh sach danh muc nhom dich vu con hien hanh, sap theo ten. Dung khi Task can hien
     * danh sach chon luc dang cong viec, hoac Matching can loc theo nhom.
     */
    List<ServiceCategorySummary> listActiveServiceCategories();

    /**
     * Tao khung ho so ban dau ngay khi tai khoan duoc dang ky, voi ho ten nguoi dung da
     * nhap o form dang ky. operatingArea de rong - nguoi dung tu dien khi vao trang Ho so
     * (khong thu thap duoc o form dang ky). Idempotent: bo qua neu tai khoan da co ho so
     * (khong ghi de len du lieu da ton tai).
     */
    void createInitialProfile(UUID accountId, String fullName);

    /**
     * Tasker co dang cho phep nhan loi moi truc tiep (INVITED, UC09) cho category nay khong.
     * Tra ve false neu Tasker chua tung khai bao ho so ky nang cho category nay (khong co
     * profile de moi vao). Dung boi Task khi Poster moi truc tiep 1 Tasker.
     */
    boolean acceptsDirectInvites(UUID accountId, UUID categoryId);

    /**
     * Xoa hang loat ho so ca nhan theo danh sach accountId. Dung boi Auth
     * (AuthAccountCleanupService) de don du lieu phu thuoc truoc khi xoa chinh tai khoan
     * UNVERIFIED qua han - tranh loi FK RESTRICT tu fk_user_profiles_account (khong khai
     * bao ON DELETE CASCADE). Khong lam gi neu danh sach rong.
     *
     * @return so ho so da xoa, dung de ghi log
     */
    int deleteProfilesByAccountIds(Collection<UUID> accountIds);

    /**
     * Danh sach Tasker co ho so ky nang cho dung mot category, dung boi module Matching
     * (goi y Tasker) de loc/tinh diem cau truc - xem TaskerMatchCandidateSummary. Tra ve MOI
     * trang thai xac minh (khong tu loc VERIFIED o day) de Matching tu quyet dinh dieu kien
     * loc cua minh, dong nhat voi nguyen tac facade chi anh xa du lieu, khong ap logic
     * nghiep vu cua module goi.
     */
    List<TaskerMatchCandidateSummary> findMatchCandidates(UUID categoryId);

    /**
     * Cac Tasker du dieu kien "nang luc + cong tac" de nhan thong bao VIEC GAP cua 1 nhom dich vu (2026-11-15): ho so ky
     * nang VERIFIED cho dung category, KYC VERIFIED, dang bat "Dang nhan viec moi" va "Nhan viec gap". Kem vi tri, ban
     * kinh va lich ranh de module Matching loc tiep theo khoang cach/lich ranh va chon toi da N nguoi - module User chi
     * anh xa du lieu, khong loai Poster va khong ap logic chon nguoi cua module goi (xem UrgentTaskerCandidate).
     */
    List<UrgentTaskerCandidate> findUrgentTaskerCandidates(UUID categoryId);

    /**
     * Ten hop phap theo CCCD cua lan KYC VERIFIED gan nhat (them cho Payment - lien ket tai
     * khoan ngan hang rut tien cua Tasker, xem docs/PROGRESS-PAYMENT-MODULE.md Checkpoint 7).
     * Rong neu tai khoan nay chua tung co lan KYC nao VERIFIED (ke ca khi dang co lan nop khac
     * dang VERIFYING/da REJECTED - chi lan THANH CONG gan nhat moi duoc tra ve, khong tra ve ho
     * so chua/khong con hop le).
     */
    Optional<VerifiedIdentitySummary> findVerifiedIdentity(UUID accountId);

    /**
     * Toa do vi tri da khai bao cua chinh Tasker dang goi (user_profiles.location_lat/
     * location_lng), dung de module khac tu tinh khoang cach (vd Task hien khoang cach toi
     * dia diem cong viec o the "Viec cua toi"). Rong neu chua tung tao ho so, hoac da co ho
     * so nhung chua khai bao toa do (tai khoan cu truoc khi form Ho so bat buoc chon dia chi).
     */
    Optional<TaskerLocationSummary> findOwnLocation(UUID accountId);

    /**
     * Tasker nay dang bi che tai khoa nhan viec moi khong (sanctionedUntil con hieu luc) - dung
     * cho gate TaskApplicationService.apply()/acceptInvite() (truoc 2026-11-16 la
     * TaskerInviteService.accept() cua module Matching, da xoa). False neu chua tung
     * co ho so hoac khong dang bi che tai.
     */
    boolean isSanctioned(UUID accountId);

    /**
     * Admin dat/xoa han che tai nhan viec moi cho 1 Tasker - goi tu ComplaintFacadeImpl.giveVerdict()
     * khi sanctionDays > 0 (until = now + sanctionDays), until null de xoa che tai. Khong lam gi
     * neu accountId chua tung co ho so (bat bien he thong, khong nen xay ra - Tasker luon co ho so
     * tu luc dang ky).
     */
    void sanctionUntil(UUID accountId, Instant until);

    /**
     * Ghi nhan 1 vi pham cua Tasker (khong den gio hen hoac tu huy giua chung booking - cung tinh
     * 1 loai, quyet dinh nguoi dung) va tu dong khoa 3 ngay neu day la vi pham thu 2 tro di trong
     * vong 1 thang ke tu vi pham gan nhat (qua 1 thang khong vi pham moi thi bo dem ve nhu lan
     * dau, chi canh bao - khong escalation theo so lan, V152, 2026-12-17). Goi DONG BO tu
     * BookingFacadeImpl trong CUNG transaction huy booking (Booking -> User, dong bo - bo sung
     * 2026-12-17, xem 10-module-boundary.md). sanctionedUntil ap dung lay MOC XA HON so voi gia
     * tri hien co, KHONG BAO GIO rut ngan 1 che tai dang dai hon (vd tu Complaint arbitration qua
     * sanctionUntil()). Khong lam gi (tra ve sanctioned=false, sanctionedUntil=null) neu accountId
     * chua tung co ho so (bat bien he thong, khong nen xay ra).
     */
    ViolationOutcome recordViolation(UUID accountId, Instant now);
}
