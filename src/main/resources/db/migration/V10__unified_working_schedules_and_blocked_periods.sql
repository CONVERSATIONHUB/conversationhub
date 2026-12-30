-- Unified provider working schedules and unavailable periods.
-- Apply after V9. Existing rows are retained: existing recurrence rules stay active,
-- and existing blocked-date rows become full-day blocks.

SET @sql = (SELECT IF(
  EXISTS(SELECT 1 FROM information_schema.COLUMNS
         WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'slot_recurrence'
           AND COLUMN_NAME = 'active'),
  'SELECT 1',
  'ALTER TABLE slot_recurrence ADD COLUMN active BIT(1) NOT NULL DEFAULT b''1'''
));
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @sql = (SELECT IF(
  EXISTS(SELECT 1 FROM information_schema.COLUMNS
         WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'availability_slot'
           AND COLUMN_NAME = 'recurrence_id'),
  'SELECT 1',
  'ALTER TABLE availability_slot ADD COLUMN recurrence_id BIGINT NULL'
));
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @sql = (SELECT IF(
  EXISTS(SELECT 1 FROM information_schema.COLUMNS
         WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'provider_blocked_date'
           AND COLUMN_NAME = 'start_time'),
  'SELECT 1',
  'ALTER TABLE provider_blocked_date ADD COLUMN start_time TIME(0) NOT NULL DEFAULT ''00:00:00'''
));
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @sql = (SELECT IF(
  EXISTS(SELECT 1 FROM information_schema.COLUMNS
         WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'provider_blocked_date'
           AND COLUMN_NAME = 'end_time'),
  'SELECT 1',
  'ALTER TABLE provider_blocked_date ADD COLUMN end_time TIME(0) NOT NULL DEFAULT ''23:59:59'''
));
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @sql = (SELECT IF(
  EXISTS(SELECT 1 FROM information_schema.STATISTICS
         WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'provider_blocked_date'
           AND INDEX_NAME = 'uk_provider_blocked_period'),
  'SELECT 1',
  'ALTER TABLE provider_blocked_date ADD UNIQUE INDEX uk_provider_blocked_period (provider_id, blocked_date, start_time, end_time)'
));
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- Add the replacement key before dropping the old key. The old key's leading
-- provider_id column also supports the provider foreign key, so MySQL needs the
-- replacement index to exist first.
SET @sql = (SELECT IF(
  EXISTS(SELECT 1 FROM information_schema.STATISTICS
         WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'provider_blocked_date'
           AND INDEX_NAME = 'uk_provider_blocked_date'),
  'ALTER TABLE provider_blocked_date DROP INDEX uk_provider_blocked_date',
  'SELECT 1'
));
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @sql = (SELECT IF(
  EXISTS(SELECT 1 FROM information_schema.STATISTICS
         WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'slot_recurrence'
           AND INDEX_NAME = 'idx_slot_recurrence_provider_active'),
  'SELECT 1',
  'ALTER TABLE slot_recurrence ADD INDEX idx_slot_recurrence_provider_active (provider_id, active, valid_until)'
));
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @sql = (SELECT IF(
  EXISTS(SELECT 1 FROM information_schema.STATISTICS
         WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'availability_slot'
           AND INDEX_NAME = 'idx_availability_slot_recurrence'),
  'SELECT 1',
  'ALTER TABLE availability_slot ADD INDEX idx_availability_slot_recurrence (recurrence_id, start_time)'
));
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @sql = (SELECT IF(
  EXISTS(SELECT 1 FROM information_schema.KEY_COLUMN_USAGE
         WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'availability_slot'
           AND CONSTRAINT_NAME = 'fk_availability_slot_recurrence'),
  'SELECT 1',
  'ALTER TABLE availability_slot ADD CONSTRAINT fk_availability_slot_recurrence FOREIGN KEY (recurrence_id) REFERENCES slot_recurrence (id)'
));
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;
