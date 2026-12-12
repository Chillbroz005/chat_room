package com.chillbroz.huskychat;
import android.content.Context;
import android.content.SharedPreferences;
import com.google.firebase.FirebaseApp;
import com.google.firebase.messaging.FirebaseMessaging;
import org.json.JSONObject;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

final class HuskyPush {
    private static final ExecutorService TASKS = Executors.newSingleThreadExecutor();
    static volatile String visibleRoom = "";
    static volatile java.util.function.Consumer<String> visibleListener;
    static SharedPreferences prefs(Context context) { return context.getSharedPreferences("MainActivity", Context.MODE_PRIVATE); }
    static boolean configured(Context context) { return !FirebaseApp.getApps(context).isEmpty(); }
    static boolean registered(Context context, String room) { return !room.isEmpty() && room.equals(prefs(context).getString("push_registered_room", "")); }
    static void activate(Context context, HuskyApi api, String room) {
        Context app = context.getApplicationContext();
        prefs(app).edit().putString("push_room", room).apply();
        sync(app, api);
    }
    static void sync(Context context, HuskyApi api) {
        Context app = context.getApplicationContext();
        if (!configured(app)) return;
        if (!prefs(app).getBoolean("notif_enabled", true)) { clear(app, api); return; }
        String room = prefs(app).getString("push_room", "");
        if (room.isEmpty()) return;
        FirebaseMessaging.getInstance().getToken().addOnSuccessListener(token -> {
            prefs(app).edit().putString("push_token", token).apply();
            register(app, api, room, token);
        }).addOnFailureListener(error -> android.util.Log.w("HuskyPush", "Push token unavailable"));
    }
    static void register(Context app, HuskyApi api, String room, String token) {
        TASKS.execute(() -> {
            if (!room.equals(prefs(app).getString("push_room", ""))) return;
            try {
                api.request("POST", "push", new JSONObject().put("roomId", room).put("token", token));
                if (room.equals(prefs(app).getString("push_room", "")))
                    prefs(app).edit().putString("push_registered_room", room).apply();
            } catch (Exception error) {
                prefs(app).edit().remove("push_registered_room").apply();
                android.util.Log.w("HuskyPush", "Push registration unavailable");
            }
        });
    }
    static void clear(Context context, HuskyApi api) {
        Context app=context.getApplicationContext();
        String token=prefs(app).getString("push_token", "");
        prefs(app).edit().remove("push_room").remove("push_registered_room").apply();
        visibleRoom="";
        if (!token.isEmpty() && api != null) TASKS.execute(() -> {
            try { api.request("DELETE", "push", new JSONObject().put("token", token)); }
            catch (Exception error) { android.util.Log.w("HuskyPush", "Push unsubscribe unavailable"); }
        });
    }
}
