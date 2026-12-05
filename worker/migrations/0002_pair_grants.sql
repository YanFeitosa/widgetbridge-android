CREATE TABLE IF NOT EXISTS widget_pair_grants (
  digest TEXT PRIMARY KEY NOT NULL CHECK(length(digest)=64),
  iv TEXT NOT NULL CHECK(length(iv)=16),
  box TEXT NOT NULL CHECK(length(box) BETWEEN 22 AND 1024),
  expires_at INTEGER NOT NULL
);
