package vn.taskconnect.notification.api.dto;

import java.time.Instant;
import java.util.UUID;

/**
 * Du lieu de bao Tasker biet Poster vua xac nhan hoan tat cong viec. platformFeeAmount/platformFeeDueAt
 * CHI khac null voi don tra tien mat truc tiep (Tasker phai tu nop phi nen tang, 2026-11-08) - don giu
 * tien qua he thong de null ca hai.
 */
public record BookingCompletedNotice(UUID taskerId, UUID taskId, UUID applicationId, String taskTitle,
        Long platformFeeAmount, Instant platformFeeDueAt) {
}
