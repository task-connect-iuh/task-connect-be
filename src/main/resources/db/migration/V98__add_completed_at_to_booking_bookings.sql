-- Can moc thoi gian Poster "Xac nhan hoan tat" CHINH XAC (updatedAt bi doi lai boi nhieu
-- transition khac nen khong dung lam moc duoc) - dung tinh cua so 72h mo khieu nai
-- (ComplaintFacade.fileComplaint()).
ALTER TABLE `booking_bookings`
  ADD COLUMN `completed_at` DATETIME(3) NULL AFTER `updated_at`;
