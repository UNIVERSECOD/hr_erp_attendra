-- Require a fresh login when moving browser sessions out of localStorage.
-- Password hashes, user roles and account identifiers remain unchanged.
UPDATE users SET session_version = session_version + 1;
