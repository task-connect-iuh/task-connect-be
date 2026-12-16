-- Man Tong quan Admin (AdminDashboardService) doc created_at cua auth_accounts/task_tasks va
-- created_at/completed_at cua booking_bookings de ve 4 bieu do theo thoi gian. Du lieu that hien
-- dang don gan het vao 1-2 ngay (chuan bi quay video demo) nen bieu do nhin "dung 1 cot". Khong
-- sua lai code/dashboard - chi dan deu LAI du lieu da co cho dep, va seed them booking COMPLETED
-- de co du lieu cho "Doanh thu phi nen tang" (hien chi co 1 booking that).
--
-- Chien luoc: DICH CHUYEN (shift) created_at cua tung tai khoan THAT (tru ADMIN) ra NGAU NHIEN
-- (theo hash cua id, KHONG theo rank) trong 365 ngay gan nhat - co ngay 0 tai khoan, co ngay don
-- vai tai khoan, giong tang truong that thay vi deu tap mot cach nhan tao. Moi task_tasks/
-- booking_bookings cua tai khoan do (theo poster_id) duoc dich chuyen CUNG MOT DELTA - giu nguyen
-- moi khoang cach thoi gian NOI BO (vd task tao sau tai khoan bao lau, booking hoan tat sau khi
-- tao bao lau) thay vi random doc lap tung cot, tranh sinh du lieu vo ly (task tao truoc ca tai
-- khoan). Cong thuc nay tinh new_created_at TUYET DOI tu hash(id) + thoi diem chay migration, nen
-- chay lai nhieu lan (vd sua cong thuc roi apply lai) van cho ket qua dung, khong bi cong don.
--
-- ============================================================
-- 1) Dich chuyen auth_accounts (tru ADMIN) + cascade sang task_tasks/booking_bookings cua tai
--    khoan do (theo poster_id), ngau nhien trong 365 ngay gan nhat.
-- ============================================================
CREATE TEMPORARY TABLE `_tmp_account_shift` AS
SELECT
  a.id AS account_id,
  TIMESTAMPDIFF(
    SECOND,
    a.created_at,
    TIMESTAMPADD(
      SECOND,
      -- Dung SHA2(id,256) thay vi doc truc tiep tung byte cua id: nhieu tai khoan demo dung UUID
      -- co tien to CO DINH (vd .....b001000000000001, 02, 03...) nen cac byte dau/giua giong
      -- het nhau ca loat - doc truc tiep se bi dong cung 1 ngay. SHA2 tron deu toan bo id nen
      -- luon ra gia tri phan tan du la id ngau nhien that hay id tuan tu cua demo. (Dung SHA2
      -- thay vi MD5 vi mot so server MySQL build FIPS-mode khong co MD5().)
      -- Lane 2 (hex 9-16 cua SHA2) = jitter gio +-12h.
      MOD(CONV(SUBSTRING(SHA2(a.id, 256), 9, 8), 16, 10), 86400) - 43200,
      DATE_SUB(
        UTC_TIMESTAMP(3),
        -- Lane 1 (hex 1-8 cua SHA2) = ngay (0-364), ngau nhien that nen co ngay nhieu/it/khong
        -- co tai khoan nao ca.
        INTERVAL MOD(CONV(SUBSTRING(SHA2(a.id, 256), 1, 8), 16, 10), 365) DAY
      )
    )
  ) AS delta_seconds
FROM `auth_accounts` a
WHERE NOT EXISTS (
  SELECT 1 FROM `auth_account_roles` r WHERE r.account_id = a.id AND r.role = 'ADMIN'
);

UPDATE `auth_accounts` a
JOIN `_tmp_account_shift` s ON s.account_id = a.id
SET a.created_at = TIMESTAMPADD(SECOND, s.delta_seconds, a.created_at);

UPDATE `task_tasks` t
JOIN `_tmp_account_shift` s ON s.account_id = t.poster_id
SET
  t.created_at   = TIMESTAMPADD(SECOND, s.delta_seconds, t.created_at),
  t.updated_at   = TIMESTAMPADD(SECOND, s.delta_seconds, t.updated_at),
  t.scheduled_at = TIMESTAMPADD(SECOND, s.delta_seconds, t.scheduled_at);

UPDATE `booking_bookings` b
JOIN `_tmp_account_shift` s ON s.account_id = b.poster_id
SET
  b.created_at               = TIMESTAMPADD(SECOND, s.delta_seconds, b.created_at),
  b.updated_at               = TIMESTAMPADD(SECOND, s.delta_seconds, b.updated_at),
  b.scheduled_at             = TIMESTAMPADD(SECOND, s.delta_seconds, b.scheduled_at),
  b.arrived_at               = TIMESTAMPADD(SECOND, s.delta_seconds, b.arrived_at),
  b.awaiting_confirmation_at = TIMESTAMPADD(SECOND, s.delta_seconds, b.awaiting_confirmation_at),
  b.completed_at             = TIMESTAMPADD(SECOND, s.delta_seconds, b.completed_at),
  b.complaint_deadline_at    = TIMESTAMPADD(SECOND, s.delta_seconds, b.complaint_deadline_at),
  b.rework_due_at            = TIMESTAMPADD(SECOND, s.delta_seconds, b.rework_due_at),
  b.rework_submitted_at      = TIMESTAMPADD(SECOND, s.delta_seconds, b.rework_submitted_at),
  b.rework_review_due_at     = TIMESTAMPADD(SECOND, s.delta_seconds, b.rework_review_due_at),
  b.reminder_sent_at         = TIMESTAMPADD(SECOND, s.delta_seconds, b.reminder_sent_at),
  b.review_window_closed_at  = TIMESTAMPADD(SECOND, s.delta_seconds, b.review_window_closed_at),
  b.location_updated_at      = TIMESTAMPADD(SECOND, s.delta_seconds, b.location_updated_at);

DROP TEMPORARY TABLE `_tmp_account_shift`;

-- ============================================================
-- 2) Seed them booking COMPLETED gia lap (keo theo 1 task_tasks COMPLETED + 1 task_applications
--    ACCEPTED moi/booking) de co du lieu cho "Booking moi theo thoi gian" va "Doanh thu phi nen
--    tang" - AdminDashboardService.getStats() tinh phi tu
--    BookingFacade.listCompletedBookingRevenuePoints() (status COMPLETED, completed_at,
--    fee_base_amount, platform_fee_rate cua CHINH booking - xem Javadoc). TAI SU DUNG tai khoan
--    THAT dang co lam Poster/Tasker (random ghep cap, loai cap trung poster=tasker) - KHONG tao
--    tai khoan moi nen khong lam sai lech bieu do "Nguoi dung moi". 5 cap tieu de/gia/toa do tai
--    su dung dung tu V36__seed_demo_matching_data.sql (va 5 category a000-...0001..0005 da seed
--    tu V4__seed_user_service_categories.sql) de nhat quan voi du lieu demo co san.
-- ============================================================
CREATE TEMPORARY TABLE `_tmp_posters` AS
SELECT a.id AS account_id, ROW_NUMBER() OVER (ORDER BY a.id) AS rn, COUNT(*) OVER () AS total
FROM `auth_accounts` a
JOIN `auth_account_roles` r ON r.account_id = a.id AND r.role = 'TASK_POSTER';

CREATE TEMPORARY TABLE `_tmp_taskers` AS
SELECT a.id AS account_id, ROW_NUMBER() OVER (ORDER BY a.id) AS rn, COUNT(*) OVER () AS total
FROM `auth_accounts` a
JOIN `auth_account_roles` r ON r.account_id = a.id AND r.role = 'TASKER';

CREATE TEMPORARY TABLE `_tmp_seed_numbers` AS
WITH RECURSIVE seq(n) AS (
  SELECT 1
  UNION ALL
  SELECT n + 1 FROM seq WHERE n < 150
)
SELECT n FROM seq;

CREATE TEMPORARY TABLE `_tmp_seed_bookings` AS
SELECT
  UNHEX(REPLACE(UUID(), '-', '')) AS task_id,
  UNHEX(REPLACE(UUID(), '-', '')) AS application_id,
  UNHEX(REPLACE(UUID(), '-', '')) AS booking_id,
  p.account_id AS poster_id,
  tk.account_id AS tasker_id,
  tpl.category_id,
  tpl.title,
  tpl.description,
  tpl.address_text,
  tpl.lat + (MOD(n.n, 7) - 3) * 0.001 AS lat,
  tpl.lng + (MOD(n.n, 5) - 2) * 0.001 AS lng,
  tpl.base_fee + 40000 * MOD(n.n, 6) AS fee_base_amount,
  (3 + MOD(n.n, 5)) AS lifecycle_days,
  TIMESTAMPADD(
    SECOND,
    -- 2 hash lane khac multiplier (gio vs ngay) de khong bi tuong quan - vd ngay co nhieu booking
    -- khong bi dong loat cung 1 gio.
    MOD(n.n * 2654435761, 86400) - 43200,
    DATE_SUB(UTC_TIMESTAMP(3), INTERVAL MOD(n.n * 40503, 365) DAY)
  ) AS completed_at
FROM `_tmp_seed_numbers` n
JOIN `_tmp_posters` p ON p.rn = 1 + MOD(n.n * 7, p.total)
JOIN `_tmp_taskers` tk ON tk.rn = 1 + MOD(n.n * 13 + 3, tk.total)
JOIN (
  SELECT 1 AS idx, UNHEX(REPLACE('00000000-0000-4000-a000-000000000001', '-', '')) AS category_id,
    'Sửa ổ cắm điện bị chập' AS title,
    'Ổ cắm điện phòng khách bị chập, cần thợ kiểm tra và thay mới trong tuần này.' AS description,
    'TP. Hồ Chí Minh' AS address_text, 10.7650000 AS lat, 106.6680000 AS lng, 190000 AS base_fee
  UNION ALL
  SELECT 2, UNHEX(REPLACE('00000000-0000-4000-a000-000000000002', '-', '')),
    'Vệ sinh và bơm gas máy lạnh',
    'Máy lạnh chạy yếu lâu ngày, cần vệ sinh dàn lạnh và kiểm tra gas.',
    'Hà Nội', 21.0100000, 105.8340000, 150000
  UNION ALL
  SELECT 3, UNHEX(REPLACE('00000000-0000-4000-a000-000000000003', '-', '')),
    'Sửa tủ điện cửa hàng',
    'Tủ điện cửa hàng bị nhảy aptomat liên tục, cần thợ có kinh nghiệm điện công nghiệp.',
    'Huế', 16.4150000, 107.6040000, 170000
  UNION ALL
  SELECT 4, UNHEX(REPLACE('00000000-0000-4000-a000-000000000004', '-', '')),
    'Thông tắc bồn cầu',
    'Bồn cầu bị tắc nghẽn nhiều ngày, cần thợ xử lý gấp trong hôm nay.',
    'TP. Hồ Chí Minh', 10.8100000, 106.6500000, 200000
  UNION ALL
  SELECT 5, UNHEX(REPLACE('00000000-0000-4000-a000-000000000005', '-', '')),
    'Lắp đặt máy nước nóng mới',
    'Cần lắp đặt máy nước nóng trực tiếp mới mua, nhà có sẵn đường ống chờ.',
    'Hà Nội', 21.0250000, 105.7800000, 220000
) tpl ON tpl.idx = 1 + MOD(n.n - 1, 5)
WHERE p.account_id <> tk.account_id;

INSERT INTO `task_tasks`
  (`id`, `poster_id`, `category_id`, `title`, `description`, `address_text`, `lat`, `lng`,
   `budget_amount`, `scheduled_at`, `estimated_workers_needed`, `status`, `supplies_status`,
   `created_at`, `updated_at`)
SELECT
  task_id, poster_id, category_id, title, description, address_text, lat, lng,
  fee_base_amount,
  TIMESTAMPADD(SECOND, -(lifecycle_days * 86400) + 3600, completed_at),
  1, 'COMPLETED', 'UNKNOWN',
  TIMESTAMPADD(SECOND, -(lifecycle_days * 86400), completed_at),
  completed_at
FROM `_tmp_seed_bookings`;

INSERT INTO `task_applications`
  (`id`, `task_id`, `tasker_id`, `message`, `status`, `proposed_price`, `initiated_by`,
   `created_at`, `responded_at`)
SELECT
  application_id, task_id, tasker_id, 'Em nhận việc này được ạ.', 'ACCEPTED', fee_base_amount,
  'TASKER',
  TIMESTAMPADD(SECOND, -(lifecycle_days * 86400) + 1800, completed_at),
  TIMESTAMPADD(SECOND, -(lifecycle_days * 86400) + 3600, completed_at)
FROM `_tmp_seed_bookings`;

INSERT INTO `booking_bookings`
  (`id`, `application_id`, `task_id`, `poster_id`, `tasker_id`, `fee_base_amount`, `payment_method`,
   `platform_fee_rate`, `booking_cancellation_window_hours`, `status`, `scheduled_at`, `arrived_at`,
   `awaiting_confirmation_at`, `completed_at`, `complaint_deadline_at`, `auto_confirmed`,
   `created_at`, `updated_at`)
SELECT
  booking_id, application_id, task_id, poster_id, tasker_id, fee_base_amount, 'FULL_ESCROW',
  (SELECT value_decimal FROM `system_parameters` WHERE param_key = 'platform_fee_rate'),
  CAST((SELECT value_decimal FROM `system_parameters` WHERE param_key = 'booking_cancellation_window_hours') AS UNSIGNED),
  'COMPLETED',
  TIMESTAMPADD(SECOND, -(lifecycle_days * 86400) + 3600, completed_at),
  TIMESTAMPADD(SECOND, -(lifecycle_days * 86400) + 7200, completed_at),
  TIMESTAMPADD(SECOND, -3600, completed_at),
  completed_at,
  TIMESTAMPADD(HOUR, 72, completed_at),
  0,
  TIMESTAMPADD(SECOND, -(lifecycle_days * 86400), completed_at),
  completed_at
FROM `_tmp_seed_bookings`;

DROP TEMPORARY TABLE `_tmp_seed_bookings`;
DROP TEMPORARY TABLE `_tmp_seed_numbers`;
DROP TEMPORARY TABLE `_tmp_taskers`;
DROP TEMPORARY TABLE `_tmp_posters`;
