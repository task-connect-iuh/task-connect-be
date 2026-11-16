package vn.taskconnect.task.api.event;

import java.util.UUID;

/**
 * Mot viec vua tro thanh VIEC GAP (2026-11-15): dang moi voi gio hen thuoc khoang gap, hoac Poster doi gio hen tu
 * khong-gap sang gap. Su kien Spring noi bo (xem ADR-005) - TaskService publish 1 lan cho moi lan viec "bat dau gap"
 * (doi gio ma van gap thi khong publish lai), module Notification lang nghe de bao cac Tasker bat "Nhan viec gap" co
 * nang luc phu hop (UserFacade.findUrgentEligibleTaskerIds), tru chinh Poster.
 */
public record UrgentTaskPostedEvent(UUID taskId, UUID posterId, UUID categoryId) {
}
