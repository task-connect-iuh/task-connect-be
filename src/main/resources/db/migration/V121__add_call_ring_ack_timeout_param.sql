-- Thoi gian toi da (giay) cho may nguoi nhan xac nhan RINGING sau khi server gui loi moi goi (quyet dinh nguoi dung
-- 2026-11-16: chi do chuong khi nguoi nhan dang mo app, app o nen coi nhu khong lien lac duoc). May nguoi nhan chi xac nhan
-- khi app dang o tien canh va da hien man cuoc goi den; qua thoi gian nay ma chua xac nhan thi nguoi goi nhan
-- "chua lien lac duoc" ngay, khong phai doi het call_ring_timeout_seconds. Gia tri mac dinh 10 la SUY LUAN cua nguoi trien
-- khai. Doc tu tham so, khong hardcode trong Java (.claude/rules/02-source-of-truth.md) - xem
-- AdminFacade.getCallRingAckTimeoutSeconds().
INSERT INTO `admin_system_parameters`
  (`id`, `param_key`, `param_value`, `description`, `created_at`, `updated_at`)
VALUES
  (UNHEX(REPLACE('00000000-0000-4000-b000-000000000020', '-', '')), 'call_ring_ack_timeout_seconds', '10',
   'Thoi gian toi da (giay) cho may nguoi nhan xac nhan dang do chuong; qua han thi bao nguoi goi chua lien lac duoc', UTC_TIMESTAMP(3), UTC_TIMESTAMP(3));
