-- MySQL 8 / InnoDB. Shared fixed-window state, serialized by one pre-created guard row per shard.
-- Bucket keys are HMAC-SHA256 digests; no source, account identifier, or credential is persisted.
CREATE TABLE auth_rate_limit_guard (
    shard_id INT NOT NULL,
    PRIMARY KEY (shard_id)
) ENGINE=InnoDB;

INSERT INTO auth_rate_limit_guard (shard_id) VALUES
(0),(1),(2),(3),(4),(5),(6),(7),(8),(9),(10),(11),(12),(13),(14),(15),
(16),(17),(18),(19),(20),(21),(22),(23),(24),(25),(26),(27),(28),(29),(30),(31),
(32),(33),(34),(35),(36),(37),(38),(39),(40),(41),(42),(43),(44),(45),(46),(47),
(48),(49),(50),(51),(52),(53),(54),(55),(56),(57),(58),(59),(60),(61),(62),(63);

CREATE TABLE auth_rate_limit_bucket (
    bucket_key CHAR(64) NOT NULL,
    shard_id INT NOT NULL,
    window_started_at DATETIME(6) NOT NULL,
    expires_at DATETIME(6) NOT NULL,
    request_count INT NOT NULL,
    PRIMARY KEY (bucket_key),
    KEY ix_auth_rate_limit_shard_expiry (shard_id, expires_at),
    CONSTRAINT fk_auth_rate_limit_bucket_guard FOREIGN KEY (shard_id)
        REFERENCES auth_rate_limit_guard (shard_id),
    CONSTRAINT ck_auth_rate_limit_shard CHECK (shard_id BETWEEN 0 AND 63),
    CONSTRAINT ck_auth_rate_limit_count CHECK (request_count > 0)
) ENGINE=InnoDB;
