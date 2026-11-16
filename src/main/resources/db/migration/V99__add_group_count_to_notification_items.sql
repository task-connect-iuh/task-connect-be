-- Gop thong bao chua doc cung loai/cung viec (vd "A va 2 nguoi khac vua ung tuyen ..."): them cot dem
-- so su kien da gop vao 1 dong. Dong cu mac dinh 1 (chua tung gop). title/body van la chuoi dung san
-- luc ghi, NotificationFacadeImpl ghi de lai moi lan gop them 1 su kien.

ALTER TABLE `notification_items`
  ADD COLUMN `group_count` INT NOT NULL DEFAULT 1
    COMMENT 'so su kien da gop vao dong nay, 1 = chua gop' AFTER `is_money_related`;
