// Relay multiplayer Kart Rush: node server.js  (port 8080, atau env PORT)
const { WebSocketServer } = require('ws');
const wss = new WebSocketServer({ port: process.env.PORT || 8080 });
const rooms = new Map();
let nextId = 1;

wss.on('connection', (ws) => {
  ws.id = nextId++; ws.room = null; ws.slot = 0; ws.state = { x: 0, z: 0, h: 0, p: -1, s: 0 };
  ws.on('message', (m) => {
    let d; try { d = JSON.parse(m); } catch { return; }
    if (d.t === 'join' && !ws.room) {
      const code = String(d.room || 'main').slice(0, 16);
      if (!rooms.has(code)) rooms.set(code, new Set());
      const r = rooms.get(code);
      if (r.size >= 8) { ws.send(JSON.stringify({ t: 'full' })); return; }
      const used = new Set([...r].map((w) => w.slot));
      let slot = 0; while (used.has(slot)) slot++;
      ws.slot = slot; ws.room = code; ws.name = String(d.name || 'Pemain').slice(0, 16);
      r.add(ws);
      ws.send(JSON.stringify({ t: 'welcome', id: ws.id, slot }));
    } else if (d.t === 'state' && ws.room) {
      ws.state = { x: +d.x || 0, z: +d.z || 0, h: +d.h || 0, p: +d.p || 0, s: +d.s || 0 };
    }
  });
  ws.on('close', () => {
    const r = rooms.get(ws.room);
    if (r) { r.delete(ws); if (!r.size) rooms.delete(ws.room); }
  });
});

setInterval(() => {
  for (const r of rooms.values()) {
    const list = [...r].map((w) => ({ id: w.id, n: w.name, ...w.state }));
    const msg = JSON.stringify({ t: 'players', list });
    for (const w of r) if (w.readyState === 1) w.send(msg);
  }
}, 66);
console.log('Kart Rush server jalan di port', process.env.PORT || 8080);
