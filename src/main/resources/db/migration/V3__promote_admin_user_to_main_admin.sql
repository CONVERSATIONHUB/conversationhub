-- Promote the explicitly identified platform administrator in existing databases.
-- Apply once after V1 and V2, against the intended Conversation Hub database.
--
-- This is deliberately scoped by the seeded administrator's unique email and expected
-- prior state. It will not promote an arbitrary user named "Admin User" or overwrite
-- a different account type/role. The UPDATE is safe to re-run: after promotion, its
-- SEEKER precondition no longer matches.
--
-- Preflight: this must return exactly one row with account_type=SEEKER and role_name=SEEKER.
SELECT u.id, u.name, u.email, u.account_type, r.name AS role_name
FROM app_user u
JOIN app_role r ON r.id = u.role_id
WHERE u.email = 'admin@conversationhub.local';

-- Promote the target account and keep AccountType and AppRole aligned.
UPDATE app_user u
JOIN app_role old_role ON old_role.id = u.role_id AND old_role.name = 'SEEKER'
JOIN app_role admin_role ON admin_role.name = 'MAIN_ADMIN'
SET u.account_type = 'MAIN_ADMIN',
    u.role_id = admin_role.id,
    u.updated_at = CURRENT_TIMESTAMP(6)
WHERE u.email = 'admin@conversationhub.local'
  AND u.name = 'Admin User'
  AND u.account_type = 'SEEKER';

-- Postflight: this must return exactly one row with account_type=MAIN_ADMIN and role_name=MAIN_ADMIN.
SELECT u.id, u.name, u.email, u.account_type, r.name AS role_name
FROM app_user u
JOIN app_role r ON r.id = u.role_id
WHERE u.email = 'admin@conversationhub.local';
