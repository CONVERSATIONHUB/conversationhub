-- Phase 4: Independent Provider Management schema update for existing MySQL deployments.
-- Back up the database before applying. Safe to run once; checks column/table existence.

-- 1) Extended provider profile fields (live + pending re-verification snapshot)
SET @sql = (SELECT IF(
  EXISTS(SELECT 1 FROM information_schema.COLUMNS
         WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'provider' AND COLUMN_NAME = 'biography'),
  'SELECT 1',
  'ALTER TABLE provider ADD COLUMN biography TEXT NULL'
));
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @sql = (SELECT IF(
  EXISTS(SELECT 1 FROM information_schema.COLUMNS
         WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'provider' AND COLUMN_NAME = 'certifications'),
  'SELECT 1',
  'ALTER TABLE provider ADD COLUMN certifications VARCHAR(2000) NULL'
));
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @sql = (SELECT IF(
  EXISTS(SELECT 1 FROM information_schema.COLUMNS
         WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'provider' AND COLUMN_NAME = 'experience_years'),
  'SELECT 1',
  'ALTER TABLE provider ADD COLUMN experience_years INT NULL'
));
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @sql = (SELECT IF(
  EXISTS(SELECT 1 FROM information_schema.COLUMNS
         WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'provider' AND COLUMN_NAME = 'languages'),
  'SELECT 1',
  'ALTER TABLE provider ADD COLUMN languages VARCHAR(200) NULL'
));
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @sql = (SELECT IF(
  EXISTS(SELECT 1 FROM information_schema.COLUMNS
         WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'provider' AND COLUMN_NAME = 'public_description'),
  'SELECT 1',
  'ALTER TABLE provider ADD COLUMN public_description VARCHAR(2000) NULL'
));
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @sql = (SELECT IF(
  EXISTS(SELECT 1 FROM information_schema.COLUMNS
         WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'provider' AND COLUMN_NAME = 'timezone'),
  'SELECT 1',
  'ALTER TABLE provider ADD COLUMN timezone VARCHAR(60) NOT NULL DEFAULT ''UTC'''
));
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @sql = (SELECT IF(
  EXISTS(SELECT 1 FROM information_schema.COLUMNS
         WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'provider' AND COLUMN_NAME = 'pending_biography'),
  'SELECT 1',
  'ALTER TABLE provider ADD COLUMN pending_biography TEXT NULL'
));
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @sql = (SELECT IF(
  EXISTS(SELECT 1 FROM information_schema.COLUMNS
         WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'provider' AND COLUMN_NAME = 'pending_certifications'),
  'SELECT 1',
  'ALTER TABLE provider ADD COLUMN pending_certifications TEXT NULL'
));
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @sql = (SELECT IF(
  EXISTS(SELECT 1 FROM information_schema.COLUMNS
         WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'provider' AND COLUMN_NAME = 'pending_experience_years'),
  'SELECT 1',
  'ALTER TABLE provider ADD COLUMN pending_experience_years INT NULL'
));
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @sql = (SELECT IF(
  EXISTS(SELECT 1 FROM information_schema.COLUMNS
         WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'provider' AND COLUMN_NAME = 'pending_languages'),
  'SELECT 1',
  'ALTER TABLE provider ADD COLUMN pending_languages VARCHAR(200) NULL'
));
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @sql = (SELECT IF(
  EXISTS(SELECT 1 FROM information_schema.COLUMNS
         WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'provider' AND COLUMN_NAME = 'pending_public_description'),
  'SELECT 1',
  'ALTER TABLE provider ADD COLUMN pending_public_description TEXT NULL'
));
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- 2) Provider-owned service offerings and pricing
CREATE TABLE IF NOT EXISTS provider_service (
  id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  provider_id BIGINT UNSIGNED NOT NULL,
  service_id BIGINT UNSIGNED NULL,
  name VARCHAR(150) NOT NULL,
  description VARCHAR(1000) NULL,
  category ENUM('INSTITUTIONAL','HEALTHCARE','COUNSELLING_COMFORTING','PASTORAL') NOT NULL,
  duration_minutes INT NOT NULL DEFAULT 30,
  price DECIMAL(12,2) NOT NULL DEFAULT 0.00,
  currency VARCHAR(10) NOT NULL DEFAULT 'TZS',
  free_service BIT(1) NOT NULL DEFAULT b'1',
  active BIT(1) NOT NULL DEFAULT b'1',
  created_at DATETIME(6) NOT NULL,
  updated_at DATETIME(6) NOT NULL,
  PRIMARY KEY (id),
  KEY idx_provider_service_provider (provider_id),
  CONSTRAINT fk_provider_service_provider FOREIGN KEY (provider_id) REFERENCES provider (id),
  CONSTRAINT fk_provider_service_base_service FOREIGN KEY (service_id) REFERENCES service (id)
) ENGINE=InnoDB;

-- 3) Provider unavailable / blocked dates
CREATE TABLE IF NOT EXISTS provider_blocked_date (
  id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  provider_id BIGINT UNSIGNED NOT NULL,
  blocked_date DATE NOT NULL,
  reason VARCHAR(255) NULL,
  created_at DATETIME(6) NOT NULL,
  PRIMARY KEY (id),
  UNIQUE KEY uk_provider_blocked_date (provider_id, blocked_date),
  CONSTRAINT fk_provider_blocked_date_provider FOREIGN KEY (provider_id) REFERENCES provider (id)
) ENGINE=InnoDB;

-- 4) Secure verification document metadata (file bytes stored outside webroot)
CREATE TABLE IF NOT EXISTS provider_verification_document (
  id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  verification_record_id BIGINT UNSIGNED NULL,
  provider_id BIGINT UNSIGNED NOT NULL,
  original_filename VARCHAR(255) NOT NULL,
  storage_key VARCHAR(120) NOT NULL,
  content_type VARCHAR(100) NOT NULL,
  size_bytes BIGINT NOT NULL,
  uploaded_by_user_id BIGINT UNSIGNED NULL,
  uploaded_at DATETIME(6) NOT NULL,
  PRIMARY KEY (id),
  UNIQUE KEY uk_provider_verification_doc_key (storage_key),
  KEY idx_provider_verification_doc_provider (provider_id),
  CONSTRAINT fk_verification_doc_record FOREIGN KEY (verification_record_id) REFERENCES verification_record (id),
  CONSTRAINT fk_verification_doc_provider FOREIGN KEY (provider_id) REFERENCES provider (id),
  CONSTRAINT fk_verification_doc_user FOREIGN KEY (uploaded_by_user_id) REFERENCES app_user (id)
) ENGINE=InnoDB;
