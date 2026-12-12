package com.chillbroz.huskychat;
import com.google.firebase.messaging.FirebaseMessagingService;
import com.google.firebase.messaging.RemoteMessage;
import java.util.Map;
import java.util.Set;
public final class HuskyMessagingService extends FirebaseMessagingService {
 @Override public void onNewToken(String token){
  HuskyPush.prefs(this).edit().putString("push_token",token).apply();
  HuskyPush.register(getApplicationContext(),new HuskyApi(this,BuildConfig.BACKEND_URL),token);
 }
 @Override public void onMessageReceived(RemoteMessage message){
  Map<String,String> data=message.getData();
  String room=data.getOrDefault("roomId",""),rawId=data.getOrDefault("messageId","");
  if(!room.matches("[A-Z0-9]{6}")||!rawId.matches("[0-9]{1,18}"))return;
  if(!HuskyPush.prefs(this).getStringSet("push_rooms",Set.of()).contains(room))return;
  String account=HuskyPush.prefs(this).getString("push_account_key","");
  if(HuskyPush.prefs(this).getStringSet("blocked:"+account,Set.of()).contains(data.getOrDefault("senderId","")))return;
  java.util.function.Consumer<String> listener=HuskyPush.visibleListener;
  if(room.equals(HuskyPush.visibleRoom)){if(listener!=null)listener.accept(room);return;}
  long id=Long.parseLong(rawId),stamp;
  try{stamp=Long.parseLong(data.getOrDefault("createdAt","0"));}catch(NumberFormatException e){stamp=System.currentTimeMillis();}
  boolean locked="1".equals(data.get("locked"))||(data.get("locked")==null&&RoomState.locked(this,room)),mentioned="1".equals(data.get("mentioned"));
  String body=data.getOrDefault("body","Message received");
  if(!RoomState.receive(this,room,id,stamp,body,locked))return;
  if(listener!=null)listener.accept(room);
  if(RoomState.alert(this,room,mentioned))HuskyNotifications.postSystemNotification(this,data.getOrDefault("title","Husky"),body,room+":"+id,locked,mentioned);
 }
}
