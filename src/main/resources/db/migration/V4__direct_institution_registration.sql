-- Direct Main Admin institution registration.
-- Existing institution rows and audit history are preserved. In particular, this migration
-- does not change PENDING, APPROVED, or SUSPENDED institution rows.

SET @sql = (SELECT IF(
  EXISTS(SELECT 1 FROM information_schema.COLUMNS
         WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'institution'
           AND COLUMN_NAME = 'registered_by_user_id'),
  'SELECT 1',
  'ALTER TABLE institution ADD COLUMN registered_by_user_id BIGINT NULL'
));
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

ALTER TABLE institution
  MODIFY COLUMN status ENUM('PENDING','APPROVED','ACTIVE','SUSPENDED','REJECTED') NOT NULL;

CREATE TABLE IF NOT EXISTS institution_service_category (
  id BIGINT NOT NULL AUTO_INCREMENT,
  institution_id BIGINT NOT NULL,
  category ENUM('INSTITUTIONAL','HEALTHCARE','COUNSELLING_COMFORTING','PASTORAL') NOT NULL,
  PRIMARY KEY (id),
  CONSTRAINT uk_institution_service_category UNIQUE (institution_id, category)
) ENGINE=InnoDB;

SET @sql = (SELECT IF(
  EXISTS(SELECT 1 FROM information_schema.KEY_COLUMN_USAGE
         WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'institution'
           AND CONSTRAINT_NAME = 'FKinstitution_registered_by'),
  'SELECT 1',
  'ALTER TABLE institution ADD CONSTRAINT FKinstitution_registered_by FOREIGN KEY (registered_by_user_id) REFERENCES app_user (id)'
));
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @sql = (SELECT IF(
  EXISTS(SELECT 1 FROM information_schema.KEY_COLUMN_USAGE
         WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'institution_service_category'
           AND CONSTRAINT_NAME = 'FKinstitution_service_category_institution'),
  'SELECT 1',
  'ALTER TABLE institution_service_category ADD CONSTRAINT FKinstitution_service_category_institution FOREIGN KEY (institution_id) REFERENCES institution (id)'
));
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

