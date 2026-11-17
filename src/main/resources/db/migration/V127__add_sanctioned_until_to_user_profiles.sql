-- Che tai "khoa nhan viec moi" sau ket luan khieu nai (ComplaintFacade.giveVerdict()) - chan
-- TaskApplicationService.apply()/TaskerInviteService.accept() cho den het thoi han nay.
ALTER TABLE `user_profiles`
  ADD COLUMN `sanctioned_until` DATETIME(3) NULL AFTER `kyc_status`;
