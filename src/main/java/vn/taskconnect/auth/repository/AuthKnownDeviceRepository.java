package vn.taskconnect.auth.repository;

import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import vn.taskconnect.auth.entity.AuthKnownDevice;

/** Thiet bi da tung dang nhap thanh cong - xem AuthKnownDevice. */
public interface AuthKnownDeviceRepository extends JpaRepository<AuthKnownDevice, UUID> {

    boolean existsByAccountId(UUID accountId);

    boolean existsByAccountIdAndDeviceKey(UUID accountId, String deviceKey);
}
