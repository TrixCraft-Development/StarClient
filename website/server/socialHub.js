import crypto from 'node:crypto';

const WS_MAGIC_GUID = '258EAFA5-E914-47DA-95AB-C5AB0DC85B11';
const MAX_RELAY_CHUNK_B64 = 96 * 1024; // ~72 KB raw TCP chunk
const MAX_MESSAGE_BYTES = 256 * 1024;

function normalizeUuid(raw) {
  if (!raw || typeof raw !== 'string') return '';
  return raw.trim().toLowerCase();
}

function normalizeServerKey(raw) {
  if (!raw || typeof raw !== 'string') return 'Main Menu';
  const s = raw.trim().toLowerCase();
  if (!s) return 'Main Menu';
  return s.endsWith(':25565') ? s.slice(0, -6) : s;
}

function generateRoomCode() {
  const chars = 'ABCDEFGHJKLMNPQRSTUVWXYZ23456789';
  let suffix = '';
  const bytes = crypto.randomBytes(4);
  for (let i = 0; i < 4; i++) {
    suffix += chars[bytes[i] % chars.length];
  }
  return `STAR-${suffix}`;
}

function encodeWsFrame(opcode, payloadBuffer) {
  const len = payloadBuffer.length;
  let header;
  if (len < 126) {
    header = Buffer.allocUnsafe(2);
    header[0] = 0x80 | opcode;
    header[1] = len;
  } else if (len < 65536) {
    header = Buffer.allocUnsafe(4);
    header[0] = 0x80 | opcode;
    header[1] = 126;
    header.writeUInt16BE(len, 2);
  } else {
    header = Buffer.allocUnsafe(10);
    header[0] = 0x80 | opcode;
    header[1] = 127;
    header.writeBigUInt64BE(BigInt(len), 2);
  }
  return Buffer.concat([header, payloadBuffer]);
}

function sendJson(session, payload) {
  if (!session || session.closed || !session.socket.writable) return;
  try {
    const buf = Buffer.from(JSON.stringify(payload), 'utf8');
    session.socket.write(encodeWsFrame(0x1, buf));
  } catch {
    session.close();
  }
}

function isFriends(a, b) {
  if (!a || !b) return false;
  const aName = a.usernameLower;
  const bName = b.usernameLower;
  if (!aName || !bName) return false;
  return a.friends.has(bName) || b.friends.has(aName);
}

/**
 * Zero-dependency RFC 6455 WebSocket Social Hub + TCP World-Hosting Relay
 * mounted at {@code /ws/social} on the existing Star Client Node.js HTTP server.
 */
export function attachSocialHub(httpServer) {
  const sessionsByUuid = new Map();
  const sessionsByName = new Map();
  const hostedRooms = new Map(); // code -> { code, hostSession, worldName, mcVersion, friendsOnly, streams: Map<streamId, guestSession> }
  const activeStreams = new Map(); // streamId -> { code, hostSession, guestSession }

  function publicPresence(session) {
    const room = session.hostedRoomCode ? hostedRooms.get(session.hostedRoomCode) : null;
    return {
      online: true,
      uuid: session.uuid,
      username: session.username,
      serverKey: session.serverKey,
      worldName: session.worldName || '',
      hostedRoomCode: room ? room.code : '',
      hostedWorldName: room ? room.worldName : '',
      hostedMcVersion: room ? room.mcVersion : '',
      hostedFriendsOnly: room ? room.friendsOnly : true,
    };
  }

  function sendCosmeticsSnapshot(session) {
    if (!session.serverKey || session.serverKey === 'Main Menu' || session.serverKey === 'Singleplayer') {
      return;
    }
    const items = [];
    for (const other of sessionsByUuid.values()) {
      if (other === session || other.closed) continue;
      if (other.serverKey === session.serverKey && other.loadout) {
        items.push({
          uuid: other.uuid,
          username: other.username,
          loadout: other.loadout,
        });
      }
    }
    sendJson(session, { type: 'cosmetics_snapshot', items });
  }

  function broadcastToServer(serverKey, sender, payload) {
    if (!serverKey || serverKey === 'Main Menu' || serverKey === 'Singleplayer') return;
    for (const other of sessionsByUuid.values()) {
      if (other === sender || other.closed) continue;
      if (other.serverKey === serverKey) {
        sendJson(other, payload);
      }
    }
  }

  function broadcastToFriendsOnServer(sender, payload) {
    for (const other of sessionsByUuid.values()) {
      if (other === sender || other.closed) continue;
      if (other.serverKey === sender.serverKey && isFriends(sender, other)) {
        sendJson(other, payload);
      }
    }
  }

  function sendFriendsPresenceSnapshot(session) {
    const entries = [];
    for (const friendLower of session.friends) {
      const other = sessionsByName.get(friendLower);
      if (other && !other.closed) {
        entries.push(publicPresence(other));
      } else {
        entries.push({ online: false, username: friendLower });
      }
    }
    sendJson(session, { type: 'friends_presence', entries });
  }

  function notifyFriendsOf(session, online) {
    const msg = online
      ? { type: 'friend_presence_update', entry: publicPresence(session) }
      : { type: 'friend_presence_update', entry: { online: false, uuid: session.uuid, username: session.username } };
    for (const other of sessionsByUuid.values()) {
      if (other === session || other.closed) continue;
      if (isFriends(session, other)) {
        sendJson(other, msg);
      }
    }
  }

  function closeStream(streamId, notify = true) {
    const st = activeStreams.get(streamId);
    if (!st) return;
    activeStreams.delete(streamId);
    const room = hostedRooms.get(st.code);
    if (room) {
      room.streams.delete(streamId);
      sendJson(room.hostSession, { type: 'host_guest_count', count: room.streams.size });
    }
    if (notify) {
      if (st.hostSession && !st.hostSession.closed) {
        sendJson(st.hostSession, { type: 'relay_stream_close', streamId });
      }
      if (st.guestSession && !st.guestSession.closed) {
        sendJson(st.guestSession, { type: 'relay_stream_close', streamId });
      }
    }
  }

  function closeHostedRoom(session) {
    if (!session.hostedRoomCode) return;
    const code = session.hostedRoomCode;
    session.hostedRoomCode = null;
    const room = hostedRooms.get(code);
    if (!room) return;
    for (const streamId of [...room.streams.keys()]) {
      closeStream(streamId, true);
    }
    hostedRooms.delete(code);
    notifyFriendsOf(session, true);
  }

  function handleMessage(session, rawText) {
    let msg;
    try {
      msg = JSON.parse(rawText);
    } catch {
      return;
    }
    if (!msg || typeof msg.type !== 'string') return;

    switch (msg.type) {
      case 'hello': {
        const uuid = normalizeUuid(msg.uuid);
        const username = String(msg.username || '').trim().slice(0, 32);
        if (!uuid || !username) return;

        // Remove stale session with same UUID
        const prev = sessionsByUuid.get(uuid);
        if (prev && prev !== session) {
          prev.close();
        }

        session.uuid = uuid;
        session.username = username;
        session.usernameLower = username.toLowerCase();
        session.serverKey = normalizeServerKey(msg.serverKey);
        session.worldName = String(msg.worldName || '').trim().slice(0, 64);
        session.friends = new Set(
          Array.isArray(msg.friends)
            ? msg.friends.map((f) => String(f || '').trim().toLowerCase()).filter(Boolean)
            : []
        );
        session.loadout = msg.loadout && typeof msg.loadout === 'object' ? msg.loadout : null;

        sessionsByUuid.set(uuid, session);
        sessionsByName.set(session.usernameLower, session);

        sendJson(session, { type: 'hello_ack', uuid, username, onlineCount: sessionsByUuid.size });
        sendCosmeticsSnapshot(session);
        if (session.loadout) {
          broadcastToServer(session.serverKey, session, {
            type: 'cosmetics_update',
            uuid: session.uuid,
            username: session.username,
            loadout: session.loadout,
          });
        }
        sendFriendsPresenceSnapshot(session);
        notifyFriendsOf(session, true);
        break;
      }

      case 'presence_update': {
        if (!session.uuid) return;
        const oldServer = session.serverKey;
        const newServer = normalizeServerKey(msg.serverKey);
        session.serverKey = newServer;
        session.worldName = String(msg.worldName || '').trim().slice(0, 64);
        if (Array.isArray(msg.friends)) {
          session.friends = new Set(
            msg.friends.map((f) => String(f || '').trim().toLowerCase()).filter(Boolean)
          );
        }
        if (oldServer !== newServer) {
          broadcastToServer(oldServer, session, {
            type: 'cosmetics_remove',
            uuid: session.uuid,
            username: session.username,
          });
          sendCosmeticsSnapshot(session);
          if (session.loadout) {
            broadcastToServer(newServer, session, {
              type: 'cosmetics_update',
              uuid: session.uuid,
              username: session.username,
              loadout: session.loadout,
            });
          }
        }
        sendFriendsPresenceSnapshot(session);
        notifyFriendsOf(session, true);
        break;
      }

      case 'cosmetics_update': {
        if (!session.uuid || !msg.loadout || typeof msg.loadout !== 'object') return;
        session.loadout = msg.loadout;
        broadcastToServer(session.serverKey, session, {
          type: 'cosmetics_update',
          uuid: session.uuid,
          username: session.username,
          loadout: session.loadout,
        });
        break;
      }

      case 'emote': {
        if (!session.uuid) return;
        const emoteId = String(msg.emoteId || '').trim().slice(0, 48);
        const durationMs = Math.max(500, Math.min(15000, Number(msg.durationMs || 3000)));
        if (!emoteId) return;
        broadcastToServer(session.serverKey, session, {
          type: 'emote',
          uuid: session.uuid,
          username: session.username,
          emoteId,
          durationMs,
        });
        break;
      }

      case 'dm': {
        if (!session.uuid) return;
        const toLower = String(msg.toUsername || '').trim().toLowerCase();
        const text = String(msg.message || '').trim().slice(0, 320);
        if (!toLower || !text) return;
        const target = sessionsByName.get(toLower);
        const timestamp = Date.now();
        if (!target || target.closed) {
          sendJson(session, { type: 'dm_error', toUsername: msg.toUsername, error: 'Player is offline on Star Social Hub.' });
          return;
        }
        sendJson(target, {
          type: 'dm',
          fromUuid: session.uuid,
          fromUsername: session.username,
          toUsername: target.username,
          message: text,
          timestamp,
        });
        sendJson(session, {
          type: 'dm_sent',
          toUsername: target.username,
          message: text,
          timestamp,
        });
        break;
      }

      case 'ping_share': {
        if (!session.uuid) return;
        broadcastToFriendsOnServer(session, {
          type: 'ping_share',
          fromUsername: session.username,
          category: String(msg.category || 'LOCATION').slice(0, 24),
          label: String(msg.label || 'Ping').slice(0, 48),
          x: Number(msg.x || 0),
          y: Number(msg.y || 0),
          z: Number(msg.z || 0),
          color: Number(msg.color || 0xFF38BDF8),
          dimension: String(msg.dimension || ''),
          durationMs: Math.max(3000, Math.min(60000, Number(msg.durationMs || 15000))),
        });
        break;
      }

      case 'waypoint_share': {
        if (!session.uuid) return;
        broadcastToFriendsOnServer(session, {
          type: 'waypoint_share',
          fromUsername: session.username,
          name: String(msg.name || 'Shared Waypoint').slice(0, 48),
          x: Math.round(Number(msg.x || 0)),
          y: Math.round(Number(msg.y || 0)),
          z: Math.round(Number(msg.z || 0)),
          dimension: String(msg.dimension || ''),
          color: Number(msg.color || 0xFF38BDF8),
        });
        break;
      }

      case 'host_open': {
        if (!session.uuid) return;
        closeHostedRoom(session);
        let code = generateRoomCode();
        while (hostedRooms.has(code)) {
          code = generateRoomCode();
        }
        const room = {
          code,
          hostSession: session,
          worldName: String(msg.worldName || 'Singleplayer World').slice(0, 64),
          mcVersion: String(msg.mcVersion || '26.2').slice(0, 16),
          friendsOnly: msg.friendsOnly !== false,
          streams: new Map(),
        };
        hostedRooms.set(code, room);
        session.hostedRoomCode = code;
        sendJson(session, {
          type: 'host_opened',
          code,
          worldName: room.worldName,
          friendsOnly: room.friendsOnly,
        });
        notifyFriendsOf(session, true);
        break;
      }

      case 'host_close': {
        closeHostedRoom(session);
        sendJson(session, { type: 'host_closed' });
        break;
      }

      case 'relay_join': {
        if (!session.uuid) return;
        const code = String(msg.code || '').trim().toUpperCase();
        const room = hostedRooms.get(code);
        if (!room || room.hostSession.closed) {
          sendJson(session, { type: 'relay_join_error', code, error: 'Hosted world not found or offline.' });
          return;
        }
        if (room.hostSession === session) {
          sendJson(session, { type: 'relay_join_error', code, error: 'You cannot join your own hosted world.' });
          return;
        }
        if (room.friendsOnly && !isFriends(room.hostSession, session)) {
          sendJson(session, { type: 'relay_join_error', code, error: 'This world is friends-only.' });
          return;
        }
        const streamId = crypto.randomBytes(6).toString('hex');
        room.streams.set(streamId, session);
        activeStreams.set(streamId, { code, hostSession: room.hostSession, guestSession: session });
        sendJson(room.hostSession, {
          type: 'relay_stream_open',
          streamId,
          guestUsername: session.username,
        });
        sendJson(room.hostSession, { type: 'host_guest_count', count: room.streams.size });
        sendJson(session, {
          type: 'relay_join_ok',
          streamId,
          code,
          hostUsername: room.hostSession.username,
          worldName: room.worldName,
        });
        break;
      }

      case 'relay_data': {
        const streamId = String(msg.streamId || '');
        const data = typeof msg.data === 'string' ? msg.data : '';
        if (!streamId || !data || data.length > MAX_RELAY_CHUNK_B64) return;
        const st = activeStreams.get(streamId);
        if (!st) return;
        const target = session === st.hostSession ? st.guestSession : (session === st.guestSession ? st.hostSession : null);
        if (target && !target.closed) {
          sendJson(target, { type: 'relay_data', streamId, data });
        }
        break;
      }

      case 'relay_stream_close': {
        const streamId = String(msg.streamId || '');
        if (!streamId) return;
        const st = activeStreams.get(streamId);
        if (!st) return;
        if (session === st.hostSession || session === st.guestSession) {
          closeStream(streamId, true);
        }
        break;
      }

      default:
        break;
    }
  }

  function cleanupSession(session) {
    if (session.closed) return;
    session.closed = true;
    closeHostedRoom(session);
    for (const [streamId, st] of [...activeStreams.entries()]) {
      if (st.hostSession === session || st.guestSession === session) {
        closeStream(streamId, true);
      }
    }
    if (session.uuid && sessionsByUuid.get(session.uuid) === session) {
      sessionsByUuid.delete(session.uuid);
    }
    if (session.usernameLower && sessionsByName.get(session.usernameLower) === session) {
      sessionsByName.delete(session.usernameLower);
    }
    if (session.serverKey) {
      broadcastToServer(session.serverKey, session, {
        type: 'cosmetics_remove',
        uuid: session.uuid,
        username: session.username,
      });
    }
    if (session.uuid) {
      notifyFriendsOf(session, false);
    }
    try {
      session.socket.destroy();
    } catch {
      // ignore
    }
  }

  httpServer.on('upgrade', (req, socket) => {
    const reqPath = (req.url || '').split('?')[0];
    if (reqPath !== '/ws/social') {
      socket.destroy();
      return;
    }
    const key = req.headers['sec-websocket-key'];
    if (!key || typeof key !== 'string') {
      socket.destroy();
      return;
    }
    const accept = crypto.createHash('sha1').update(key + WS_MAGIC_GUID).digest('base64');
    socket.write(
      'HTTP/1.1 101 Switching Protocols\r\n' +
        'Upgrade: websocket\r\n' +
        'Connection: Upgrade\r\n' +
        `Sec-WebSocket-Accept: ${accept}\r\n\r\n`
    );
    socket.setNoDelay(true);

    const session = {
      socket,
      closed: false,
      uuid: '',
      username: '',
      usernameLower: '',
      serverKey: 'Main Menu',
      worldName: '',
      friends: new Set(),
      loadout: null,
      hostedRoomCode: null,
      close: () => cleanupSession(session),
    };

    let buffer = Buffer.alloc(0);
    let fragOpcode = 0;
    let fragChunks = [];

    socket.on('data', (chunk) => {
      if (session.closed) return;
      buffer = Buffer.concat([buffer, chunk]);
      while (buffer.length >= 2) {
        const b0 = buffer[0];
        const b1 = buffer[1];
        const fin = (b0 & 0x80) !== 0;
        const opcode = b0 & 0x0F;
        const masked = (b1 & 0x80) !== 0;
        let payloadLen = b1 & 0x7F;
        let offset = 2;

        if (payloadLen === 126) {
          if (buffer.length < 4) break;
          payloadLen = buffer.readUInt16BE(2);
          offset = 4;
        } else if (payloadLen === 127) {
          if (buffer.length < 10) break;
          const bigLen = buffer.readBigUInt64BE(2);
          if (bigLen > BigInt(MAX_MESSAGE_BYTES)) {
            cleanupSession(session);
            return;
          }
          payloadLen = Number(bigLen);
          offset = 10;
        }

        if (payloadLen > MAX_MESSAGE_BYTES) {
          cleanupSession(session);
          return;
        }

        const maskLen = masked ? 4 : 0;
        const frameTotal = offset + maskLen + payloadLen;
        if (buffer.length < frameTotal) break;

        let payload = buffer.subarray(offset + maskLen, frameTotal);
        if (masked) {
          const maskKey = buffer.subarray(offset, offset + 4);
          const unmasked = Buffer.allocUnsafe(payloadLen);
          for (let i = 0; i < payloadLen; i++) {
            unmasked[i] = payload[i] ^ maskKey[i & 3];
          }
          payload = unmasked;
        }
        buffer = buffer.subarray(frameTotal);

        if (opcode === 0x8) {
          // Close
          cleanupSession(session);
          return;
        } else if (opcode === 0x9) {
          // Ping -> Pong
          try {
            socket.write(encodeWsFrame(0xA, payload));
          } catch {
            cleanupSession(session);
            return;
          }
        } else if (opcode === 0xA) {
          // Pong (ignore)
        } else if (opcode === 0x0) {
          fragChunks.push(payload);
          if (fin) {
            if (fragOpcode === 0x1) {
              handleMessage(session, Buffer.concat(fragChunks).toString('utf8'));
            }
            fragChunks = [];
            fragOpcode = 0;
          }
        } else if (opcode === 0x1) {
          if (fin) {
            handleMessage(session, payload.toString('utf8'));
          } else {
            fragOpcode = 0x1;
            fragChunks = [payload];
          }
        }
      }
    });

    socket.on('close', () => cleanupSession(session));
    socket.on('error', () => cleanupSession(session));
  });

  // Periodic keepalive ping every 25s
  const pingInterval = setInterval(() => {
    for (const session of sessionsByUuid.values()) {
      if (!session.closed && session.socket.writable) {
        try {
          session.socket.write(encodeWsFrame(0x9, Buffer.alloc(0)));
        } catch {
          cleanupSession(session);
        }
      }
    }
  }, 25000);
  if (pingInterval.unref) pingInterval.unref();

  return {
    getStats() {
      return {
        onlinePlayers: sessionsByUuid.size,
        activeRooms: hostedRooms.size,
        activeRelayStreams: activeStreams.size,
      };
    },
  };
}
