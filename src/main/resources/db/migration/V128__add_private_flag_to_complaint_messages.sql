ALTER TABLE `complaint_messages`
  ADD COLUMN `evidence_request_private` TINYINT(1) NOT NULL DEFAULT 0
  AFTER `evidence_request_answered`;
