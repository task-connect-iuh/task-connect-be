-- Thoi gian do chuong toi da cua 1 cuoc goi thoai trong app (giay) - quyet dinh nguoi dung 2026-11-16 (chi do chuong khi
-- nguoi nhan dang mo app): qua thoi gian nay ma nguoi nhan khong nghe may thi cuoc goi tu ket thuc thanh "cuoc goi nho".
-- Gia tri mac dinh 45 la SUY LUAN cua nguoi trien khai, chua co trong docs/. Doc tu tham so, khong hardcode trong Java
-- (.claude/rules/02-source-of-truth.md) - xem AdminFacade.getCallRingTimeoutSeconds().
INSERT INTO `admin_system_parameters`
  (`id`, `param_key`, `param_value`, `description`, `created_at`, `updated_at`)
VALUES
  (UNHEX(REPLACE('00000000-0000-4000-b000-000000000019', '-', '')), 'call_ring_timeout_seconds', '45',
   'Thoi gian do chuong toi da (giay) cua cuoc goi thoai trong app; qua han ma khong nghe may thi tinh la cuoc goi nho', UTC_TIMESTAMP(3), UTC_TIMESTAMP(3));
