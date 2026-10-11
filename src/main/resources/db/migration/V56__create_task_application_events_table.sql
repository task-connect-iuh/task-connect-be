-- Lich su cac moc dang chu y trong vong doi 1 don ung tuyen (yeu cau nguoi dung 2026-10-06: banner
-- thong bao tren tung the ung vien o trang "Chi tiet cong viec" cua Poster) - CHI GHI THEM, khong
-- UPDATE/DELETE dong da co, cung quy uoc append-only voi task_edit_events (V47) va
-- task_price_history (V30). TaskApplication.status chi giu dung 1 trang thai HIEN TAI (vd
-- TIME_CHANGED_NEEDS_RECONFIRM -> PENDING sau khi Tasker xac nhan lai) nen khong the tu suy ra
-- "chuyen gi vua xay ra" tu rieng bang task_applications - bang nay la nguon su that cho cac
-- thong bao do.
CREATE TABLE `task_application_events` (
  `id` BINARY(16) NOT NULL,
  `application_id` BINARY(16) NOT NULL,
  `event_type` VARCHAR(30) NOT NULL
    COMMENT 'CREATED = ung vien moi tu ung tuyen; WITHDRAWN = tu rut; TIME_RECONFIRMED = dong y tiep tuc voi gio moi; PRICE_PROPOSAL_ACCEPTED = 1 de xuat gia vua duoc dong y',
  `actor` VARCHAR(10) NULL COMMENT 'TASKER/POSTER - ai thuc hien hanh dong sinh ra event nay',
  `amount` BIGINT NULL COMMENT 'Muc gia da chot, chi khac null voi PRICE_PROPOSAL_ACCEPTED',
  `ref_task_edit_event_id` BINARY(16) NULL
    COMMENT 'Lien ket toi lan Poster doi scheduledAt da gay ra event nay (WITHDRAWN/TIME_RECONFIRMED tu TIME_CHANGED_NEEDS_RECONFIRM) - cung y tuong voi chat_messages.ref_task_edit_id (V48)',
  `created_at` DATETIME(3) NOT NULL,
  PRIMARY KEY (`id`),
  CONSTRAINT `ck_task_application_events_type`
    CHECK (`event_type` IN ('CREATED', 'WITHDRAWN', 'TIME_RECONFIRMED', 'PRICE_PROPOSAL_ACCEPTED')),
  CONSTRAINT `ck_task_application_events_actor` CHECK (`actor` IN ('TASKER', 'POSTER')),
  CONSTRAINT `fk_task_application_events_application`
    FOREIGN KEY (`application_id`) REFERENCES `task_applications` (`id`),
  CONSTRAINT `fk_task_application_events_edit_event`
    FOREIGN KEY (`ref_task_edit_event_id`) REFERENCES `task_edit_events` (`id`),
  KEY `idx_task_application_events_application` (`application_id`),
  KEY `idx_task_application_events_application_created` (`application_id`, `created_at`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci
  COMMENT='1 moc dang chu y trong vong doi 1 don ung tuyen - nguon du lieu cho banner thong bao tren the ung vien';
