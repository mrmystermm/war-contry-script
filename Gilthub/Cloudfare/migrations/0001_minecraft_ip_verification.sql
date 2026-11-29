CREATE TABLE IF NOT EXISTS minecraft_ip_verification_codes (
  id TEXT PRIMARY KEY,
  account_id INTEGER NOT NULL,
  code_hash TEXT NOT NULL,
  minecraft_uuid TEXT NOT NULL,
  minecraft_username TEXT NOT NULL,
  expires_at INTEGER NOT NULL,
  created_at INTEGER NOT NULL,
  approved_at INTEGER,
  used_at INTEGER
);
CREATE INDEX IF NOT EXISTS idx_minecraft_ip_codes_uuid
  ON minecraft_ip_verification_codes (minecraft_uuid, created_at);
CREATE INDEX IF NOT EXISTS idx_minecraft_ip_codes_hash
  ON minecraft_ip_verification_codes (code_hash);
