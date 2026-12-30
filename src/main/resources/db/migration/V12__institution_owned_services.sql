-- Keep institution-created services in the existing service catalogue and scope them by owner.
SET @sql = (SELECT IF(
  EXISTS(SELECT 1 FROM information_schema.COLUMNS
         WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'service'
           AND COLUMN_NAME = 'institution_id'),
  'SELECT 1',
  'ALTER TABLE service ADD COLUMN institution_id BIGINT NULL'
));
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @sql = (SELECT IF(
  EXISTS(SELECT 1 FROM information_schema.STATISTICS
         WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'service'
           AND INDEX_NAME = 'idx_service_institution'),
  'SELECT 1',
  'ALTER TABLE service ADD INDEX idx_service_institution (institution_id)'
));
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @sql = (SELECT IF(
  EXISTS(SELECT 1 FROM information_schema.KEY_COLUMN_USAGE
         WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'service'
           AND CONSTRAINT_NAME = 'fk_service_institution'),
  'SELECT 1',
  'ALTER TABLE service ADD CONSTRAINT fk_service_institution FOREIGN KEY (institution_id) REFERENCES institution (id)'
));
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @sql = (SELECT IF(
  EXISTS(SELECT 1 FROM information_schema.STATISTICS
         WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'service'
           AND INDEX_NAME = 'uk_institution_service_name'),
  'SELECT 1',
  'ALTER TABLE service ADD CONSTRAINT uk_institution_service_name UNIQUE (institution_id, service_type)'
));
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;
