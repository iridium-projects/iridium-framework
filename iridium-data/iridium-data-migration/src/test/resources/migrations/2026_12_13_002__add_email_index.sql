-- @metadata
-- description: add email index concurrently
-- transactional: false

-- @up
CREATE INDEX idx_users_email ON users(email);

-- @down
DROP INDEX idx_users_email;
