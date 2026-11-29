CREATE TABLE login_challenges (
 id varchar(40) NOT NULL PRIMARY KEY,
 nonce_hash varchar(64) NOT NULL,
 expires_at timestamp(6) with time zone NOT NULL
);
CREATE INDEX idx_login_challenges_expiry ON login_challenges (expires_at);
