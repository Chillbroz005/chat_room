package com.chillbroz.huskychat;
import android.app.*;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.media.AudioAttributes;
import android.media.RingtoneManager;
import android.net.Uri;
import android.os.Build;
final class HuskyNotifications {
    static String ensureMessageChannel(android.content.Context context) {
        int generation = context.getSharedPreferences("MainActivity", android.content.Context.MODE_PRIVATE).getInt("notif_sound_generation", 0);
        // Keep Android preferences; create a channel only for explicit sound changes.
        String channelId = generation == 0 ? "husky_messages" : "husky_messages_sound_" + generation;
        NotificationManager manager = context.getSystemService(NotificationManager.class);
        if (manager != null && manager.getNotificationChannel(channelId) == null) {
            String saved = context.getSharedPreferences("MainActivity", android.content.Context.MODE_PRIVATE).getString("notif_sound_uri", null);
            Uri sound = saved == null ? RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
                : (saved.isEmpty() ? null : Uri.parse(saved));
            NotificationChannel channel = new NotificationChannel(channelId, "Room messages", NotificationManager.IMPORTANCE_HIGH);
            channel.setDescription("New messages in your active Husky room");
            channel.setSound(sound, sound == null ? null : notificationAudioAttributes());
            manager.createNotificationChannel(channel);
        }
        return channelId;
    }

    static AudioAttributes notificationAudioAttributes() {
        return new AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_NOTIFICATION)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build();
    }

    static void postSystemNotification(android.content.Context context,String title,String body,String tag){
        postSystemNotification(context,title,body,tag,false,false);
    }
    static void postSystemNotification(android.content.Context context, String title, String body, String tag, boolean locked, boolean mentioned) {
        String room=tag.split(":")[0];
        if(room.matches("[A-Z0-9]{6}")&&!RoomState.alert(context,room,mentioned))return;
        if(!RoomRules.preview(context.getSharedPreferences("MainActivity",android.content.Context.MODE_PRIVATE).getBoolean("notif_preview",true),locked||RoomState.locked(context,room)))body="Message received";
        if (!context.getSharedPreferences("MainActivity", android.content.Context.MODE_PRIVATE).getBoolean("notif_enabled", true)) return;
        if (Build.VERSION.SDK_INT >= 33 && context.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return;
        try {
            NotificationManager nm = context.getSystemService(NotificationManager.class);
            if (nm == null || !nm.areNotificationsEnabled()) return;
            String channelId = ensureMessageChannel(context);
            Intent open = new Intent(context, MainActivity.class).setFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP | Intent.FLAG_ACTIVITY_CLEAR_TOP);

            if (room.matches("[A-Z0-9]{6}")) open.putExtra("notification_room", room);
            PendingIntent pi = PendingIntent.getActivity(context, room.hashCode(), open, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
            Notification n = new Notification.Builder(context, channelId)
                .setSmallIcon(R.drawable.ic_husky_notification)
                .setContentTitle(title)
                .setContentText(body)
                .setStyle(new Notification.BigTextStyle().bigText(body))
                .setCategory(Notification.CATEGORY_MESSAGE)
                .setNumber(RoomState.unread(context,room))
                .setVisibility(Notification.VISIBILITY_PRIVATE)
                .setAutoCancel(true)
                .setContentIntent(pi)
                .build();
            nm.notify(room.matches("[A-Z0-9]{6}")?"room:"+room:tag, 1, n);
        } catch (Exception error) {
            android.util.Log.w("HuskyNotifications", "Could not post message notification", error);
        }
    }


}
