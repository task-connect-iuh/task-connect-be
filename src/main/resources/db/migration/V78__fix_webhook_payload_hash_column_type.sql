-- Fix-forward: cung loi voi V77 (CHAR vs VARCHAR) - V69 khai bao payload_hash la CHAR(64), entity
-- PaymentWebhookEvent (truong String, length=64) khien Hibernate mong doi VARCHAR(64).
ALTER TABLE `payment_webhook_events`
  MODIFY COLUMN `payload_hash` VARCHAR(64) NOT NULL COMMENT 'SHA-256 cua payload tho, phat hien webhook gui lai cung noi dung';
