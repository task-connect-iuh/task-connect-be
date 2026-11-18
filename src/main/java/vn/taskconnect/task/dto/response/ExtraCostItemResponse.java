package vn.taskconnect.task.dto.response;

import java.util.UUID;

/** 1 khoan trong 1 batch chi phi phat sinh, dung hien thi trong ExtraCostBatchResponse. actualAmount/receiptPhotoUrl null neu chua Tasker confirmActualPrice(). */
public record ExtraCostItemResponse(UUID id, String name, long minAmount, long maxAmount, Long actualAmount,
        String photoUrl, String receiptPhotoUrl) {
}
