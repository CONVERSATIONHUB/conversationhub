-- Bookings can reference a provider-owned service offering when the provider has no active catalogue service.
-- Existing booking rows keep their service_id unchanged.

SET @sql = (SELECT IF(
  EXISTS(SELECT 1 FROM information_schema.COLUMNS
         WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'booking'
           AND COLUMN_NAME = 'provider_service_id'),
  'SELECT 1',
  'ALTER TABLE booking ADD COLUMN provider_service_id BIGINT UNSIGNED NULL'
));
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- Preserve the exact signedness/type of service.id so the existing FK remains valid.
SET @service_id_type = (
  SELECT COLUMN_TYPE FROM information_schema.COLUMNS
  WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'service' AND COLUMN_NAME = 'id'
);
SET @sql = CONCAT('ALTER TABLE booking MODIFY COLUMN service_id ', @service_id_type, ' NULL');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @sql = (SELECT IF(
  EXISTS(SELECT 1 FROM information_schema.STATISTICS
         WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'booking'
           AND INDEX_NAME = 'idx_booking_provider_service'),
  'SELECT 1',
  'ALTER TABLE booking ADD INDEX idx_booking_provider_service (provider_service_id)'
));
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @sql = (SELECT IF(
  EXISTS(SELECT 1 FROM information_schema.KEY_COLUMN_USAGE
         WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'booking'
           AND CONSTRAINT_NAME = 'fk_booking_provider_service'),
  'SELECT 1',
  'ALTER TABLE booking ADD CONSTRAINT fk_booking_provider_service FOREIGN KEY (provider_service_id) REFERENCES provider_service (id)'
));
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;
