CREATE TABLE IF NOT EXISTS room_read_receipts (
 room_id TEXT NOT NULL REFERENCES rooms(id) ON DELETE CASCADE,
 visitor_id TEXT NOT NULL,
 last_read_id INTEGER NOT NULL DEFAULT 0,
 PRIMARY KEY(room_id,visitor_id)
);
CREATE TABLE IF NOT EXISTS device_room_push_subscriptions (
 token TEXT NOT NULL,
 visitor_id TEXT NOT NULL,
 room_id TEXT NOT NULL REFERENCES rooms(id) ON DELETE CASCADE,
 updated_at INTEGER NOT NULL,
 PRIMARY KEY(token,room_id)
);
CREATE INDEX IF NOT EXISTS device_room_push_room ON device_room_push_subscriptions(room_id);
