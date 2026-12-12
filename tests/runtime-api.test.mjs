import test from 'node:test';
import assert from 'node:assert/strict';
import { readdirSync, readFileSync } from 'node:fs';
import { sendRoomPush, mentionsName } from '../lib/push.js';
import { onRequest } from '../functions/api/[[path]].js';

let DatabaseSync = null;
try {
  ({ DatabaseSync } = await import('node:sqlite'));
} catch {
  // Node < 22.5 (e.g. Node 20 in CI) does not include node:sqlite
}

const secret = 'test-only-session-secret-at-least-32-characters';

test('runtime: missing SESSION_SECRET fails closed before handling requests', async () => {
  const response = await onRequest({
    request: new Request('https://example.test/api/account'),
    env: {}
  });
  assert.equal(response.status, 503);
  assert.match((await response.json()).error, /Server setup incomplete/);
  assert.equal(response.headers.get('set-cookie'), null);
});

test('runtime: valid configuration issues a signed HttpOnly Secure session cookie', async () => {
  const response = await onRequest({
    request: new Request('https://example.test/api/account', {
      headers: { 'X-Visitor-Id': 'attacker-controlled-id' }
    }),
    env: { SESSION_SECRET: secret }
  });
  // The DB binding is intentionally absent: this checks the real handler's fail-closed path.
  assert.equal(response.status, 503);
  const cookie = response.headers.get('set-cookie') || '';
  assert.match(cookie, /__Host-husky-session=[0-9a-f-]{36}\.[0-9a-f]{64}/);
  assert.match(cookie, /HttpOnly/);
  assert.match(cookie, /Secure/);
  assert.match(cookie, /SameSite=Lax/);
  const issuedId = response.headers.get('X-Husky-Visitor-Id');
  assert.ok(issuedId);
  assert.notEqual(issuedId, 'attacker-controlled-id');
});

test('runtime: malformed session cookie is replaced with a fresh signed identity', async () => {
  const response = await onRequest({
    request: new Request('https://example.test/api/account', {
      headers: { Cookie: '__Host-husky-session=not-a-valid-session' }
    }),
    env: { SESSION_SECRET: secret }
  });
  assert.equal(response.status, 503);
  assert.match(response.headers.get('set-cookie') || '', /__Host-husky-session=[0-9a-f-]{36}\.[0-9a-f]{64}/);
  assert.notEqual(response.headers.get('X-Husky-Visitor-Id'), 'not-a-valid-session');
});


function createTestDb() {
  const sqlite = new DatabaseSync(':memory:');
  sqlite.exec('PRAGMA foreign_keys = ON;');
  const migrationsDir = new URL('../migrations/', import.meta.url);
  for (const file of readdirSync(migrationsDir).filter(f => f.endsWith('.sql')).sort()) {
    const sql = readFileSync(new URL(file, migrationsDir), 'utf8').replace(/--.*$/gm, '');
    for (const stmt of sql.split(';').map(s => s.trim()).filter(Boolean)) {
      try { sqlite.exec(stmt + ';'); } catch (e) { if (!/duplicate column name/i.test(String(e))) throw e; }
    }
  }
  const wrap = {
    withSession() { return wrap; },
    prepare(sql) {
      const stmt = sqlite.prepare(sql);
      let bound = [];
      const boundApi = {
        bind(...args) { bound = args; return boundApi; },
        async first() { return stmt.get(...bound) ?? null; },
        async all() { return { results: stmt.all(...bound) }; },
        async run() {
          const info = stmt.run(...bound);
          return { meta: { changes: Number(info.changes || 0), last_row_id: Number(info.lastInsertRowid || 0) } };
        }
      };
      return boundApi;
    },
    async batch(statements) {
      const results = [];
      for (const s of statements) results.push(await s.run());
      return results;
    }
  };
  return wrap;
}

function cookieHeader(res) {
  const raw = res.headers.get('set-cookie') || '';
  return raw.split(';')[0];
}

test('runtime: assigned usernames cannot be reused until the room expires, and room password never grants admin', { skip: !DatabaseSync }, async () => {
  const DB = createTestDb();
  const env = { SESSION_SECRET: secret, DB };

  // 1. Creator signs up and creates a password-protected room
  const signupRes = await onRequest({
    request: new Request('https://example.test/api/account/signup', {
      method: 'POST',
      headers: { 'content-type': 'application/json' },
      body: JSON.stringify({ username: 'AliceHost', email: 'alice@example.com', password: 'password123', avatar: '🐺' })
    }),
    env
  });
  assert.equal(signupRes.status, 201);
  const aliceCookie = cookieHeader(signupRes);

  const createRes = await onRequest({
    request: new Request('https://example.test/api/rooms', {
      method: 'POST',
      headers: { 'content-type': 'application/json', Cookie: aliceCookie },
      body: JSON.stringify({ name: 'Secret Room', password: 'roompass123', expiresMinutes: 60 })
    }),
    env
  });
  assert.equal(createRes.status, 201);
  const created = await createRes.json();
  assert.ok(created.adminKey, 'creator receives adminKey even when logged in');
  const roomId = created.room.id;

  // 2. Guest B joins with the room password and a custom username "Bob"
  const joinBobRes = await onRequest({
    request: new Request(`https://example.test/api/rooms/${roomId}/join`, {
      method: 'POST',
      headers: { 'content-type': 'application/json' },
      body: JSON.stringify({ password: 'roompass123', displayName: 'Bob' })
    }),
    env
  });
  assert.equal(joinBobRes.status, 200);
  const bobCookie = cookieHeader(joinBobRes);
  const bobJoin = await joinBobRes.json();
  assert.equal(bobJoin.member.role, 'member');
  assert.equal(bobJoin.member.displayName, 'Bob');

  // Guest B renames to "Bobby", then leaves
  const renameRes = await onRequest({
    request: new Request(`https://example.test/api/rooms/${roomId}/username`, {
      method: 'PATCH',
      headers: { 'content-type': 'application/json', Cookie: bobCookie },
      body: JSON.stringify({ displayName: 'Bobby' })
    }),
    env
  });
  assert.equal(renameRes.status, 200);

  const leaveBobRes = await onRequest({
    request: new Request(`https://example.test/api/rooms/${roomId}/leave`, {
      method: 'POST',
      headers: { 'content-type': 'application/json', Cookie: bobCookie },
      body: '{}'
    }),
    env
  });
  assert.equal(leaveBobRes.status, 200);

  // 3. Guest C cannot reuse "Bobby" (or "AliceHost") even after Bob left
  const reuseRes = await onRequest({
    request: new Request(`https://example.test/api/rooms/${roomId}/join`, {
      method: 'POST',
      headers: { 'content-type': 'application/json' },
      body: JSON.stringify({ password: 'roompass123', displayName: 'bobby' })
    }),
    env
  });
  assert.equal(reuseRes.status, 409);

  // 4. Creator logs in on Browser B with the same account and joins using the room password -> must be member, NOT admin
  const loginBRes = await onRequest({
    request: new Request('https://example.test/api/account/login', {
      method: 'POST',
      headers: { 'content-type': 'application/json' },
      body: JSON.stringify({ username: 'AliceHost', password: 'password123' })
    }),
    env
  });
  assert.equal(loginBRes.status, 200);
  const browserBCookie = cookieHeader(loginBRes);

  const joinRoomPassRes = await onRequest({
    request: new Request(`https://example.test/api/rooms/${roomId}/join`, {
      method: 'POST',
      headers: { 'content-type': 'application/json', Cookie: browserBCookie },
      body: JSON.stringify({ password: 'roompass123' })
    }),
    env
  });
  assert.equal(joinRoomPassRes.status, 200);
  const joinRoomPass = await joinRoomPassRes.json();
  assert.equal(joinRoomPass.member.role, 'member');

  // Leave Browser B and rejoin with the admin password -> must be admin
  await onRequest({
    request: new Request(`https://example.test/api/rooms/${roomId}/leave`, {
      method: 'POST',
      headers: { 'content-type': 'application/json', Cookie: browserBCookie },
      body: '{}'
    }),
    env
  });

  const joinAdminRes = await onRequest({
    request: new Request(`https://example.test/api/rooms/${roomId}/join`, {
      method: 'POST',
      headers: { 'content-type': 'application/json', Cookie: browserBCookie, 'X-Admin-Key': created.adminKey },
      body: JSON.stringify({ password: created.adminKey })
    }),
    env
  });
  assert.equal(joinAdminRes.status, 200);
  const joinAdmin = await joinAdminRes.json();
  assert.equal(joinAdmin.member.role, 'admin');

  // 5. Creator on original browser leaves, rejoins with room password -> member, then leaves and rejoins with adminKey -> admin
  await onRequest({
    request: new Request(`https://example.test/api/rooms/${roomId}/leave`, {
      method: 'POST',
      headers: { 'content-type': 'application/json', Cookie: aliceCookie },
      body: '{}'
    }),
    env
  });

  const creatorAsMemberRes = await onRequest({
    request: new Request(`https://example.test/api/rooms/${roomId}/join`, {
      method: 'POST',
      headers: { 'content-type': 'application/json', Cookie: aliceCookie },
      body: JSON.stringify({ password: 'roompass123' })
    }),
    env
  });
  assert.equal(creatorAsMemberRes.status, 200);
  assert.equal((await creatorAsMemberRes.json()).member.role, 'member');

  await onRequest({
    request: new Request(`https://example.test/api/rooms/${roomId}/leave`, {
      method: 'POST',
      headers: { 'content-type': 'application/json', Cookie: aliceCookie },
      body: '{}'
    }),
    env
  });

  const creatorAsAdminRes = await onRequest({
    request: new Request(`https://example.test/api/rooms/${roomId}/join`, {
      method: 'POST',
      headers: { 'content-type': 'application/json', Cookie: aliceCookie, 'X-Admin-Key': created.adminKey },
      body: JSON.stringify({ password: created.adminKey })
    }),
    env
  });
  assert.equal(creatorAsAdminRes.status, 200);
  assert.equal((await creatorAsAdminRes.json()).member.role, 'admin');
});


test('runtime: fixes 1,3,4,6,8,9,10 (blocked admin, mute bypass, password length, cross-browser account, duplicate room rename, retired usernames)', { skip: !DatabaseSync }, async () => {
  const DB = createTestDb();
  const env = { SESSION_SECRET: secret, DB };

  // Sign up Alice & create two rooms
  const aliceSignup = await onRequest({
    request: new Request('https://example.test/api/account/signup', {
      method: 'POST',
      headers: { 'content-type': 'application/json' },
      body: JSON.stringify({ username: 'AliceOne', email: 'alice1@example.com', password: 'password123', avatar: '🐺' })
    }),
    env
  });
  const aliceCookieA = cookieHeader(aliceSignup);

  const r1 = await (await onRequest({
    request: new Request('https://example.test/api/rooms', {
      method: 'POST',
      headers: { 'content-type': 'application/json', Cookie: aliceCookieA },
      body: JSON.stringify({ name: 'Alpha Room', password: 'roompass123', expiresMinutes: 60 })
    }),
    env
  })).json();

  const r2 = await (await onRequest({
    request: new Request('https://example.test/api/rooms', {
      method: 'POST',
      headers: { 'content-type': 'application/json', Cookie: aliceCookieA },
      body: JSON.stringify({ name: 'Beta Room', expiresMinutes: 60 })
    }),
    env
  })).json();

  // #9: Renaming Beta Room to Alpha Room must fail with 409
  const dupRenameRes = await onRequest({
    request: new Request(`https://example.test/api/rooms/${r2.room.id}/settings`, {
      method: 'PATCH',
      headers: { 'content-type': 'application/json', Cookie: aliceCookieA },
      body: JSON.stringify({ name: 'alpha room', expiresMinutes: 60 })
    }),
    env
  });
  assert.equal(dupRenameRes.status, 409);

  // #4: Updating password to < 8 chars must fail with 400
  const shortPassRes = await onRequest({
    request: new Request(`https://example.test/api/rooms/${r1.room.id}/password`, {
      method: 'PUT',
      headers: { 'content-type': 'application/json', Cookie: aliceCookieA },
      body: JSON.stringify({ password: '12345' })
    }),
    env
  });
  assert.equal(shortPassRes.status, 400);

  // Alice sends a message from Browser A
  await onRequest({
    request: new Request(`https://example.test/api/rooms/${r1.room.id}/messages`, {
      method: 'POST',
      headers: { 'content-type': 'application/json', Cookie: aliceCookieA },
      body: JSON.stringify({ text: 'Hello from Browser A', kind: 'text' })
    }),
    env
  });

  // #8 & #6: Alice logs in on Browser B and joins her own password room WITHOUT password -> ADMIN, no duplicate member, can edit Browser A's message
  const aliceLoginB = await onRequest({
    request: new Request('https://example.test/api/account/login', {
      method: 'POST',
      headers: { 'content-type': 'application/json' },
      body: JSON.stringify({ username: 'AliceOne', password: 'password123' })
    }),
    env
  });
  const aliceCookieB = cookieHeader(aliceLoginB);

  const joinBRes = await onRequest({
    request: new Request(`https://example.test/api/rooms/${r1.room.id}/join`, {
      method: 'POST',
      headers: { 'content-type': 'application/json', Cookie: aliceCookieB },
      body: JSON.stringify({})
    }),
    env
  });
  assert.equal(joinBRes.status, 200);
  assert.equal((await joinBRes.json()).member.role, 'admin');

  const roomStateB = await (await onRequest({
    request: new Request(`https://example.test/api/rooms/${r1.room.id}` , { headers: { Cookie: aliceCookieB } }),
    env
  })).json();
  assert.equal(roomStateB.members.length, 1, 'no duplicate member row for same account');
  const msgFromA = roomStateB.messages.find(m => m.text === 'Hello from Browser A');
  assert.ok(msgFromA?.isMine, 'message from Browser A is marked isMine on Browser B');

  const editFromB = await onRequest({
    request: new Request(`https://example.test/api/rooms/${r1.room.id}/messages/${msgFromA.id}`, {
      method: 'PATCH',
      headers: { 'content-type': 'application/json', Cookie: aliceCookieB },
      body: JSON.stringify({ text: 'Edited from Browser B' })
    }),
    env
  });
  assert.equal(editFromB.status, 200);

  // Guest Bob joins open room r2 with custom name "CustomBob", renames to "NewBob" -> old "CustomBob" stays retired (#10)
  const bobJoin = await onRequest({
    request: new Request(`https://example.test/api/rooms/${r2.room.id}/join`, {
      method: 'POST',
      headers: { 'content-type': 'application/json' },
      body: JSON.stringify({ anonymous: false, displayName: 'CustomBob' })
    }),
    env
  });
  assert.equal(bobJoin.status, 200);
  const bobCookie = cookieHeader(bobJoin);
  const bobId = bobJoin.headers.get('X-Husky-Visitor-Id');

  await onRequest({
    request: new Request(`https://example.test/api/rooms/${r2.room.id}/messages`, {
      method: 'POST',
      headers: { 'content-type': 'application/json', Cookie: bobCookie },
      body: JSON.stringify({ text: 'Bob msg', kind: 'text' })
    }),
    env
  });
  const r2State = await (await onRequest({
    request: new Request(`https://example.test/api/rooms/${r2.room.id}`, { headers: { Cookie: bobCookie } }),
    env
  })).json();
  const bobMsgId = r2State.messages.find(m => m.text === 'Bob msg').id;

  const bobRename = await onRequest({
    request: new Request(`https://example.test/api/rooms/${r2.room.id}/username`, {
      method: 'PATCH',
      headers: { 'content-type': 'application/json', Cookie: bobCookie },
      body: JSON.stringify({ displayName: 'NewBob' })
    }),
    env
  });
  assert.equal(bobRename.status, 200);

  // Guest Charlie cannot reuse retired "CustomBob"
  const charlieJoin = await onRequest({
    request: new Request(`https://example.test/api/rooms/${r2.room.id}/join`, {
      method: 'POST',
      headers: { 'content-type': 'application/json' },
      body: JSON.stringify({ anonymous: false, displayName: 'CustomBob' })
    }),
    env
  });
  assert.equal(charlieJoin.status, 409);

  // #3: Mute Bob -> edit, react, and rename must all be blocked with 403
  await onRequest({
    request: new Request(`https://example.test/api/rooms/${r2.room.id}/mute`, {
      method: 'POST',
      headers: { 'content-type': 'application/json', Cookie: aliceCookieA },
      body: JSON.stringify({ targetId: bobId })
    }),
    env
  });
  assert.equal((await onRequest({
    request: new Request(`https://example.test/api/rooms/${r2.room.id}/messages/${bobMsgId}`, {
      method: 'PATCH',
      headers: { 'content-type': 'application/json', Cookie: bobCookie },
      body: JSON.stringify({ text: 'Bypass!' })
    }),
    env
  })).status, 403);
  assert.equal((await onRequest({
    request: new Request(`https://example.test/api/rooms/${r2.room.id}/messages/${bobMsgId}/reactions`, {
      method: 'POST',
      headers: { 'content-type': 'application/json', Cookie: bobCookie },
      body: JSON.stringify({ emoji: '👍' })
    }),
    env
  })).status, 403);
  assert.equal((await onRequest({
    request: new Request(`https://example.test/api/rooms/${r2.room.id}/username`, {
      method: 'PATCH',
      headers: { 'content-type': 'application/json', Cookie: bobCookie },
      body: JSON.stringify({ displayName: 'MutedRename' })
    }),
    env
  })).status, 403);

  // #1: Promote Bob to admin, then block Bob -> Bob's admin key must be invalidated
  const promo = await (await onRequest({
    request: new Request(`https://example.test/api/rooms/${r2.room.id}/admins`, {
      method: 'POST',
      headers: { 'content-type': 'application/json', Cookie: aliceCookieA },
      body: JSON.stringify({ targetId: bobId })
    }),
    env
  })).json();
  await onRequest({
    request: new Request(`https://example.test/api/rooms/${r2.room.id}/block`, {
      method: 'POST',
      headers: { 'content-type': 'application/json', Cookie: aliceCookieA },
      body: JSON.stringify({ targetId: bobId })
    }),
    env
  });
  const blockedAdminAction = await onRequest({
    request: new Request(`https://example.test/api/rooms/${r2.room.id}/settings`, {
      method: 'PATCH',
      headers: { 'content-type': 'application/json', Cookie: bobCookie, 'X-Admin-Key': promo.adminKey },
      body: JSON.stringify({ name: 'Hijacked', expiresMinutes: 60 })
    }),
    env
  });
  assert.equal(blockedAdminAction.status, 403);
});


test('runtime: creator cannot be blocked/muted, open-room admin-key guessing is throttled, guest creator can delete via adminKey, mid-room login avoids collision', { skip: !DatabaseSync }, async () => {
  const DB = createTestDb();
  const env = { SESSION_SECRET: secret, DB };

  // Guest A creates an open room
  const createRes = await onRequest({
    request: new Request('https://example.test/api/rooms', {
      method: 'POST',
      headers: { 'content-type': 'application/json' },
      body: JSON.stringify({ name: 'OpenGuard', creatorName: 'GuestOwner', expiresMinutes: 60 })
    }),
    env
  });
  assert.equal(createRes.status, 201);
  const created = await createRes.json();
  const roomId = created.room.id;
  const ownerCookie = cookieHeader(createRes);
  const ownerId = createRes.headers.get('X-Husky-Visitor-Id');

  // Guest B joins and is promoted to admin
  const bobJoin = await onRequest({
    request: new Request(`https://example.test/api/rooms/${roomId}/join`, {
      method: 'POST',
      headers: { 'content-type': 'application/json' },
      body: JSON.stringify({ anonymous: false, displayName: 'BobMod' })
    }),
    env
  });
  const bobCookie = cookieHeader(bobJoin);
  const bobId = bobJoin.headers.get('X-Husky-Visitor-Id');

  const promo = await (await onRequest({
    request: new Request(`https://example.test/api/rooms/${roomId}/admins`, {
      method: 'POST',
      headers: { 'content-type': 'application/json', Cookie: ownerCookie, 'X-Admin-Key': created.adminKey },
      body: JSON.stringify({ targetId: bobId })
    }),
    env
  })).json();

  // #1: Promoted admin cannot block or mute the room creator
  assert.equal((await onRequest({
    request: new Request(`https://example.test/api/rooms/${roomId}/block`, {
      method: 'POST',
      headers: { 'content-type': 'application/json', Cookie: bobCookie, 'X-Admin-Key': promo.adminKey },
      body: JSON.stringify({ targetId: ownerId })
    }),
    env
  })).status, 403);
  assert.equal((await onRequest({
    request: new Request(`https://example.test/api/rooms/${roomId}/mute`, {
      method: 'POST',
      headers: { 'content-type': 'application/json', Cookie: bobCookie, 'X-Admin-Key': promo.adminKey },
      body: JSON.stringify({ targetId: ownerId })
    }),
    env
  })).status, 403);

  // #2: 5 wrong X-Admin-Key guesses on open room -> 6th returns 429
  for (let i = 0; i < 5; i++) {
    const res = await onRequest({
      request: new Request(`https://example.test/api/rooms/${roomId}/join`, {
        method: 'POST',
        headers: { 'content-type': 'application/json', 'CF-Connecting-IP': '1.2.3.4', 'X-Admin-Key': `WRONG${i}` },
        body: JSON.stringify({ anonymous: true })
      }),
      env
    });
    assert.equal(res.status, 403);
  }
  const throttled = await onRequest({
    request: new Request(`https://example.test/api/rooms/${roomId}/join`, {
      method: 'POST',
      headers: { 'content-type': 'application/json', 'CF-Connecting-IP': '1.2.3.4', 'X-Admin-Key': 'WRONG5' },
      body: JSON.stringify({ anonymous: true })
    }),
    env
  });
  assert.equal(throttled.status, 429);

  // #4: Sign up "GuestOwner" account, then a 3rd browser joins as GuestC and logs into GuestOwner -> keeps GuestC (no duplicate GuestOwner!)
  await onRequest({
    request: new Request('https://example.test/api/account/signup', {
      method: 'POST',
      headers: { 'content-type': 'application/json' },
      body: JSON.stringify({ username: 'GuestOwner', email: 'go@example.com', password: 'password123', avatar: '🐺' })
    }),
    env
  });
  const cJoin = await onRequest({
    request: new Request(`https://example.test/api/rooms/${roomId}/join`, {
      method: 'POST',
      headers: { 'content-type': 'application/json' },
      body: JSON.stringify({ anonymous: false, displayName: 'GuestC' })
    }),
    env
  });
  const cCookie = cookieHeader(cJoin);
  await onRequest({
    request: new Request('https://example.test/api/account/login', {
      method: 'POST',
      headers: { 'content-type': 'application/json', Cookie: cCookie },
      body: JSON.stringify({ username: 'GuestOwner', password: 'password123' })
    }),
    env
  });
  const stateC = await (await onRequest({
    request: new Request(`https://example.test/api/rooms/${roomId}`, { headers: { Cookie: cCookie } }),
    env
  })).json();
  assert.equal(stateC.member.displayName, 'GuestC', 'mid-room login does not duplicate existing member username');

  // #3: Guest creator joins from another browser using primary adminKey and can delete the room
  const ownerBJoin = await onRequest({
    request: new Request(`https://example.test/api/rooms/${roomId}/join`, {
      method: 'POST',
      headers: { 'content-type': 'application/json', 'X-Admin-Key': created.adminKey },
      body: JSON.stringify({ anonymous: false, displayName: 'OwnerBrowserB' })
    }),
    env
  });
  const ownerBCookie = cookieHeader(ownerBJoin);
  const delRes = await onRequest({
    request: new Request(`https://example.test/api/rooms/${roomId}`, {
      method: 'DELETE',
      headers: { Cookie: ownerBCookie, 'X-Admin-Key': created.adminKey }
    }),
    env
  });
  assert.equal(delRes.status, 200);
});

test('runtime: push registration requires membership, excludes sender, handles stale tokens and stops after leaving', { skip: !DatabaseSync }, async () => {
 const DB=createTestDb(), env={SESSION_SECRET:secret,DB};
 async function call(path,body,cookie='',method='POST'){
  return onRequest({request:new Request('https://example.test/api/'+path,{method,headers:{'content-type':'application/json',Cookie:cookie},body:JSON.stringify(body)}),env});
 }
 const created=await call('rooms',{name:'Push room',creatorName:'Host',expiresMinutes:60});
 const host=cookieHeader(created),room=(await created.json()).room.id;
 const joined=await call('rooms/'+room+'/join',{displayName:'Reader'});
 const reader=cookieHeader(joined);
 const token='test_push_token_12345678901234567890';
 assert.equal((await call('push',{roomId:room,token},reader)).status,503);
 env.FCM_SERVICE_ACCOUNT='configured-for-registration';
 assert.equal((await call('push',{roomId:room,token})).status,403);
 assert.equal((await call('push',{roomId:room,token},reader)).status,200);
 assert.equal((await call('push',{roomId:room,token:'host_push_token_12345678901234567890'},host)).status,200);
 const wait=[];
 const sent=await onRequest({request:new Request('https://example.test/api/rooms/'+room+'/messages',{method:'POST',headers:{'content-type':'application/json',Cookie:host},body:JSON.stringify({text:'Hello push'})}),env:{...env,FCM_SERVICE_ACCOUNT:''},waitUntil(task){wait.push(task)}});
 const message=(await sent.json()).message;
 assert.ok(message.id>0);assert.equal(message.isMine,true);assert.equal(message.text,'Hello push');
 const keys=await crypto.subtle.generateKey({name:'RSASSA-PKCS1-v1_5',modulusLength:2048,publicExponent:new Uint8Array([1,0,1]),hash:'SHA-256'},true,['sign','verify']);
 const raw=await crypto.subtle.exportKey('pkcs8',keys.privateKey);
 env.FCM_SERVICE_ACCOUNT=JSON.stringify({project_id:'test-project',client_email:'test@example.test',private_key:'-----BEGIN PRIVATE KEY-----\n'+Buffer.from(raw).toString('base64')+'\n-----END PRIVATE KEY-----'});
 const requests=[],original=globalThis.fetch;
 globalThis.fetch=async(url,options)=>{
  requests.push({url,body:options.body});
  if(String(url).includes('oauth2.googleapis.com'))return Response.json({access_token:'test-access'});
  return Response.json({error:{details:[{errorCode:'UNREGISTERED'}]}},{status:404});
 };
 try{
  await sendRoomPush(DB,env,room,message.id);
  const deliveries=requests.filter(r=>String(r.url).includes('messages:send'));
  assert.equal(deliveries.length,1,'sender must not get their own push');
  const payload=JSON.parse(deliveries[0].body).message;
  assert.equal(payload.token,token);assert.equal(payload.data.body,'Host: Hello push');
  assert.equal(payload.android.priority,'HIGH');
  assert.equal(await DB.prepare('SELECT 1 FROM push_subscriptions WHERE token=?').bind(token).first(),null,'remove invalid tokens');
  assert.equal((await call('push',{roomId:room,token},reader)).status,200);
  assert.equal((await call('rooms/'+room+'/leave',{},reader)).status,200);
  requests.length=0;await sendRoomPush(DB,env,room,message.id);
  assert.equal(requests.length,0,'departed member gets no push');
 }finally{globalThis.fetch=original;}
});

test('runtime: guest ownership survives the public room limit and private previews/session access stay private', {skip:!DatabaseSync}, async()=>{
 const DB=createTestDb(),env={SESSION_SECRET:secret,DB};
 async function call(path,body,cookie='',method=body===undefined?'GET':'POST'){
  return onRequest({request:new Request('https://example.test/api/'+path,{method,headers:{'content-type':'application/json',Cookie:cookie},...(body===undefined?{}:{body:JSON.stringify(body)})}),env});
 }
 const created=await call('rooms',{name:'Private room',creatorName:'Owner',password:'roompass123',expiresMinutes:60});
 const owner=cookieHeader(created),room=(await created.json()).room.id;
 for(let i=0;i<101;i++)await DB.prepare('INSERT INTO rooms(id,name,creator_name,creator_id,created_at,expires_at) VALUES(?,?,?,?,?,?)').bind('PUB'+String(i).padStart(3,'0'),'Public '+i,'Other','other',Date.now()+i+100,Date.now()+3600000).run();
 const mine=(await (await call('rooms',undefined,owner)).json()).rooms.find(r=>r.id===room);
 assert.equal((await call('rooms/'+room+'/join',{},owner)).status,200);
 const ownerState=await (await call('rooms/'+room,undefined,owner)).json();
 assert.equal(ownerState.member.role,'admin','resuming original signed admin session preserves role');
 assert.equal(mine.isYourRoom,true,'guest creator must see My rooms even when older than 100 public rooms');
 const outsider=(await (await call('rooms')).json()).rooms.find(r=>r.id===room);
 assert.equal(outsider,undefined,'private membership is not fabricated to force it into the public limit');
 const joined=await call('rooms/'+room+'/join',{password:'roompass123',displayName:'Reader'});
 const reader=cookieHeader(joined);
 assert.equal((await call('rooms/'+room+'/join',{},reader)).status,200,'existing member need not re-enter password');
 assert.equal((await call('rooms/'+room+'/username',{displayName:'NewReader'},reader,'PATCH')).status,200);
 assert.equal((await call('rooms/'+room+'/join',{},reader)).status,200,'renaming does not revoke password access');
 const sent=await call('rooms/'+room+'/messages',{text:'Secret text'},owner);
 await sent.json();
 await call('rooms/'+room+'/messages',{text:'My own reply'},reader);
 let row=(await (await call('rooms',undefined,reader)).json()).rooms.find(r=>r.id===room);
 assert.equal(row.isJoined,true);assert.equal(row.lastMessage.text,'Message received');assert.equal(row.lastMessage.displayName,'');
 row=(await (await call('rooms',undefined,reader)).json()).rooms.find(r=>r.id===room);
 await call('rooms/'+room+'/messages',{text:'Next private message'},owner);
 row=(await (await call('rooms',undefined,reader)).json()).rooms.find(r=>r.id===room);
 assert.equal((await call('rooms/'+room+'/leave',{},reader)).status,200);
 assert.equal((await call('rooms/'+room+'/join',{},reader)).status,403,'explicit leave revokes remembered password access');
});
test('runtime: all-room push keeps locked rooms subscribed and never transmits their message body', {skip:!DatabaseSync}, async()=>{
 const DB=createTestDb(),env={SESSION_SECRET:secret,DB};
 async function call(path,body,cookie=''){return onRequest({request:new Request('https://example.test/api/'+path,{method:'POST',headers:{'content-type':'application/json',Cookie:cookie},body:JSON.stringify(body)}),env});}
 const a=await call('rooms',{name:'Locked',creatorName:'Host',password:'roompass123',expiresMinutes:60}),host=cookieHeader(a),locked=(await a.json()).room.id;
 const b=await call('rooms',{name:'Open',creatorName:'Host',expiresMinutes:60},host),open=(await b.json()).room.id;
 const joined=await call('rooms/'+locked+'/join',{password:'roompass123',displayName:'Alice'}),reader=cookieHeader(joined);
 await call('rooms/'+open+'/join',{displayName:'Alice'},reader);
 const sent=await call('rooms/'+locked+'/messages',{text:'hello @Alice private content'},host),message=(await sent.json()).message;
 env.FCM_SERVICE_ACCOUNT='configured';
 const token='all_rooms_device_token_12345678901234567890';
 const registered=await call('push',{allRooms:true,token},reader);
 assert.equal(registered.status,200);assert.deepEqual(new Set((await registered.json()).rooms),new Set([locked,open]));
 const keys=await crypto.subtle.generateKey({name:'RSASSA-PKCS1-v1_5',modulusLength:2048,publicExponent:new Uint8Array([1,0,1]),hash:'SHA-256'},true,['sign','verify']);
 const raw=await crypto.subtle.exportKey('pkcs8',keys.privateKey);
 env.FCM_SERVICE_ACCOUNT=JSON.stringify({project_id:'test',client_email:'test@example.test',private_key:'-----BEGIN PRIVATE KEY-----\n'+Buffer.from(raw).toString('base64')+'\n-----END PRIVATE KEY-----'});
 const original=globalThis.fetch,requests=[];
 globalThis.fetch=async(url,options)=>{if(String(url).includes('oauth2.googleapis.com'))return Response.json({access_token:'test'});requests.push(JSON.parse(options.body));return Response.json({name:'accepted'});};
 try{
  await sendRoomPush(DB,env,locked,message.id);
  assert.equal(requests.length,1);const payload=requests[0].message.data;
  assert.equal(payload.locked,'1');assert.equal(payload.body,'Message received');assert.equal(payload.mentioned,'1');
  assert.ok(!JSON.stringify(payload).includes('private content'));
 }finally{globalThis.fetch=original;}
});
test('mention detection uses complete usernames',()=>{
 assert.equal(mentionsName('hello @Alice!','Alice'),true);
 assert.equal(mentionsName('@ALICE hello','Alice'),true);
 assert.equal(mentionsName('@Alicex hello','Alice'),false);
 assert.equal(mentionsName('contactfoo@alice','alice'),false);
 assert.equal(mentionsName('@Alice Fox!','Alice Fox'),true);
});

test('runtime: guest-created rooms attach to an authenticated account without transferring existing ownership', {skip:!DatabaseSync}, async()=>{
 const DB=createTestDb(),env={SESSION_SECRET:secret,DB};
 const call=(path,body,cookie='',method=body===undefined?'GET':'POST')=>onRequest({request:new Request('https://example.test/api/'+path,{method,headers:{'content-type':'application/json',Cookie:cookie},...(body===undefined?{}:{body:JSON.stringify(body)})}),env});
 const created=await call('rooms',{name:'Guest-owned',creatorName:'Guest',expiresMinutes:60}),guest=cookieHeader(created),id=(await created.json()).room.id;
 const signup=await call('account/signup',{username:'RoomOwner',email:'roomowner@example.test',password:'password123'},guest);assert.equal(signup.status,201);
 const login=await call('account/login',{username:'RoomOwner',password:'password123'}),otherDevice=cookieHeader(login);
 const rooms=(await (await call('rooms',undefined,otherDevice)).json()).rooms;
 assert.equal(rooms.find(r=>r.id===id).isYourRoom,true,'My rooms works across devices after guest signs in');
 const before=await DB.prepare('SELECT creator_account_id FROM rooms WHERE id=?').bind(id).first();
 await call('account/logout',{},guest);
 await call('account/signup',{username:'DifferentOwner',email:'different@example.test',password:'password123'},guest);
 const after=await DB.prepare('SELECT creator_account_id FROM rooms WHERE id=?').bind(id).first();
 assert.equal(after.creator_account_id,before.creator_account_id,'signing in as someone else must not transfer prior ownership');
});

test('runtime: multi-room push uses the existing schema and survives anchor expiry and deletion', {skip:!DatabaseSync}, async()=>{
 const DB=createTestDb(),env={SESSION_SECRET:secret,DB};
 const call=(path,body,cookie='',method=body===undefined?'GET':'POST')=>onRequest({request:new Request('https://example.test/api/'+path,{method,headers:{'content-type':'application/json',Cookie:cookie},...(body===undefined?{}:{body:JSON.stringify(body)})}),env});
 const a=await call('rooms',{name:'One',creatorName:'Host',expiresMinutes:60}),host=cookieHeader(a),one=(await a.json()).room.id;
 const b=await call('rooms',{name:'Two',creatorName:'Host',expiresMinutes:60},host),two=(await b.json()).room.id;
 const joined=await call('rooms/'+one+'/join',{displayName:'Reader'}),reader=cookieHeader(joined);
 await call('rooms/'+two+'/join',{displayName:'Reader'},reader);
 env.FCM_SERVICE_ACCOUNT='configured';const token='existing_table_device_token_12345678901234567890';
 assert.equal((await call('push',{allRooms:true,token},reader)).status,200);
 let row=await DB.prepare('SELECT room_id FROM push_subscriptions WHERE token=?').bind(token).first();
 const other=row.room_id===one?two:one;
 await DB.prepare('UPDATE rooms SET expires_at=? WHERE id=?').bind(Date.now()-1,row.room_id).run();
 assert.equal((await call('rooms',undefined,reader)).status,200);
 row=await DB.prepare('SELECT room_id FROM push_subscriptions WHERE token=?').bind(token).first();
 assert.equal(row.room_id,other,'move registration before expired anchor cascades');
 const third=await call('rooms',{name:'Three',creatorName:'Host',expiresMinutes:60},host),three=(await third.json()).room.id;
 await call('rooms/'+three+'/join',{displayName:'Reader'},reader);
 assert.equal((await call('push',{allRooms:true,token},reader)).status,200);
 row=await DB.prepare('SELECT room_id FROM push_subscriptions WHERE token=?').bind(token).first();
 const survivor=row.room_id===other?three:other;
 assert.equal((await call('rooms/'+row.room_id,undefined,host,'DELETE')).status,200);
 row=await DB.prepare('SELECT room_id FROM push_subscriptions WHERE token=?').bind(token).first();
 assert.equal(row.room_id,survivor,'move registration before deleting anchor');
 const extra=await DB.prepare("SELECT name FROM sqlite_master WHERE name IN ('room_read_receipts','device_room_push_subscriptions')").all();
 assert.deepEqual(extra.results,[],'no additional migration is needed');
});
