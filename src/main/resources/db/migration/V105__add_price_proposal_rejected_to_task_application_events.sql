-- Them loai moc PRICE_PROPOSAL_REJECTED vao task_application_events - yeu cau nguoi dung 2026-11-06:
-- Poster tu choi de xuat gia cua Tasker thi don (dang PENDING, chua co booking) chuyen sang
-- TIME_CHANGED_NEEDS_RECONFIRM, cho Tasker bam "Van nhan viec" (hoac hai ben dong y 1 de xuat gia moi).
-- Moc nay danh dau LY DO "gia" cua lan cho xac nhan (khac ly do "gio" suy ra tu task_edit_events), de
-- FE hien dung noi dung va de dong y gia moi biet co duoc tu dong ve PENDING hay con cho gio.
-- Chi doi gia tri cho phep cua CHECK, khong them bang/cot.
ALTER TABLE `task_application_events`
  DROP CONSTRAINT `ck_task_application_events_type`,
  ADD CONSTRAINT `ck_task_application_events_type`
    CHECK (`event_type` IN ('CREATED', 'WITHDRAWN', 'TIME_RECONFIRMED', 'PRICE_PROPOSAL_ACCEPTED', 'PRICE_PROPOSAL_REJECTED'));
