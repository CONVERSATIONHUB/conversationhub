-- Guarded rollback for V11. It refuses to remove service-offering bookings or NULL service links.
SET @v11_rollback_safe = NOT EXISTS (
  SELECT 1 FROM booking WHERE provider_service_id IS NOT NULL OR service_id IS NULL
);
SELECT IF(@v11_rollback_safe = 1,
          'V11 rollback preflight passed; applying rollback',
          'V11 rollback refused; booking offering data would be lost') AS rollback_status;

SET @v11_sql = IF(@v11_rollback_safe = 1
                  AND EXISTS (SELECT 1 FROM information_schema.KEY_COLUMN_USAGE
                              WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'booking'
                                AND CONSTRAINT_NAME = 'fk_booking_provider_service'),
  'ALTER TABLE booking DROP FOREIGN KEY fk_booking_provider_service', 'SELECT 1');
PREPARE v11_stmt FROM @v11_sql; EXECUTE v11_stmt; DEALLOCATE PREPARE v11_stmt;

SET @v11_sql = IF(@v11_rollback_safe = 1
                  AND EXISTS (SELECT 1 FROM information_schema.STATISTICS
                              WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'booking'
                                AND INDEX_NAME = 'idx_booking_provider_service'),
  'ALTER TABLE booking DROP INDEX idx_booking_provider_service', 'SELECT 1');
PREPARE v11_stmt FROM @v11_sql; EXECUTE v11_stmt; DEALLOCATE PREPARE v11_stmt;

SET @v11_sql = IF(@v11_rollback_safe = 1
                  AND EXISTS (SELECT 1 FROM information_schema.COLUMNS
                              WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'booking'
                                AND COLUMN_NAME = 'provider_service_id'),
  'ALTER TABLE booking DROP COLUMN provider_service_id', 'SELECT 1');
PREPARE v11_stmt FROM @v11_sql; EXECUTE v11_stmt; DEALLOCATE PREPARE v11_stmt;

SET @service_id_type = (
  SELECT COLUMN_TYPE FROM information_schema.COLUMNS
  WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'service' AND COLUMN_NAME = 'id'
);
SET @v11_sql = IF(@v11_rollback_safe = 1,
  CONCAT('ALTER TABLE booking MODIFY COLUMN service_id ', @service_id_type, ' NOT NULL'),
  'SELECT 1');
PREPARE v11_stmt FROM @v11_sql; EXECUTE v11_stmt; DEALLOCATE PREPARE v11_stmt;
