-- Account status managed by admins: active | inactive | blocked.
-- is_active stays as a mirror (TRUE only when status = 'active') so existing queries keep working.
ALTER TABLE users ADD COLUMN status VARCHAR(10) DEFAULT 'active' NOT NULL;
ALTER TABLE users ADD COLUMN status_reason VARCHAR(300);
ALTER TABLE users ADD COLUMN status_changed_at TIMESTAMP;
ALTER TABLE users ADD COLUMN last_login_at TIMESTAMP;

UPDATE users SET status = 'inactive' WHERE is_active = FALSE;

ALTER TABLE users ADD CONSTRAINT ck_users_status CHECK (status IN ('active', 'inactive', 'blocked'));
CREATE INDEX IF NOT EXISTS ix_users_role ON users (role, created_at);
