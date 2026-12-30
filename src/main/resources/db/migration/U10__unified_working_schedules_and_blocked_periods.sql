-- Guarded rollback for V10. This script uses ordinary semicolon-delimited statements
-- and does not require the MySQL client-only DELIMITER command.
-- If any V10-only data exists, every DDL statement below is replaced with SELECT 1.

DROP PROCEDURE IF EXISTS rollback_unified_working_schedules_v10;

SET @v10_rollback_safe = (
  NOT EXISTS (
    SELECT 1 FROM provider_blocked_date
    WHERE start_time <> '00:00:00' OR end_time <> '23:59:59'
  )
  AND NOT EXISTS (
    SELECT 1 FROM availability_slot WHERE recurrence_id IS NOT NULL
  )
  AND NOT EXISTS (
    SELECT 1 FROM slot_recurrence WHERE active = b'0'
  )
);

SELECT IF(@v10_rollback_safe = 1,
          'V10 rollback preflight passed; applying rollback',
          'V10 rollback refused; no schema changes were applied') AS rollback_status;

SET @v10_sql = IF(@v10_rollback_safe = 1
                  AND EXISTS (SELECT 1 FROM information_schema.KEY_COLUMN_USAGE
                              WHERE TABLE_SCHEMA = DATABASE()
                                AND TABLE_NAME = 'availability_slot'
                                AND CONSTRAINT_NAME = 'fk_availability_slot_recurrence'),
  'ALTER TABLE availability_slot DROP FOREIGN KEY fk_availability_slot_recurrence',
  'SELECT 1');
PREPARE v10_stmt FROM @v10_sql; EXECUTE v10_stmt; DEALLOCATE PREPARE v10_stmt;

SET @v10_sql = IF(@v10_rollback_safe = 1
                  AND EXISTS (SELECT 1 FROM information_schema.STATISTICS
                              WHERE TABLE_SCHEMA = DATABASE()
                                AND TABLE_NAME = 'availability_slot'
                                AND INDEX_NAME = 'idx_availability_slot_recurrence'),
  'ALTER TABLE availability_slot DROP INDEX idx_availability_slot_recurrence',
  'SELECT 1');
PREPARE v10_stmt FROM @v10_sql; EXECUTE v10_stmt; DEALLOCATE PREPARE v10_stmt;

SET @v10_sql = IF(@v10_rollback_safe = 1
                  AND EXISTS (SELECT 1 FROM information_schema.COLUMNS
                              WHERE TABLE_SCHEMA = DATABASE()
                                AND TABLE_NAME = 'availability_slot'
                                AND COLUMN_NAME = 'recurrence_id'),
  'ALTER TABLE availability_slot DROP COLUMN recurrence_id',
  'SELECT 1');
PREPARE v10_stmt FROM @v10_sql; EXECUTE v10_stmt; DEALLOCATE PREPARE v10_stmt;

SET @v10_sql = IF(@v10_rollback_safe = 1
                  AND EXISTS (SELECT 1 FROM information_schema.STATISTICS
                              WHERE TABLE_SCHEMA = DATABASE()
                                AND TABLE_NAME = 'slot_recurrence'
                                AND INDEX_NAME = 'idx_slot_recurrence_provider_active'),
  'ALTER TABLE slot_recurrence DROP INDEX idx_slot_recurrence_provider_active',
  'SELECT 1');
PREPARE v10_stmt FROM @v10_sql; EXECUTE v10_stmt; DEALLOCATE PREPARE v10_stmt;

SET @v10_sql = IF(@v10_rollback_safe = 1
                  AND EXISTS (SELECT 1 FROM information_schema.COLUMNS
                              WHERE TABLE_SCHEMA = DATABASE()
                                AND TABLE_NAME = 'slot_recurrence'
                                AND COLUMN_NAME = 'active'),
  'ALTER TABLE slot_recurrence DROP COLUMN active',
  'SELECT 1');
PREPARE v10_stmt FROM @v10_sql; EXECUTE v10_stmt; DEALLOCATE PREPARE v10_stmt;

SET @v10_sql = IF(@v10_rollback_safe = 1
                  AND NOT EXISTS (SELECT 1 FROM information_schema.STATISTICS
                                  WHERE TABLE_SCHEMA = DATABASE()
                                    AND TABLE_NAME = 'provider_blocked_date'
                                    AND INDEX_NAME = 'uk_provider_blocked_date'),
  'ALTER TABLE provider_blocked_date ADD UNIQUE INDEX uk_provider_blocked_date (provider_id, blocked_date)',
  'SELECT 1');
PREPARE v10_stmt FROM @v10_sql; EXECUTE v10_stmt; DEALLOCATE PREPARE v10_stmt;

-- Keep a provider_id-leading key present until the provider foreign key no
-- longer relies on the V10 unique key.
SET @v10_sql = IF(@v10_rollback_safe = 1
                  AND EXISTS (SELECT 1 FROM information_schema.STATISTICS
                              WHERE TABLE_SCHEMA = DATABASE()
                                AND TABLE_NAME = 'provider_blocked_date'
                                AND INDEX_NAME = 'uk_provider_blocked_period'),
  'ALTER TABLE provider_blocked_date DROP INDEX uk_provider_blocked_period',
  'SELECT 1');
PREPARE v10_stmt FROM @v10_sql; EXECUTE v10_stmt; DEALLOCATE PREPARE v10_stmt;

SET @v10_sql = IF(@v10_rollback_safe = 1
                  AND EXISTS (SELECT 1 FROM information_schema.COLUMNS
                              WHERE TABLE_SCHEMA = DATABASE()
                                AND TABLE_NAME = 'provider_blocked_date'
                                AND COLUMN_NAME = 'start_time'),
  'ALTER TABLE provider_blocked_date DROP COLUMN start_time',
  'SELECT 1');
PREPARE v10_stmt FROM @v10_sql; EXECUTE v10_stmt; DEALLOCATE PREPARE v10_stmt;

SET @v10_sql = IF(@v10_rollback_safe = 1
                  AND EXISTS (SELECT 1 FROM information_schema.COLUMNS
                              WHERE TABLE_SCHEMA = DATABASE()
                                AND TABLE_NAME = 'provider_blocked_date'
                                AND COLUMN_NAME = 'end_time'),
  'ALTER TABLE provider_blocked_date DROP COLUMN end_time',
  'SELECT 1');
PREPARE v10_stmt FROM @v10_sql; EXECUTE v10_stmt; DEALLOCATE PREPARE v10_stmt;
