-- Gia tri status moi cho task_applications (2026-11-16, quyet dinh nguoi dung khi hop nhat hai
-- luong "Poster moi Tasker" ve mot ban duy nhat o module Task):
--   INVITE_REVOKED - Poster TU thu hoi loi moi khi Tasker chua phan hoi (chi tu INVITED).
--                    KHAC INVITE_EXPIRED (tien trinh nen tu het han sau invite_expiry_hours) va
--                    khac DECLINED (Tasker tu choi): INVITE_REVOKED KHONG nam trong
--                    BLOCKING_APPLICATION_STATUSES nen Poster van moi lai duoc Tasker do.
--
-- Cot status da la VARCHAR(30) tu V46, 'INVITE_REVOKED' dai 14 ky tu nen khong can noi rong.
-- Tach DROP va ADD CHECK thanh 2 cau ALTER TABLE rieng - xem V15/V27/V46: MariaDB am tham bo
-- qua phan ADD neu DROP/ADD cung ten constraint trong 1 cau lenh.

ALTER TABLE `task_applications`
  DROP CONSTRAINT `ck_task_applications_status`;

ALTER TABLE `task_applications`
  ADD CONSTRAINT `ck_task_applications_status`
    CHECK (`status` IN ('PENDING', 'ACCEPTED', 'REJECTED', 'NEEDS_RECONFIRM',
                        'INQUIRING', 'INVITED', 'WITHDRAWN', 'REJECTED_AUTO',
                        'DECLINED', 'INVITE_EXPIRED', 'INVITE_REVOKED',
                        'CANCELLED', 'TIME_CHANGED_NEEDS_RECONFIRM'));
