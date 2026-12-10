-- 待办表。字段与 App 的 Todo 一一对应，不多造用不上的列。
-- 时间统一用 epoch 毫秒（整数），与 App 的 Long 直接对齐，不做 ISO8601 转换。
CREATE TABLE IF NOT EXISTS todos (
  id         TEXT PRIMARY KEY,
  device_id  TEXT NOT NULL DEFAULT '',
  title      TEXT NOT NULL,
  category   TEXT NOT NULL DEFAULT '全部',
  done       INTEGER NOT NULL DEFAULT 0,
  is_pinned  INTEGER NOT NULL DEFAULT 0,
  pinned_at  INTEGER NOT NULL DEFAULT 0,
  due_at     INTEGER,
  created_at INTEGER NOT NULL,
  updated_at INTEGER NOT NULL,
  deleted_at INTEGER
);

-- 增量拉取按 updated_at 走，必须建索引，否则每次全表扫吃 D1 免费额度
CREATE INDEX IF NOT EXISTS idx_todos_updated ON todos(updated_at);
CREATE INDEX IF NOT EXISTS idx_todos_due ON todos(due_at) WHERE deleted_at IS NULL;
CREATE INDEX IF NOT EXISTS idx_todos_done ON todos(done) WHERE deleted_at IS NULL;
