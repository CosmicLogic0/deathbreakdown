// A real network player: joins, dies, opens menus, changes settings, leaves; then the server restarts and it looks again.
const bp = require('bedrock-protocol'), { spawn } = require('child_process'), fs = require('fs');
const SRV = '/tmp/bds/old', PORT = 20132, W = (ms) => new Promise((r) => setTimeout(r, ms));
let srv, out = [];
const start = async () => { srv = spawn('./bedrock_server', { cwd: SRV, env: { ...process.env, LD_LIBRARY_PATH: '.', LD_PRELOAD: '/tmp/bds/shim/v6.so' } }); out = []; srv.stdout.on('data', (d) => { out.push(String(d)); fs.appendFileSync('/tmp/bp/server.log', d); }); for (let i = 0; i < 100 && !out.join('').includes('Server started'); i++) await W(200); };
const con = (s) => srv.stdin.write(s + '\n');
const stop = async () => { con('stop'); await new Promise((r) => { srv.on('exit', r); setTimeout(() => { srv.kill('SIGKILL'); r(); }, 12000); }); };
const forms = [], chat = [], bars = [];
let c, rid;
const join = async () => {
  c = bp.createClient({ host: '127.0.0.1', port: PORT, username: 'Dylbot', offline: true, version: '1.26.10', raknetBackend: 'jsp-raknet', skipPing: true, skinData: { ClientRandomId: 4242, DeviceId: '11111111-2222-3333-8444-555555555555', SelfSignedId: '66666666-7777-3888-9999-aaaaaaaaaaaa', PlayFabId: 'abcdef0123456789' } });
  c.on('error', (e) => console.log('CLIENT ERR', e.message)); c.on('kick', (r) => console.log('KICK', JSON.stringify(r).slice(0, 300)));
  c.on('modal_form_request', (p) => { const d = JSON.parse(p.data); if (!forms.raw) { forms.raw = 1; console.log('RAW', p.data.slice(0, 500)); } d.buttons = d.buttons?.length ? d.buttons : (d.elements ?? []).filter((e) => e.type === 'button'); forms.push({ id: p.form_id, ...d }); });
  c.on('text', (p) => chat.push(p.message ?? JSON.stringify(p).slice(0, 200)));
  c.on('set_title', (p) => { if (/action/.test(p.type)) bars.push(p.text); });
  c.on('start_game', (p) => { rid = p.runtime_entity_id; });
  c.on('respawn', (p) => { if (p.state === 0 || p.state === 1) { c.queue('respawn', { position: p.position, state: 2, runtime_entity_id: rid }); c.queue('player_action', { runtime_entity_id: rid, action: 'respawn', position: { x: 0, y: 0, z: 0 }, result_position: { x: 0, y: 0, z: 0 }, face: -1 }); } });
  await new Promise((r, j) => { c.on('spawn', r); setTimeout(() => j(new Error('no spawn: ' + c.status)), 25000); }); try { c.queue('serverbound_loading_screen', { type: 1 }); c.queue('serverbound_loading_screen', { type: 2 }); } catch (e) { console.log('ls', e.message); } await W(1500);
};
const cmd = (s) => c.queue('command_request', { command: '/' + s, origin: { type: 'player', uuid: '00000000-0000-0000-0000-000000000000', request_id: '', player_entity_id: 0n }, internal: false, version: 'latest' });
const plain = (s) => typeof s === 'string' ? s.replace(/§./g, '') : JSON.stringify(s);
const form = async (what) => { for (let i = 0; i < 40 && !forms.length; i++) await W(150); const f = forms.shift(); console.log(`\n[${what}]`, f ? plain(f.title) + '\n' + plain(f.content?.length && typeof f.content !== 'string' ? JSON.stringify(f.content.map((x) => [x.text, x.default])) : f.content) + '\nbuttons: ' + JSON.stringify((f.buttons ?? []).map((b) => b.text)) : 'NO FORM'); return f; };
const answer = (f, v) => c.queue('modal_form_response', { form_id: f.id, has_response_data: true, data: JSON.stringify(v) + '\n', has_cancel_reason: false });
const press = (f, t) => answer(f, f.buttons.findIndex((b) => b.text.startsWith(t)));
(async () => {
  fs.writeFileSync('/tmp/bp/server.log', '');
  await start(); await join(); console.log('joined');
  con('give Dylbot iron_sword'); con('give Dylbot dirt 5'); await W(4000); con('damage Dylbot 100 lava');
  await W(1500); if (!chat.some((x) => /Killed by/.test(x))) { console.log('damage refused, using kill'); con('kill Dylbot'); await W(1500); } let f = await form('opens by itself after respawn'); console.log('chat', JSON.stringify(chat.splice(0).map(plain)));
  if (!f) { cmd('db'); f = await form('db'); }
  press(f, 'What you lost'); f = await form('lost'); press(f, 'Back'); f = await form('back'); press(f, 'Settings'); f = await form('settings'); press(f, 'My settings'); f = await form('my settings');
  const v = f.content.map((x) => x.default); console.log('defaults', JSON.stringify(v), f.content.map((x) => x.type).join());
  v[0] = false; v[2] = false; v[3] = 20; v[4] = 1; v[8] = 2; v[9] = true; v[10] = 9; answer(f, v); await W(1200); console.log('chat', JSON.stringify(chat.splice(0).map(plain)));
  cmd('db settings'); f = await form('settings'); press(f, 'My settings'); f = await form('saved?'); console.log('now', JSON.stringify(f.content.map((x) => x.default))); answer(f, f.content.map((x) => x.default)); await W(500);
  con('damage Dylbot 100 void'); await W(3000); console.log('auto-open is off, forms waiting:', forms.length); c.disconnect?.() ?? c.close(); await W(1000);
  await stop(); console.log('\n=== server restarted'); await start(); await join();
  cmd('db history'); f = await form('history after restart'); press(f, 'Filter'); f = await form('filter'); press(f, 'Lava'); f = await form('only lava'); press(f, 'Lava'); f = await form('old recap'); answer(f, 4);
  await W(500); cmd('db stats'); f = await form('stats after restart'); answer(f, 1); await W(300);
  cmd('db settings'); f = await form('settings'); press(f, 'My settings'); f = await form('settings after restart'); console.log('now', JSON.stringify(f.content.map((x) => x.default))); answer(f, f.content.map((x) => x.default));
  await W(300); con('op Dylbot'); await W(700); cmd('db settings'); f = await form('operator'); press(f, 'World'); f = await form('world settings'); answer(f, [1, true, false]); await W(600);
  cmd('db history'); f = await form('history keeps 1'); press(f, 'Another'); f = await form('pick player'); press(f, 'Dylbot'); f = await form('picked'); answer(f, 4); await W(300);
  cmd('db settings'); f = await form('reset'); press(f, 'Reset'); await W(600); cmd('db settings'); f = await form('settings'); press(f, 'My settings'); f = await form('after reset'); console.log('now', JSON.stringify(f.content.map((x) => x.default)));
  console.log('chat', JSON.stringify(chat.map(plain)), 'bars', JSON.stringify(bars.slice(0, 2)));
  c.close(); await W(500); await stop(); console.log('END'); process.exit(0);
})().catch(async (e) => { console.log('ERR', e.stack); srv?.kill('SIGKILL'); process.exit(1); });
