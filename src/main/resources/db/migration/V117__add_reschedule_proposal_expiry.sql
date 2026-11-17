-- Het han cho de xuat doi gio (RESCHEDULE_PROPOSAL) chua ai duyet (quyet dinh nguoi dung 2026-11-16): de xuat
-- tu dong dong khi con toi da N phut nua toi gio hen hien tai, hoac khi gio duoc de xuat da qua, hoac khi booking
-- da qua CONFIRMED (Tasker da xuat phat). Them trang thai EXPIRED vao chat_messages.proposal_status (DROP roi ADD lai
-- CHECK constraint, cung cach V87) va tham so N doc tu admin_system_parameters, khong hardcode trong Java
-- (.claude/rules/02-source-of-truth.md) - xem AdminFacade.getRescheduleProposalExpiryLeadMinutes(). Gia tri mac dinh 60
-- la SUY LUAN, chua co trong docs/, Admin chinh duoc bang cach sua tham so.
ALTER TABLE `chat_messages`
  DROP CONSTRAINT `ck_chat_messages_proposal_status`;
ALTER TABLE `chat_messages`
  ADD CONSTRAINT `ck_chat_messages_proposal_status`
    CHECK (`proposal_status` IN ('PROPOSED', 'ACCEPTED', 'REJECTED', 'WITHDRAWN', 'EXPIRED'));

INSERT INTO `admin_system_parameters`
  (`id`, `param_key`, `param_value`, `description`, `created_at`, `updated_at`)
VALUES
  (UNHEX(REPLACE('00000000-0000-4000-b000-000000000017', '-', '')), 'reschedule_proposal_expiry_lead_minutes', '60',
   'De xuat doi gio chua duyet tu het han khi con toi da so phut nay toi gio hen hien tai (cung la han cuoi de tao de xuat moi)', UTC_TIMESTAMP(3), UTC_TIMESTAMP(3));
