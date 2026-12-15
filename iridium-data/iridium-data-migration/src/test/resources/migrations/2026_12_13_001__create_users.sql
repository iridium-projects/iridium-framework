-- Initial users table
-- @up
CREATE TABLE users (
  id BIGINT PRIMARY KEY,
  email VARCHAR(255) NOT NULL
);

-- @down
DROP TABLE users;
