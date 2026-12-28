-- Institutional providers are institution-managed records, not login accounts.
-- Preserve users, providers, memberships, and all foreign-key relationships for history.
UPDATE app_user
SET active = b'0'
WHERE account_type = 'INSTITUTIONAL_PROVIDER'
  AND active <> b'0';
