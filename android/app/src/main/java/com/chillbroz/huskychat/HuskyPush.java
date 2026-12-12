package com.chillbroz.huskychat;
import android.content.Context;
import android.content.SharedPreferences;
import com.google.firebase.FirebaseApp;
import com.google.firebase.messaging.FirebaseMessaging;
import org.json.JSONObject;
import org.json.JSONArray;
import java.util.Set;
import java.util.HashSet;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

final class HuskyPush {
    private static final ExecutorService TASKS=Executors.newSingleThreadExecutor();
    static volatile String visibleRoom="";
    static volatile java.util.function.Consumer<String> visibleListener;
    static SharedPreferences prefs(Context c){return c.getSharedPreferences("MainActivity",Context.MODE_PRIVATE);}
    static boolean configured(Context c){return !FirebaseApp.getApps(c).isEmpty();}
    static boolean registered(Context c,String room){return !room.isEmpty()&&prefs(c).getStringSet("push_registered_rooms",Set.of()).contains(room);}
    static void activate(Context c,HuskyApi api,String room){
        Set<String> joined=new HashSet<>(prefs(c).getStringSet("push_rooms",Set.of()));
        joined.add(room);prefs(c).edit().putStringSet("push_rooms",joined).apply();sync(c,api);
    }
    static void sync(Context context,HuskyApi api){
        Context app=context.getApplicationContext();
        if(!configured(app)||api==null)return;
        FirebaseMessaging.getInstance().getToken().addOnSuccessListener(token->{
            prefs(app).edit().putString("push_token",token).apply();
            register(app,api,token);
        }).addOnFailureListener(error->android.util.Log.w("HuskyPush","Push token unavailable"));
    }
    static void register(Context app,HuskyApi api,String token){
        String profile=prefs(app).getString("room_profile","");
        TASKS.execute(()->{
            if(!profile.equals(prefs(app).getString("room_profile","")))return;
            try{
                JSONObject response=api.request("POST","push",new JSONObject().put("allRooms",true).put("token",token));
                Set<String> rooms=new HashSet<>();JSONArray values=response.optJSONArray("rooms");
                if(values!=null)for(int i=0;i<values.length();i++)rooms.add(values.optString(i));
                if(profile.equals(prefs(app).getString("room_profile","")))prefs(app).edit().putStringSet("push_rooms",rooms).putStringSet("push_registered_rooms",rooms).apply();
            }catch(Exception error){
                prefs(app).edit().remove("push_registered_rooms").apply();
                android.util.Log.w("HuskyPush","Push registration unavailable");
            }
        });
    }
    static void forgetRoom(Context c,String room){
        Set<String> rooms=new HashSet<>(prefs(c).getStringSet("push_rooms",Set.of()));rooms.remove(room);
        Set<String> registered=new HashSet<>(prefs(c).getStringSet("push_registered_rooms",Set.of()));registered.remove(room);
        prefs(c).edit().putStringSet("push_rooms",rooms).putStringSet("push_registered_rooms",registered).apply();
        RoomState.cancel(c,room);
    }
    static void clear(Context context,HuskyApi api){
        Context app=context.getApplicationContext();String token=prefs(app).getString("push_token","");
        prefs(app).edit().remove("push_rooms").remove("push_registered_rooms").remove("push_room").apply();visibleRoom="";
        if(!token.isEmpty()&&api!=null)TASKS.execute(()->{try{api.request("DELETE","push",new JSONObject().put("token",token));}catch(Exception error){android.util.Log.w("HuskyPush","Push unsubscribe unavailable");}});
    }
}
