CREATE TABLE IF NOT EXISTS push_subscriptions (
 token TEXT PRIMARY KEY,
 visitor_id TEXT NOT NULL,
 room_id TEXT NOT NULL REFERENCES rooms(id) ON DELETE CASCADE,
 updated_at INTEGER NOT NULL
);
CREATE INDEX IF NOT EXISTS push_subscriptions_room ON push_subscriptions(room_id);
