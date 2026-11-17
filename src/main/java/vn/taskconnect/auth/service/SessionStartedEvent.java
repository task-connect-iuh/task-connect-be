package vn.taskconnect.auth.service;

import java.time.Instant;
import java.util.UUID;
import vn.taskconnect.auth.dto.ClientInfo;

/**
 * Noi bo module Auth: mot phien dang nhap MOI vua duoc cap token (AuthService.issueTokens voi previous == null, khong
 * phai refresh). AuthNewDeviceDetector lang nghe dong bo trong cung transaction dang nhap.
 */
record SessionStartedEvent(UUID accountId, ClientInfo client, Instant at) {
}
