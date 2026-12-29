-- Independent provider accounts can be created before they configure an offering.
-- Preserve the referenced service.id signedness (this deployment uses BIGINT UNSIGNED).
ALTER TABLE provider MODIFY COLUMN service_id BIGINT UNSIGNED NULL;
