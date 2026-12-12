# Room list and notification controls

Rooms sort by newest message activity, with pinned rooms first. Each group uses latest message time, then creation time and room code for stable ties. Rooms without messages use creation time. All rooms, My rooms and Archived remain available. Guest-created rooms are recognized using the signed browser identity; account-owned rooms are recognized across sessions. Guest ownership cannot be recovered by matching a display name on a different device.

Long-press a room to pin/unpin, mute/unmute, choose mention alerts while muted, mark as read, or archive/unarchive. There is no Mark unread action. Mute durations are 1 hour, 8 hours and until manually unmuted. Mute expires by timestamp and does not need a background timer. Muted rooms retain unread counts. Mention alerts are an explicit per-room exception and never override the global notifications-off setting.

Message previews default to on. Turning previews off hides message content in notifications and the room list. Password-protected rooms always show only Message received; the backend also omits their message text from push payloads and room-list previews. Public room listings expose previews only to current members.

Unread counts exclude your own messages and room events. Opening a room marks its loaded messages read; Mark as read on the room menu clears the badge without opening it. Read positions only move forward. Pin/mute/preview controls are local to this device/profile. Server read positions use the current signed browser session.

System Back returns from a chat to the room list while retaining membership, allowing notifications for joined rooms. Explicit Leave room withdraws membership. Push subscriptions now cover all joined rooms, including locked rooms, and remain active while browsing the room list. Native Android notification permission, channel mute and DND still apply.

Before deploying the backend, apply migrations/0012_room_inbox.sql to the existing D1 database. It adds read receipts and multi-room device push subscriptions without replacing the existing legacy subscription table.

A successful password join is remembered through signed session membership, not stored plaintext passwords. Display-name changes do not affect access. Reopening a joined room skips the password prompt and preserves the session role. Explicit Leave room, removed/blocked membership, expired rooms or cleared application/session data end remembered access.
