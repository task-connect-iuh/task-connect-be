-- Dong so luong moi trung lap cua module Matching (2026-11-16, quyet dinh nguoi dung).
--
-- Tu nay "Poster moi Tasker" chi con MOT ban: task_applications status INVITED qua
-- POST /api/v1/tasks/{taskId}/invitations (module Task). Ban cu bang matching_tasker_invites da
-- bi xoa toan bo code (TaskerInviteService/TaskerInviteRepository/TaskerInvite + 4 endpoint cua
-- MatchingController) vi thieu gate "task con OPEN" luc Tasker chap nhan (hai Tasker cung chap
-- nhan -> hai booking cho cung 1 task), thieu cascade khi viec duoc giao/huy, khong co han phan
-- hoi, khong co kenh chat, va dong task_applications no sinh ra co external_invite_ref != null
-- nen bi loc khoi moi danh sach huong toi nguoi dung - Poster khong thay gi sau khi moi.
--
-- Bang nay GIU LAI read-only lam lich su: khong con code nao INSERT/UPDATE vao day nua. Chi dua
-- cac dong con treo ve trang thai cuoi de khong ai doc nham chung nhu loi moi "dang cho":
-- PENDING -> EXPIRED (dung gia tri da co trong ck_matching_tasker_invites_status, khong them
-- gia tri moi cho mot bang da ngung dung).
--
-- KHONG dung den cac dong task_applications co external_invite_ref != null: nhung dong ACCEPTED
-- do da gan booking/thanh toan that, phai giu nguyen.
UPDATE `matching_tasker_invites`
   SET `status` = 'EXPIRED',
       `responded_at` = COALESCE(`responded_at`, UTC_TIMESTAMP(3))
 WHERE `status` = 'PENDING';

ALTER TABLE `matching_tasker_invites`
  COMMENT='[NGUNG DUNG 2026-11-16] Lich su loi moi cua luong Matching cu, read-only - loi moi hien tai nam o task_applications status INVITED';
