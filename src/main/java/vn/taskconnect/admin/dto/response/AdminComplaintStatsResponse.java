package vn.taskconnect.admin.dto.response;

/**
 * So lieu tong hop cho 4 the stat tren dau man hang doi khieu nai cua Admin - dung cho
 * GET /api/v1/admin/complaints/stats. concludedCount gop 4 trang thai AGREED/RESOLVED/REJECTED/
 * WITHDRAWN (tab "Ket luan" cua ComplaintQueuePage.tsx).
 */
public record AdminComplaintStatsResponse(
        long totalCount,
        long negotiatingCount,
        long arbitrationCount,
        long concludedCount,
        long pendingRefundObligationAmount
) {
}
