package vn.taskconnect.user.dto.request;

import jakarta.validation.constraints.NotNull;

/**
 * Doi trang thai nhan viec cua Tasker (PUT /users/me/work-status, 2026-11-15): acceptingNewJobs = "Dang nhan viec
 * moi" (tat thi khong xuat hien trong goi y Tasker cho Poster va khong nhan thong bao viec gap), acceptsUrgentJobs
 * = "Nhan viec gap" (nhan thong bao viec gap phu hop nang luc). Ca hai bat buoc co mat de FE luon gui du bo, va
 * acceptsUrgentJobs = true chi hop le khi acceptingNewJobs = true (kiem tra o UserProfileService).
 */
public record UpdateWorkStatusRequest(
        @NotNull Boolean acceptingNewJobs,
        @NotNull Boolean acceptsUrgentJobs
) {
}
