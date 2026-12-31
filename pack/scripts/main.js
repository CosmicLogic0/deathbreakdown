// Death Breakdown for Bedrock: watches the hits players take and shows them what happened when they die.
import {
  CommandPermissionLevel, CustomCommandParamType, CustomCommandStatus, EntityDamageCause, EquipmentSlot, Player,
  PlayerPermissionLevel, system, world,
} from "@minecraft/server";
import { ActionFormData, FormCancelationReason, FormRejectError, ModalFormData } from "@minecraft/server-ui";
import * as core from "./core.js";

const P = "deathbreakdown:";
const KEEP_MS = 60_000, DESPAWN_TICKS = 6000;
const ACTIONS = ["recap", "history", "items", "stats", "settings", "help"];
const PARTICLES = "minecraft:endrod";

/** What is remembered about each player while they are online. */
class Session {
  hits = [];
  /** The hit that is happening right now (between the game's "will be hurt" and "was hurt"). */
  pending = undefined;
  /** What they carried just before the last hit that could kill. */
  carried = undefined;
  deaths = 0;
  /** The newest death since they joined: the marker, the action bar and the item countdown use it. */
  spot = undefined;
  /** Health before the next hit; during a hit the game shows it with the damage already taken off. */
  health = undefined;
  openAfterRespawn = false;
}
const sessions = new Map();
function session(player) {
  let s = sessions.get(player.id);
  if (!s) sessions.set(player.id, (s = new Session()));
  return s;
}

/** A problem in one place must never stop the rest; it is written to the content log once. */
const reported = new Set();
function guard(where, fn) {
  try { return fn(); } catch (e) {
    if (!reported.has(where)) { reported.add(where); console.warn(`[Death Breakdown] ${where}: ${e}`); }
    return undefined;
  }
}

// ---------------------------------------------------------------------------------------------------- saved things

function get(holder, key) { const v = holder.getDynamicProperty(P + key); return typeof v === "string" ? v : undefined; }
let ownerCache;
function owner() { return (ownerCache ??= core.readSettings(get(world, "owner"), core.OWNER_DEFAULTS)); }
const settingsCache = new Map();
function settings(player) {
  let s = settingsCache.get(player.id);
  if (!s) settingsCache.set(player.id, (s = core.readSettings(get(player, "settings"), core.DEFAULTS)));
  return s;
}
function saveSettings(player, s) {
  settingsCache.set(player.id, s);
  player.setDynamicProperty(P + "settings", JSON.stringify(s));
}
/** Newest first. */
function history(player) {
  const out = [];
  for (let i = 0; i < core.HISTORY_MAX; i++) {
    const r = core.unpackRecap(get(player, `recap${i}`));
    if (r) out.push(r);
  }
  return out.slice(0, owner().history);
}
function remember(player, recap) {
  const keep = owner().history;
  for (let i = core.HISTORY_MAX - 1; i > 0; i--) {
    const old = i < keep ? get(player, `recap${i - 1}`) : undefined;
    if (old !== undefined || get(player, `recap${i}`) !== undefined) player.setDynamicProperty(P + `recap${i}`, old);
  }
  player.setDynamicProperty(P + "recap0", core.packRecap(recap));
}

// ---------------------------------------------------------------------------------------------------- reading the game

function enchantsOf(item) {
  const list = item.getComponent("minecraft:enchantable")?.getEnchantments() ?? [];
  return list.map((e) => [e.type.id.replace("minecraft:", ""), e.level]);
}
function readItem(item, deep = true) {
  const d = item.getComponent("minecraft:durability");
  const out = { name: core.clean(item.nameTag) || core.pretty(item.typeId), count: item.amount, enchants: enchantsOf(item) };
  if (d) { out.max = d.maxDurability; out.damage = d.damage; }
  if (deep) {
    const box = guard("reading a container item", () => item.getComponent("minecraft:inventory")?.container);
    if (box) {
      const inside = [];
      for (let i = 0; i < box.size; i++) { const it = box.getItem(i); if (it) inside.push(readItem(it, false)); }
      if (inside.length) out.inside = core.mergeItems(inside);
    }
  }
  if (out.enchants.some(([id]) => id === "vanishing" || id === "vanishing_curse")) out.gone = true;
  return out;
}
const WORN = [EquipmentSlot.Head, EquipmentSlot.Chest, EquipmentSlot.Legs, EquipmentSlot.Feet];
function readCarried(player) {
  const eq = player.getComponent("minecraft:equippable"), gear = [], drops = [];
  for (const slot of [...WORN, EquipmentSlot.Mainhand, EquipmentSlot.Offhand]) {
    const it = eq?.getEquipment(slot);
    if (!it) continue;
    const item = readItem(it);
    gear.push({ ...item, inside: undefined, worn: WORN.includes(slot) });
    if (slot !== EquipmentSlot.Mainhand) drops.push(item); // the main hand is part of the inventory below
  }
  const inv = player.getComponent("minecraft:inventory")?.container;
  for (let i = 0; inv && i < inv.size; i++) { const it = inv.getItem(i); if (it) drops.push(readItem(it)); }
  return { gear, drops: core.mergeItems(drops), level: player.level, tick: system.currentTick };
}

const BLOCK_HITS = new Set([EntityDamageCause.entityAttack, EntityDamageCause.maceSmash]);
function nameOf(entity) {
  if (entity instanceof Player) return core.clean(entity.name);
  const tag = guard("reading a name tag", () => core.clean(entity.nameTag));
  return tag || core.pretty(entity.typeId) || "Something";
}
function describe(source, victim) {
  const cause = String(source.cause), by = source.damagingEntity, shot = source.damagingProjectile;
  let name = core.label(cause), weapon = "";
  if (by) {
    name = by.id === victim.id ? "Yourself" : nameOf(by);
    if (BLOCK_HITS.has(source.cause)) {
      const held = guard("reading a weapon", () => by.getComponent("minecraft:equippable")?.getEquipment(EquipmentSlot.Mainhand));
      if (held) weapon = core.clean(held.nameTag) || core.pretty(held.typeId);
    }
  }
  if (shot) {
    const s = core.pretty(shot.typeId);
    if (by) weapon = s; else name = s;
  }
  return { cause, source: name, weapon };
}

/** Everyone online; simulated players of other packs can show up as holes in the list. */
function players() { return world.getAllPlayers().filter((p) => p?.isValid); }
function health(player) { return player.getComponent("minecraft:health")?.currentValue ?? 0; }

// ---------------------------------------------------------------------------------------------------- hits and deaths

world.beforeEvents.entityHurt.subscribe((ev) => {
  const p = ev.hurtEntity;
  if (!(p instanceof Player)) return;
  guard("before a hit", () => {
    const s = session(p), eq = p.getComponent("minecraft:equippable"), after = health(p);
    const enchants = WORN.flatMap((slot) => { const it = eq?.getEquipment(slot); return it ? enchantsOf(it) : []; });
    const hit = describe(ev.damageSource, p);
    const parts = core.split(ev.damage, hit.cause, {
      armor: eq?.totalArmor ?? 0, toughness: eq?.totalToughness ?? 0, helmet: !!eq?.getEquipment(EquipmentSlot.Head),
      points: core.protectionPoints(enchants, hit.cause), resistance: (p.getEffect("resistance")?.amplifier ?? -1) + 1,
    });
    s.pending = { ...hit, ...parts, reached: ev.damage, tick: system.currentTick };
    // Items drop before the game says somebody died, so remember them when it gets close.
    if (after <= 4) s.carried = readCarried(p);
  });
});

world.afterEvents.entityHurt.subscribe((ev) => {
  const p = ev.hurtEntity;
  if (!(p instanceof Player)) return;
  guard("after a hit", () => {
    const s = session(p), now = Date.now(), left = Math.max(0, health(p)), cause = String(ev.damageSource.cause);
    const seen = s.pending?.cause === cause && system.currentTick - s.pending.tick <= 1 ? s.pending
      : { ...describe(ev.damageSource, p), raw: ev.damage, armor: 0, enchants: 0, other: 0, reached: ev.damage };
    s.pending = undefined;
    // What the hit did but the health didn't feel was taken by absorption hearts. (A deadly hit can't be split like that.)
    const lost = left > 0 && s.health !== undefined ? s.health - left : ev.damage;
    const absorbed = ev.damage - lost > 0.05 ? Math.min(ev.damage, ev.damage - lost) : 0;
    s.health = left;
    // Another add-on may have changed the damage in between.
    const more = Math.max(0, ev.damage - seen.reached), less = Math.max(0, seen.reached - ev.damage);
    s.hits = s.hits.filter((h) => now - h.time <= KEEP_MS).slice(-99);
    s.hits.push({
      time: now, cause, source: seen.source, weapon: seen.weapon, raw: seen.raw + more, armor: seen.armor, enchants: seen.enchants,
      other: seen.other + less + absorbed, dealt: ev.damage - absorbed, left,
    });
  });
}, { entityTypes: ["minecraft:player"] });

world.afterEvents.entityDie.subscribe((ev) => {
  const p = ev.deadEntity;
  if (p instanceof Player) guard("a death", () => onDeath(p, ev.damageSource));
}, { entityTypes: ["minecraft:player"] });

const round = (n) => Math.round(n * 100) / 100;
function onDeath(p, source) {
  const s = session(p), set = settings(p), now = Date.now(), pos = p.location;
  const hits = s.hits.filter((h) => now - h.time <= set.window * 1000).map(({ time, ...h }) => ({
    ...h, ago: now - time, raw: round(h.raw), armor: round(h.armor), enchants: round(h.enchants), other: round(h.other),
    dealt: round(h.dealt), left: round(h.left),
  }));
  // Some deaths come without a hit (like /kill): the death itself says what it was.
  if (!hits.length || hits[hits.length - 1].left > 0) {
    hits.push({ ...describe(source, p), ago: 0, raw: 0, armor: 0, enchants: 0, other: 0, dealt: 0, left: 0 });
  }
  hits[hits.length - 1].left = 0;
  const live = guard("reading the inventory", () => readCarried(p));
  const fresh = s.carried && system.currentTick - s.carried.tick <= 2 ? s.carried : undefined;
  const had = fresh ?? live ?? { gear: [], drops: [], level: 0 };
  const kept = world.gameRules.keepInventory;
  s.hits = []; s.carried = undefined; s.pending = undefined; s.deaths++;
  const stats = core.readStats(get(p, "stats"));
  const recap = {
    at: now, hits, gear: had.gear, drops: kept ? [] : had.drops, kept, level: had.level,
    x: Math.floor(pos.x), y: Math.floor(pos.y), z: Math.floor(pos.z), dim: p.dimension.id,
    number: 0, session: s.deaths, killerDeaths: 0,
  };
  recap.killerDeaths = core.addDeath(stats, core.killer(recap));
  recap.number = stats.total;
  s.spot = {
    recap, tick: system.currentTick, reached: false, warned: false,
    items: recap.drops.some((d) => !d.gone), pos: { x: pos.x, y: pos.y, z: pos.z },
  };
  s.openAfterRespawn = set.autoOpen;
  p.setDynamicProperty(P + "stats", JSON.stringify(stats));
  remember(p, recap);
  if (set.chat) {
    p.sendMessage(core.summary(recap, set));
    const t = set.tip ? core.tip(recap, set.hearts) : "";
    if (t) p.sendMessage(`${core.PALETTES[set.palette].tip}${t}§r`);
    p.sendMessage(`${core.PALETTES[set.palette].muted}Type /db for the full recap.§r`);
  }
}

world.afterEvents.playerSpawn.subscribe(({ player, initialSpawn }) => {
  if (!player) return;
  const s = session(player);
  if (initialSpawn || !s.openAfterRespawn || !s.spot) return;
  s.openAfterRespawn = false;
  const recap = s.spot.recap;
  system.runTimeout(() => { if (player.isValid) run(player, () => showRecap(player, recap, player)); }, 10);
});

world.afterEvents.playerLeave.subscribe(({ playerId }) => { sessions.delete(playerId); settingsCache.delete(playerId); });

system.runInterval(() => {
  for (const p of players()) guard("reading health", () => { session(p).health = health(p); });
}, 1);

// ---------------------------------------------------------------------------------------------------- death marker, action bar

system.runInterval(() => {
  for (const p of players()) {
    const s = sessions.get(p.id), spot = s?.spot;
    if (spot) guard("the death marker", () => follow(p, spot));
  }
}, 10);

function follow(p, spot) {
  const set = settings(p), own = owner(), age = system.currentTick - spot.tick;
  if (health(p) <= 0) return;
  const same = p.dimension.id === spot.recap.dim;
  const dx = spot.pos.x - p.location.x, dy = spot.pos.y - p.location.y, dz = spot.pos.z - p.location.z;
  const far = Math.sqrt(dx * dx + dy * dy + dz * dz);
  if (same && far < 3 && age > 40) spot.reached = true;
  if (spot.reached) return;
  const left = DESPAWN_TICKS - age;
  if (set.itemsWarning && spot.items && !spot.warned && left <= 1200 && left > 0) {
    spot.warned = true;
    p.sendMessage(`${core.PALETTES[set.palette].tip}The items you dropped have about a minute left.§r`);
  }
  if (age > set.markerMinutes * 1200) return;
  if (set.hud && own.allowHud) {
    const where = same ? `${Math.round(far)} ${Math.round(far) === 1 ? "block" : "blocks"} ${core.arrow(dx, dz, p.getRotation().y)}` : `in ${core.pretty(spot.recap.dim)}`;
    const items = spot.items && left > 0 ? `  Items: about ${core.clock(left / 20)}` : "";
    p.onScreenDisplay.setActionBar(`${core.PALETTES[set.palette].title}${core.killer(spot.recap)}§r  ${where}${items}`);
  }
  if (set.marker !== "off" && own.allowMarker && same && far <= 64) mark(p, spot.pos, set.marker === "beam");
}
/** Only this player sees these. */
function mark(p, pos, beam) {
  const at = (x, y, z) => guard("marker particles", () => p.spawnParticle(PARTICLES, { x: pos.x + x, y: pos.y + y, z: pos.z + z }));
  for (let i = 0; i < 8; i++) at(Math.cos(i * Math.PI / 4), 0.2, Math.sin(i * Math.PI / 4));
  for (let y = 1; y <= (beam ? 24 : 3); y++) at(0, y, 0);
}

// ---------------------------------------------------------------------------------------------------- menus

/** Runs a menu and reports what goes wrong in it. */
function run(player, fn) {
  Promise.resolve().then(fn).catch((e) => {
    // Leaving with a menu open is normal.
    if (player.isValid && !(e instanceof FormRejectError)) console.warn(`[Death Breakdown] menu: ${e}`);
  });
}
/** Chat or another menu may still be open, so try for a few seconds. */
async function show(form, player) {
  for (let i = 0; i < 20; i++) {
    const r = await form.show(player);
    if (r.cancelationReason !== FormCancelationReason.UserBusy) return r;
    await system.waitTicks(10);
    if (!player.isValid) break;
  }
  return undefined;
}
/**
 * A menu with buttons; each button is [text, what it does].
 * @param {any[]} buttons
 */
async function menu(viewer, title, body, buttons) {
  const f = new ActionFormData().title(title).body(body);
  for (const [text] of buttons) f.button(text);
  const r = await show(f, viewer);
  if (r?.selection !== undefined) await buttons[r.selection]?.[1]();
}
const close = ["Close", () => {}];
function isOwner(p) { return p.playerPermissionLevel === PlayerPermissionLevel.Operator || p.commandPermissionLevel >= CommandPermissionLevel.GameDirectors; }

async function showRecap(viewer, recap, whose) {
  if (settings(viewer).sound) guard("the sound", () => viewer.playSound("item.book.page_turn"));
  const title = whose.id === viewer.id ? "Death Breakdown" : `Death Breakdown: ${core.clean(whose.name, 20)}`;
  const back = () => showRecap(viewer, recap, whose);
  /** @type {any[]} */
  const buttons = [
    ["What you lost", () => menu(viewer, "What you lost", core.dropsText(recap, settings(viewer)), [["Back", back], close])],
    ["Last deaths", () => showHistory(viewer, whose)],
  ];
  if (whose.id === viewer.id) buttons.push(["Death stats", () => showStats(viewer)], ["Settings", () => showSettings(viewer)]);
  await menu(viewer, title, core.recapText(recap, settings(viewer)), [...buttons, close]);
}
async function showLast(viewer, whose = viewer) {
  const last = history(whose)[0];
  if (last) return showRecap(viewer, last, whose);
  /** @type {any[]} */
  const others = isOwner(viewer) ? [["Another player", () => pickPlayer(viewer)]] : [];
  return menu(viewer, "Death Breakdown", whose.id === viewer.id ? "You haven't died yet. Your recap shows up here when you do." : "No deaths saved for this player.",
    [["Settings", () => showSettings(viewer)], ...others, close]);
}
async function showHistory(viewer, whose = viewer, filter = "") {
  const all = history(whose), now = Date.now();
  const list = filter ? all.filter((r) => core.killer(r) === filter) : all;
  /** @type {any[]} */
  const buttons = list.map((r) => [`${core.killer(r)}\n${core.ago(now - r.at)}, ${r.hits.length} ${r.hits.length === 1 ? "hit" : "hits"}`, () => showRecap(viewer, r, whose)]);
  const kinds = [...new Set(all.map(core.killer))];
  if (filter) buttons.push(["Show all", () => showHistory(viewer, whose)]);
  else if (kinds.length > 1) buttons.push(["Filter by cause", () => menu(viewer, "Filter by cause", "", [...kinds.map((k) => [k, () => showHistory(viewer, whose, k)]), close])]);
  if (isOwner(viewer)) buttons.push(["Another player", () => pickPlayer(viewer)]);
  await menu(viewer, "Last deaths", all.length ? (filter ? `Only deaths by ${filter}.` : "Newest first.") : "No deaths yet.", [...buttons, close]);
}
async function pickPlayer(viewer) {
  if (!isOwner(viewer)) return;
  await menu(viewer, "Another player", "Whose last death do you want to see?",
    [...players().map((p) => [core.clean(p.name), () => { if (p.isValid) return showLast(viewer, p); }]), close]);
}
async function showStats(viewer) {
  await menu(viewer, "Death stats", core.statsText(core.readStats(get(viewer, "stats")), session(viewer).deaths), [["Back", () => showLast(viewer)], close]);
}

const MARKERS = ["off", "particles", "beam"];
async function showSettings(viewer) {
  /** @type {any[]} */
  const buttons = [["My settings", () => editSettings(viewer)], ["Reset to defaults", () => {
    saveSettings(viewer, { ...core.DEFAULTS });
    viewer.sendMessage("Death Breakdown: your settings are back to the defaults.");
  }]];
  if (isOwner(viewer)) buttons.push(["World settings", () => editOwner(viewer)]);
  await menu(viewer, "Settings", "Your own settings only change what you see.", [...buttons, close]);
}
async function editSettings(viewer) {
  const s = settings(viewer), own = owner(), palettes = Object.keys(core.PALETTES);
  /** @type {any[]} */
  const fields = [];
  const f = new ModalFormData().title("My settings").submitButton("Save");
  const toggle = (key, text) => { f.toggle(text, { defaultValue: s[key] }); fields.push([key, (v) => v]); };
  toggle("autoOpen", "Open the recap after respawning");
  toggle("chat", "Summary in chat when you die");
  toggle("hearts", "Show hearts (off = health points)");
  f.slider("Seconds before death to include", 1, 60, { defaultValue: s.window, valueStep: 1 }); fields.push(["window", (v) => v]);
  f.dropdown("Colors", core.PALETTE_NAMES, { defaultValueIndex: palettes.indexOf(s.palette) }); fields.push(["palette", (v) => palettes[v]]);
  toggle("tip", "Tips, like what would have helped");
  toggle("gear", "What you wore and held");
  toggle("stats", "Death number");
  f.dropdown(`Death marker${own.allowMarker ? "" : " (turned off in this world)"}`, ["Off", "Particles", "Beam"], { defaultValueIndex: MARKERS.indexOf(s.marker) });
  fields.push(["marker", (v) => MARKERS[v]]);
  toggle("hud", `Way back above the hotbar${own.allowHud ? "" : " (turned off in this world)"}`);
  f.slider("Minutes to show marker and way back", 1, 30, { defaultValue: s.markerMinutes, valueStep: 1 }); fields.push(["markerMinutes", (v) => v]);
  toggle("itemsWarning", "Warn when dropped items have a minute left");
  toggle("sound", "Page sound when the recap opens");
  const r = await show(f, viewer);
  if (!r?.formValues) return;
  const next = { ...s };
  fields.forEach(([key, read], i) => { next[key] = read(r.formValues[i]); });
  saveSettings(viewer, core.readSettings(JSON.stringify(next), core.DEFAULTS));
  viewer.sendMessage("Death Breakdown: settings saved.");
}
async function editOwner(viewer) {
  const o = owner();
  const f = new ModalFormData().title("World settings").submitButton("Save")
    .slider("Deaths to keep per player", 1, core.HISTORY_MAX, { defaultValue: o.history, valueStep: 1 })
    .toggle("Players may use the death marker", { defaultValue: o.allowMarker })
    .toggle("Players may use the way back above the hotbar", { defaultValue: o.allowHud });
  const r = await show(f, viewer);
  if (!r?.formValues || !isOwner(viewer)) return;
  const [historySize, allowMarker, allowHud] = r.formValues;
  ownerCache = core.readSettings(JSON.stringify({ history: historySize, allowMarker, allowHud }), core.OWNER_DEFAULTS);
  world.setDynamicProperty(P + "owner", JSON.stringify(ownerCache));
  viewer.sendMessage("Death Breakdown: world settings saved.");
}

// ---------------------------------------------------------------------------------------------------- command

const HELP = ["§c/db§r your last recap", "§c/db history§r your last deaths", "§c/db items§r what you lost",
  "§c/db stats§r deaths and top killers", "§c/db settings§r change how it looks and works"].join("\n");

function command(player, action) {
  switch (action) {
    case "history": return showHistory(player);
    case "items": {
      const last = history(player)[0];
      return last ? menu(player, "What you lost", core.dropsText(last, settings(player)), [["Full recap", () => showRecap(player, last, player)], close]) : showLast(player);
    }
    case "stats": return showStats(player);
    case "settings": return showSettings(player);
    case "help": player.sendMessage(HELP); return undefined;
    default: return showLast(player);
  }
}

system.beforeEvents.startup.subscribe(({ customCommandRegistry: reg }) => {
  reg.registerEnum(P + "action", ACTIONS);
  reg.registerCommand({
    name: P + "db", description: "See what killed you", permissionLevel: CommandPermissionLevel.Any, cheatsRequired: false,
    optionalParameters: [{ name: P + "action", type: CustomCommandParamType.Enum }],
  }, (origin, action) => {
    const p = origin.sourceEntity;
    if (!(p instanceof Player)) return { status: CustomCommandStatus.Failure, message: "Only players can use /db." };
    system.run(() => run(p, () => command(p, action)));
    return { status: CustomCommandStatus.Success };
  });
});

world.afterEvents.worldLoad.subscribe(() => console.info("[Death Breakdown] loaded"));
