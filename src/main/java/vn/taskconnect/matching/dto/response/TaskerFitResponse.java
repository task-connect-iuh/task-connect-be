package vn.taskconnect.matching.dto.response;

import java.util.List;
import java.util.UUID;

/**
 * Do khop cua MOT Tasker cu the voi MOT cong viec, dung cho GET /api/v1/tasks/{taskId}/taskers/{taskerId}/fit (Poster bam
 * avatar Tasker o khung chat/danh sach ung vien, 2026-11-11). Tinh hoan toan theo luat tren du lieu co san (khoang cach,
 * kinh nghiem, lich ranh - cung cong thuc structuredScore cua goi y AI) nen KHONG goi AI va dung duoc tren ca mobile.
 *
 * @param fitPercent  do khop 0..100; null khi chua du du lieu de tinh (Tasker chua xac minh ky nang cho nhom dich vu cua viec,
 *                    hoac chua khai bao vi tri)
 * @param lowFit      true khi fitPercent thap hon nguong matching.low-confidence-threshold (chi de gan nhan, khong an)
 * @param reasons     ly do phu hop (tieng Viet, tu cac facts da tinh)
 * @param concerns    diem can luu y (tieng Viet, tu cac facts da tinh)
 * @param distanceKm  khoang cach tu Tasker toi dia diem cong viec; null khi khong tinh duoc
 */
public record TaskerFitResponse(
        UUID taskerId,
        Integer fitPercent,
        boolean lowFit,
        List<String> reasons,
        List<String> concerns,
        Double distanceKm
) {
}
