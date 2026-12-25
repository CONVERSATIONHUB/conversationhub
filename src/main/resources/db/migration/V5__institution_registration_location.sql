-- Persist the required institution registration geography.
-- Existing institutions are preserved and remain unchanged; the new fields are
-- nullable for historical records, while the registration service requires them.

SET @sql = (SELECT IF(
  EXISTS(SELECT 1 FROM information_schema.COLUMNS
         WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'institution'
           AND COLUMN_NAME = 'country'),
  'SELECT 1',
  'ALTER TABLE institution ADD COLUMN country VARCHAR(100) NULL'
));
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @sql = (SELECT IF(
  EXISTS(SELECT 1 FROM information_schema.COLUMNS
         WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'institution'
           AND COLUMN_NAME = 'region'),
  'SELECT 1',
  'ALTER TABLE institution ADD COLUMN region VARCHAR(100) NULL'
));
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;
