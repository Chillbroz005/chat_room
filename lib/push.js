// FCM credentials belong only in the FCM_SERVICE_ACCOUNT Cloudflare secret.
const json=(value,status=200)=>Response.json(value,{status,headers:{'cache-control':'no-store'}});
export function mentionsName(text,name){
 if(!name)return false;
 const lower=String(text||'').toLowerCase(),term='@'+String(name).toLowerCase();
 let at=lower.indexOf(term);
 while(at>=0){
  const before=at===0?' ':lower[at-1],after=lower[at+term.length]||' ';
  if(!/[\p{L}\p{N}_]/u.test(before)&&!/[\p{L}\p{N}_]/u.test(after))return true;
  at=lower.indexOf(term,at+term.length);
 }
 return false;
}
export function pushConfigured(env){return !!env.FCM_SERVICE_ACCOUNT;}
const b64url=bytes=>btoa(String.fromCharCode(...bytes)).replaceAll('+','-').replaceAll('/','_').replace(/=+$/,'');
const encode=value=>b64url(new TextEncoder().encode(JSON.stringify(value)));
async function accessToken(env){
 const account=JSON.parse(env.FCM_SERVICE_ACCOUNT);
 if(!account.project_id||!account.client_email||!account.private_key)throw new Error('FCM configuration is incomplete');
 const issued=Math.floor(Date.now()/1000);
 const claims=encode({alg:'RS256',typ:'JWT'})+'.'+encode({iss:account.client_email,scope:'https://www.googleapis.com/auth/firebase.messaging',aud:'https://oauth2.googleapis.com/token',iat:issued,exp:issued+3600});
 const pem=account.private_key.replace(/-----[^-]+-----/g,'').replace(/\s/g,'');
 const key=await crypto.subtle.importKey('pkcs8',Uint8Array.from(atob(pem),c=>c.charCodeAt(0)),{name:'RSASSA-PKCS1-v1_5',hash:'SHA-256'},false,['sign']);
 const signature=await crypto.subtle.sign('RSASSA-PKCS1-v1_5',key,new TextEncoder().encode(claims));
 const response=await fetch('https://oauth2.googleapis.com/token',{method:'POST',headers:{'content-type':'application/x-www-form-urlencoded'},body:new URLSearchParams({grant_type:'urn:ietf:params:oauth:grant-type:jwt-bearer',assertion:claims+'.'+b64url(new Uint8Array(signature))}),signal:AbortSignal.timeout(8000)});
 const payload=await response.json();
 if(!response.ok||!payload.access_token)throw new Error('FCM server authorization failed');
 return {token:payload.access_token,project:account.project_id};
}
export async function registerPush(db,env,request,visitorId){
 const body=await request.json();
 const token=String(body.token||'');
 if(token.length<20||token.length>4096||!/^[A-Za-z0-9_:.-]+$/.test(token))return json({error:'Invalid push token.'},400);
 if(request.method==='DELETE'){
  await db.prepare('DELETE FROM push_subscriptions WHERE token=? AND visitor_id=?').bind(token,visitorId).run();
  return json({ok:true});
 }
 if(!pushConfigured(env))return json({error:'Background push is not configured on this server.'},503);
 if(body.allRooms===true){
  const memberships=await db.prepare('SELECT m.room_id FROM members m JOIN rooms r ON r.id=m.room_id WHERE m.visitor_id=? AND r.expires_at>? AND NOT EXISTS(SELECT 1 FROM blocked b WHERE b.room_id=m.room_id AND b.visitor_id=m.visitor_id)').bind(visitorId,Date.now()).all();
  if(memberships.results.length){
   const anchor=memberships.results[0].room_id;
   await db.prepare('INSERT INTO push_subscriptions(token,visitor_id,room_id,updated_at) VALUES(?,?,?,?) ON CONFLICT(token) DO UPDATE SET visitor_id=excluded.visitor_id,room_id=excluded.room_id,updated_at=excluded.updated_at').bind(token,visitorId,anchor,Date.now()).run();
  }else await db.prepare('DELETE FROM push_subscriptions WHERE token=? AND visitor_id=?').bind(token,visitorId).run();
  return json({ok:true,rooms:memberships.results.map(m=>m.room_id)});
 }
 const roomId=String(body.roomId||'').toUpperCase();
 if(!/^[A-Z0-9]{6}$/.test(roomId))return json({error:'Invalid room.'},400);
 const allowed=await db.prepare('SELECT 1 FROM members m JOIN rooms r ON r.id=m.room_id WHERE m.room_id=? AND m.visitor_id=? AND r.expires_at>? AND NOT EXISTS (SELECT 1 FROM blocked b WHERE b.room_id=m.room_id AND b.visitor_id=m.visitor_id)').bind(roomId,visitorId,Date.now()).first();
 if(!allowed)return json({error:'Join this room first.'},403);
 await db.prepare('INSERT INTO push_subscriptions(token,visitor_id,room_id,updated_at) VALUES(?,?,?,?) ON CONFLICT(token) DO UPDATE SET visitor_id=excluded.visitor_id,room_id=excluded.room_id,updated_at=excluded.updated_at').bind(token,visitorId,roomId,Date.now()).run();
 return json({ok:true});
}
export async function sendRoomPush(db,env,roomId,messageId){
 if(!pushConfigured(env)||!messageId)return;
 const message=await db.prepare("SELECT m.*,r.name,r.password_hash FROM messages m JOIN rooms r ON r.id=m.room_id WHERE m.id=? AND m.room_id=? AND m.kind!='event' AND r.expires_at>?").bind(messageId,roomId,Date.now()).first();
 if(!message)return;
 const rows=await db.prepare("SELECT DISTINCT p.token,p.visitor_id,m.display_name FROM push_subscriptions p JOIN members m ON m.visitor_id=p.visitor_id AND m.room_id=? WHERE m.room_id=? AND p.visitor_id<>? AND p.updated_at>? AND NOT EXISTS (SELECT 1 FROM blocked b WHERE b.room_id=m.room_id AND b.visitor_id=p.visitor_id) AND NOT EXISTS (SELECT 1 FROM browser_accounts a JOIN browser_accounts s ON a.account_id=s.account_id WHERE a.visitor_id=p.visitor_id AND s.visitor_id=?) LIMIT 100").bind(roomId,roomId,message.sender_id,Date.now()-30*86400000,message.sender_id).all();
 if(!rows.results?.length)return;
 const auth=await accessToken(env);
 const locked=!!message.password_hash;
 const data={roomId,senderId:message.sender_id,messageId:String(message.id),title:message.name,locked:locked?'1':'0',
  createdAt:String(message.created_at),kind:message.kind,body:locked?'Message received':message.display_name+': '+(message.kind==='gif'?'Sent a GIF/Sticker':message.text)};
 // Bounded batches keep network concurrency and response lifetime predictable.
 for(let offset=0;offset<rows.results.length;offset+=20){
  await Promise.all(rows.results.slice(offset,offset+20).map(async row=>{
   const mentioned=mentionsName(message.text,row.display_name);
   const response=await fetch('https://fcm.googleapis.com/v1/projects/'+encodeURIComponent(auth.project)+'/messages:send',{method:'POST',headers:{'content-type':'application/json',authorization:'Bearer '+auth.token},body:JSON.stringify({message:{token:row.token,data:{...data,mentioned:mentioned?'1':'0'},android:{priority:'HIGH',ttl:'300s'}}}),signal:AbortSignal.timeout(8000)});
   if(!response.ok){
    const error=await response.json().catch(()=>({}));
    if(error.error?.details?.some(d=>d.errorCode==='UNREGISTERED'))await db.prepare('DELETE FROM push_subscriptions WHERE token=?').bind(row.token).run();
    else console.error('FCM delivery failed',{status:response.status,roomId,messageId});
   }
  }));
 }
}
export function queueRoomPush(context,promise){
 const task=promise.catch(()=>console.error('Room push delivery failed'));
 if(context?.waitUntil){context.waitUntil(task);return;}
 return task;
}

export function pushAnchorStatement(db,retiringRoom='',stamp=Date.now()){
 // room_id remains a valid foreign-key anchor; delivery uses current memberships.
 // Move anchors before a room expires/is deleted so other joined rooms keep push.
 return db.prepare(`UPDATE push_subscriptions SET room_id=(
  SELECT m.room_id FROM members m JOIN rooms r ON r.id=m.room_id
  WHERE m.visitor_id=push_subscriptions.visitor_id AND r.expires_at>? AND r.id<>?
   AND NOT EXISTS(SELECT 1 FROM blocked b WHERE b.room_id=m.room_id AND b.visitor_id=m.visitor_id)
  ORDER BY m.joined_at DESC,m.room_id LIMIT 1)
 WHERE (room_id IN(SELECT id FROM rooms WHERE expires_at<=?) OR room_id=?)
 AND EXISTS(SELECT 1 FROM members m JOIN rooms r ON r.id=m.room_id
  WHERE m.visitor_id=push_subscriptions.visitor_id AND r.expires_at>? AND r.id<>?
   AND NOT EXISTS(SELECT 1 FROM blocked b WHERE b.room_id=m.room_id AND b.visitor_id=m.visitor_id))`)
 .bind(stamp,retiringRoom,stamp,retiringRoom,stamp,retiringRoom);
}
