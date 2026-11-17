package vn.taskconnect.auth.api;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import vn.taskconnect.auth.api.dto.AccountSummary;

/**
 * Be mat cong khai duy nhat cua module Auth. Module khac chi duoc goi qua day,
 * cam import entity trong {@code auth.entity} hoac inject repository cua module Auth.
 */
public interface AuthFacade {

    /**
     * Doc thong tin toi thieu cua mot tai khoan theo id. Rong neu khong ton tai.
     */
    Optional<AccountSummary> findAccount(UUID accountId);

    /**
     * Thoi diem tao cua moi tai khoan trong khoang {@code [from, to)} - dung boi
     * AdminDashboardService de gom nhom "Nguoi dung moi" theo Ngay/Thang/Quy/Nam (admin tu bucket,
     * xem design_handoff_admin_dashboard/README.md muc 3). Khong tra ve ca AuthAccount - module
     * admin khong duoc biet gi khac ve entity cua Auth.
     */
    List<Instant> listAccountCreatedTimestamps(Instant from, Instant to);

    /**
     * Phien dang nhap (claim "sid" cua access token) con hieu luc khong - false khi da bi dang xuat (chu dong, tu xa,
     * doi mat khau) hoac het han. Dung de tu choi access token cua phien da thu hoi truoc khi no tu het han.
     */
    boolean isSessionActive(UUID accountId, UUID sessionId);
}
