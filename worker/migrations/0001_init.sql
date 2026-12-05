CREATE TABLE IF NOT EXISTS widget (
  id INTEGER PRIMARY KEY CHECK (id=1),
  version INTEGER NOT NULL CHECK (version >= 1),
  title TEXT NOT NULL CHECK (length(title) BETWEEN 1 AND 42),
  subtitle TEXT NOT NULL CHECK (length(subtitle) <= 90),
  style TEXT NOT NULL CHECK (style IN ('dark','light')),
  variant TEXT NOT NULL CHECK (variant IN ('card','avatar'))
);
