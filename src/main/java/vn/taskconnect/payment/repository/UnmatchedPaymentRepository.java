package vn.taskconnect.payment.repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.repository.JpaRepository;
import vn.taskconnect.payment.entity.UnmatchedPayment;
import vn.taskconnect.payment.entity.UnmatchedPaymentReason;
import vn.taskconnect.payment.entity.UnmatchedPaymentStatus;

/**
 * Truy xuat du lieu bang payment_unmatched_payments - hang doi doi soat cac khoan tien that chua
 * vao duoc so sach. Chi module Payment duoc inject truc tiep repository nay.
 */
public interface UnmatchedPaymentRepository extends JpaRepository<UnmatchedPayment, UUID> {

    /** Dong da ghi cho cap (ma don hang, ly do) - UNIQUE, dung de chong ghi lap khi PayOS gui lai. */
    Optional<UnmatchedPayment> findByPayosOrderCodeAndReason(String payosOrderCode,
            UnmatchedPaymentReason reason);

    /** Cac khoan con cho Admin doi soat, cu nhat truoc - dung cho hang doi doi soat. */
    List<UnmatchedPayment> findByStatus(UnmatchedPaymentStatus status, Sort sort);
}
