package com.chillbroz.huskychat;
import com.google.firebase.messaging.FirebaseMessagingService;
import com.google.firebase.messaging.RemoteMessage;
import java.util.Map;
public final class HuskyMessagingService extends FirebaseMessagingService {
    @Override public void onNewToken(String token) {
        HuskyPush.prefs(this).edit().putString("push_token", token).apply();
        String room=HuskyPush.prefs(this).getString("push_room", "");
        if (!room.isEmpty() && HuskyPush.prefs(this).getBoolean("notif_enabled", true))
            HuskyPush.register(getApplicationContext(), new HuskyApi(this, BuildConfig.BACKEND_URL), room, token);
    }
    @Override public void onMessageReceived(RemoteMessage message) {
        Map<String,String> data=message.getData();
        String room=data.getOrDefault("roomId", ""), id=data.getOrDefault("messageId", "");
        if (!room.matches("[A-Z0-9]{6}") || !id.matches("[0-9]+")) return;
        if (!room.equals(HuskyPush.prefs(this).getString("push_room", ""))) return;
        if (room.equals(HuskyPush.visibleRoom)) {
            java.util.function.Consumer<String> listener = HuskyPush.visibleListener;
            if (listener != null) listener.accept(room);
            return;
        }
        String account=HuskyPush.prefs(this).getString("push_account_key", "");
        if (HuskyPush.prefs(this).getStringSet("blocked:"+account, java.util.Set.of()).contains(data.getOrDefault("senderId", ""))) return;
        HuskyNotifications.postSystemNotification(this, data.getOrDefault("title", "Husky"),
            data.getOrDefault("body", "New room message"), room+":"+id);
    }
}
