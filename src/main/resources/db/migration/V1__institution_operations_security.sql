-- Apply once to an existing MySQL deployment after backing up the database.
-- Preflight the one-institution rule first:
-- SELECT user_id, COUNT(*) FROM institution_membership
-- GROUP BY user_id HAVING COUNT(*) > 1;
-- Resolve duplicate memberships deliberately before applying the unique index.

SET @sql = (SELECT IF(
  EXISTS(SELECT 1 FROM information_schema.COLUMNS
         WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'app_user'
           AND COLUMN_NAME = 'must_change_password'),
  'SELECT 1',
  'ALTER TABLE app_user ADD COLUMN must_change_password BIT(1) NOT NULL DEFAULT b''0'''
));
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @sql = (SELECT IF(
  EXISTS(SELECT 1 FROM information_schema.COLUMNS
         WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'audit_log'
           AND COLUMN_NAME = 'institution_id'),
  'SELECT 1',
  'ALTER TABLE audit_log ADD COLUMN institution_id BIGINT NULL'
));
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @sql = (SELECT IF(
  EXISTS(SELECT 1 FROM information_schema.STATISTICS
         WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'institution_membership'
           AND INDEX_NAME = 'uk_institution_membership_user_global'),
  'SELECT 1',
  'ALTER TABLE institution_membership ADD UNIQUE INDEX uk_institution_membership_user_global (user_id)'
));
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @sql = (SELECT IF(
  EXISTS(SELECT 1 FROM information_schema.KEY_COLUMN_USAGE
         WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'audit_log'
           AND CONSTRAINT_NAME = 'FKinstitution_audit_log_institution'),
  'SELECT 1',
  'ALTER TABLE audit_log ADD CONSTRAINT FKinstitution_audit_log_institution FOREIGN KEY (institution_id) REFERENCES institution (id)'
));
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;
