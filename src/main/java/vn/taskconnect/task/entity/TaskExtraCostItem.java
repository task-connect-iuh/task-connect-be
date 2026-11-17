package vn.taskconnect.task.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/**
 * Mot khoan trong 1 batch chi phi phat sinh (task_extra_cost_items), vd "Cum voi rua gan tuong
 * moi" - xem V50. Bat buoc co name/minAmount/maxAmount, photoUrl tuy chon. Khong co method
 * sua/xoa cho cac field luc dang - batch cha con PENDING thi Tasker chi co the Thu hoi toan bo
 * batch roi dang lai batch moi, khong sua tung khoan rieng le (don gian hoa UX, quyet dinh nguoi
 * dung 2026-10-02).
 *
 * <p>minAmount/maxAmount them 2026-10-29 (yeu cau nguoi dung, thay the amount "gia chinh xac" cu) -
 * Tasker de xuat KHOANG GIA du kien, Poster duyet khoang gia nay (xem TaskExtraCostBatch.approve()).
 * actualAmount/receiptPhotoUrl KHAC cac field tren: duoc set SAU, luc Tasker di mua that va goi
 * confirmActualPrice() - validate actualAmount phai nam trong [minAmount, maxAmount] thuc hien o
 * TaskExtraCostService.confirmPrice(), KHONG validate lai trong entity (cung convention voi
 * TaskExtraCostBatch.java).
 */
@Entity
@Table(name = "task_extra_cost_items")
public class TaskExtraCostItem {

    @Id
    @JdbcTypeCode(SqlTypes.BINARY)
    @Column(name = "id", columnDefinition = "BINARY(16)", nullable = false, updatable = false)
    private UUID id;

    @JdbcTypeCode(SqlTypes.BINARY)
    @Column(name = "batch_id", columnDefinition = "BINARY(16)", nullable = false, updatable = false)
    private UUID batchId;

    @Column(name = "name", nullable = false, length = 255, updatable = false)
    private String name;

    @JdbcTypeCode(SqlTypes.BIGINT)
    @Column(name = "min_amount", nullable = false, updatable = false)
    private long minAmount;

    @JdbcTypeCode(SqlTypes.BIGINT)
    @Column(name = "max_amount", nullable = false, updatable = false)
    private long maxAmount;

    @JdbcTypeCode(SqlTypes.BIGINT)
    @Column(name = "actual_amount")
    private Long actualAmount;

    @Column(name = "photo_url", length = 500, updatable = false)
    private String photoUrl;

    @Column(name = "receipt_photo_url", length = 500)
    private String receiptPhotoUrl;

    @Column(name = "sort_order", nullable = false, updatable = false)
    private int sortOrder;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected TaskExtraCostItem() {
        // JPA
    }

    /** Tao 1 khoan moi trong batch - sortOrder giu dung thu tu Tasker da nhap trong form. */
    public static TaskExtraCostItem of(UUID id, UUID batchId, String name, long minAmount, long maxAmount,
            String photoUrl, int sortOrder, Instant now) {
        TaskExtraCostItem item = new TaskExtraCostItem();
        item.id = id;
        item.batchId = batchId;
        item.name = name;
        item.minAmount = minAmount;
        item.maxAmount = maxAmount;
        item.photoUrl = photoUrl;
        item.sortOrder = sortOrder;
        item.createdAt = now;
        return item;
    }

    /** Tasker xac nhan gia THUC TE sau khi mua (trong khoang [minAmount, maxAmount] da duyet) kem anh hoa don - xem TaskExtraCostService.confirmPrice(). */
    public void confirmActualPrice(long actualAmount, String receiptPhotoUrl) {
        this.actualAmount = actualAmount;
        this.receiptPhotoUrl = receiptPhotoUrl;
    }

    /** Id noi bo cua khoan nay. */
    public UUID getId() {
        return id;
    }

    /** Id batch cha. */
    public UUID getBatchId() {
        return batchId;
    }

    /** Ten khoan, bat buoc phai co gia tri. */
    public String getName() {
        return name;
    }

    /** Gia thap nhat Tasker du kien, don vi dong. */
    public long getMinAmount() {
        return minAmount;
    }

    /** Gia cao nhat Tasker du kien, don vi dong. */
    public long getMaxAmount() {
        return maxAmount;
    }

    /** Gia thuc te sau khi mua, null neu chua confirmActualPrice(). */
    public Long getActualAmount() {
        return actualAmount;
    }

    /** Anh minh chung luc dang, null neu khong dinh kem. */
    public String getPhotoUrl() {
        return photoUrl;
    }

    /** Anh hoa don/vat pham thuc te luc confirm, null neu chua confirmActualPrice(). */
    public String getReceiptPhotoUrl() {
        return receiptPhotoUrl;
    }

    /** Vi tri hien thi trong batch, theo dung thu tu Tasker da nhap. */
    public int getSortOrder() {
        return sortOrder;
    }

    /** Thoi diem tao, khong doi sau do. */
    public Instant getCreatedAt() {
        return createdAt;
    }
}
