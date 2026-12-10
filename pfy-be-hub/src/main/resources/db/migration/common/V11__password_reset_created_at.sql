-- When each reset email was requested, so a user can be limited to 3 per day. Older rows count as "now".
ALTER TABLE password_resets ADD COLUMN created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP;
CREATE INDEX IF NOT EXISTS ix_password_resets_user ON password_resets (user_id, created_at);
