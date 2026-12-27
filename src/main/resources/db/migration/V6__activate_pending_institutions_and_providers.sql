-- Qualification approval is no longer a platform prerequisite. Preserve all records and
-- verification history while making legacy pending organizations operational.
UPDATE institution
SET status = 'ACTIVE'
WHERE status = 'PENDING';

-- Institutional providers are records managed by institutions, not platform login accounts.
-- Keep legacy users, memberships and relationships for history, but disable authentication.
UPDATE app_user
SET active = b'0'
WHERE account_type = 'INSTITUTIONAL_PROVIDER';

-- Provider verification columns remain for historical compatibility. They no longer gate
-- operation. Do not mark account contact verification complete: that remains an account
-- security requirement handled independently by AppUser.is_verified.
UPDATE provider p
LEFT JOIN app_user u ON u.id = p.user_id
SET p.lifecycle_status = 'ACTIVE',
    p.verification_status = 'VERIFIED',
    p.active = b'1',
    p.published = CASE WHEN p.user_id IS NULL OR u.verified = 1 THEN b'1' ELSE b'0' END,
    p.pending_reverification = b'0'
WHERE p.lifecycle_status = 'PENDING';
