package vn.taskconnect.admin.dto.request;

import java.math.BigDecimal;

/** Body cua PUT /api/v1/admin/system-parameters/{key} - validate chi tiet (range/step/reason/version) nam o AdminFacadeImpl. */
public record UpdateSystemParameterRequest(BigDecimal value, String reason, long version) {
}
