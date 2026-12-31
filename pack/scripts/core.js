// Death Breakdown for Bedrock: the maths and the words. Nothing in here touches the game, so tests can run it alone.

/** Readable names for the game's damage causes. */
export const LABELS = {
  anvil: "Falling Anvil", blockExplosion: "Explosion", campfire: "Campfire", contact: "Touch", drowning: "Drowning",
  entityAttack: "Melee", entityExplosion: "Explosion", fall: "Fall", fallingBlock: "Falling Block", fire: "Fire",
  fireTick: "Burning", fireworks: "Fireworks", flyIntoWall: "Hit a Wall", freezing: "Freezing", lava: "Lava",
  lightning: "Lightning", maceSmash: "Mace Smash", magic: "Magic", magma: "Magma Block", none: "Unknown",
  override: "Command", piston: "Piston", projectile: "Projectile", ramAttack: "Ram", selfDestruct: "Kill Command",
  sonicBoom: "Sonic Boom", soulCampfire: "Soul Campfire", stalactite: "Stalactite", stalagmite: "Stalagmite",
  starve: "Starving", suffocation: "Suffocation", temperature: "Temperature", thorns: "Thorns", void: "The Void",
  wither: "Wither",
};

/** "minecraft:cave_spider" -> "Cave Spider", "entityAttack" -> "Entity Attack". */
export function pretty(id) {
  const s = String(id ?? "").replace(/^[^:]*:/, "").replace(/<.*$/, "").replace(/[_.]+/g, " ")
    .replace(/([a-z])([A-Z])/g, "$1 $2").trim();
  return s.split(" ").filter(Boolean).map((w) => w[0].toUpperCase() + w.slice(1)).join(" ");
}

export function label(cause) {
  return Object.hasOwn(LABELS, cause) ? LABELS[cause] : pretty(cause) || "Unknown";
}

/** Names can come from name tags: no color codes, no line breaks, not endless. */
export function clean(s, max = 40) {
  return String(s ?? "").replace(/§./gs, "").replace(/[\u0000-\u001f§]+/g, " ").trim().slice(0, max);
}

// Which causes skip which protection. Measured on Bedrock Dedicated Server 26.71 (tests/bds/scripts/probe.js).
const IGNORES_ARMOR = new Set(["drowning", "fall", "fireTick", "flyIntoWall", "freezing", "magic", "override",
  "selfDestruct", "sonicBoom", "stalagmite", "starve", "suffocation", "void", "wither"]);
const IGNORES_ENCHANTS = new Set(["selfDestruct", "sonicBoom", "starve", "void"]);
const IGNORES_RESISTANCE = new Set(["override", "selfDestruct", "starve", "void"]);
/** Things falling on your head do a quarter less with a helmet on. */
const ON_HEAD = new Set(["anvil", "fallingBlock", "stalactite"]);
const FIRE = new Set(["fire", "fireTick", "lava", "magma", "campfire", "soulCampfire"]);
const BLAST = new Set(["blockExplosion", "entityExplosion", "fireworks"]);
const FALL = new Set(["fall", "stalagmite"]);

/** Points of protection (each stops 4%, 20 count at most) that a list of [enchantment id, level] gives against a cause. */
export function protectionPoints(enchants, cause) {
  if (IGNORES_ENCHANTS.has(cause)) return 0;
  let p = 0;
  for (const [id, level] of enchants) {
    if (id === "protection") p += level;
    else if (id === "fire_protection" && FIRE.has(cause)) p += level * 2;
    else if (id === "blast_protection" && BLAST.has(cause)) p += level * 2;
    else if (id === "projectile_protection" && cause === "projectile") p += level * 2;
    else if (id === "feather_falling" && FALL.has(cause)) p += level * 3;
  }
  return Math.min(20, p);
}

/** The game's armor formula: damage left after armor points and toughness. */
export function afterArmor(damage, armor, toughness) {
  if (damage <= 0) return 0;
  const works = Math.min(20, Math.max(armor * 0.2, armor - damage / (2 + toughness / 4)));
  return damage * (1 - works / 25);
}

/**
 * The game only reports the damage that is left after armor, Resistance and enchantments, so this goes back through its
 * formulas to the damage before them, and says what each one stopped.
 */
export function split(reached, cause, { armor = 0, toughness = 0, helmet = false, points = 0, resistance = 0 }) {
  const beforeEnchants = reached / (1 - points * 0.04);
  const level = IGNORES_RESISTANCE.has(cause) ? 0 : Math.min(4, Math.max(0, resistance));
  const beforeResistance = beforeEnchants / (1 - level * 0.2);
  let raw = beforeResistance;
  if (!IGNORES_ARMOR.has(cause)) {
    let lo = raw, hi = raw * 5 + 1; // armor stops 80% at most
    for (let i = 0; i < 40; i++) { const mid = (lo + hi) / 2; if (afterArmor(mid, armor, toughness) < beforeResistance) lo = mid; else hi = mid; }
    if (armor > 0) raw = hi;
  }
  if (helmet && ON_HEAD.has(cause)) raw /= 0.75;
  return { raw, armor: raw - beforeResistance, other: beforeResistance - beforeEnchants, enchants: beforeEnchants - reached };
}

/** @type {[string, number, Set<string>][]} */
const HELP = [
  ["Fire Protection IV", 20, FIRE],
  ["Blast Protection IV", 20, BLAST],
  ["Projectile Protection IV", 20, new Set(["projectile"])],
  ["Feather Falling IV", 12, FALL],
];

/** The protection that would have stopped the most on top of what was worn, or "" if none would have mattered. */
export function whatHelps(recap, hearts) {
  const lost = sum(recap.hits, "dealt");
  let best = "", most = 0;
  const extra = (points, against) => recap.hits.reduce((n, h) => {
    if (!against(h.cause)) return n;
    const reached = h.dealt + h.enchants;
    return n + Math.max(0, reached * points * 0.04 - h.enchants);
  }, 0);
  for (const [name, points, set] of HELP) {
    const e = extra(points, (c) => set.has(c));
    if (e > most + 0.01) { best = name; most = e; }
  }
  if (recap.hits.some((h) => h.armor > 0.005)) {
    const all = extra(16, (c) => !IGNORES_ENCHANTS.has(c));
    if (all * 0.7 > most) { best = "Protection IV"; most = all; }
  } else {
    const iron = recap.hits.reduce((n, h) => n + (IGNORES_ARMOR.has(h.cause) ? 0 : h.dealt * (1 - afterArmor(h.raw, 15, 0) / Math.max(h.raw, 0.01))), 0);
    if (iron > most + 0.01) { best = "Iron armor"; most = iron; }
  }
  if (!best || most < 2 || most < lost * 0.2) return "";
  const shown = Math.round((hearts ? most / 2 : most) * 10) / 10;
  return `${best} would have stopped ${shown}${hearts ? "❤" : ""}${best === "Iron armor" ? "" : " more"}.`;
}

export function sum(list, key) { return list.reduce((n, x) => n + (Number(x[key]) || 0), 0); }

/** "3❤", "1.25❤" or "6". */
export function amount(points, hearts) {
  const v = Math.round((hearts ? points / 2 : points) * 100) / 100;
  return `${v === 0 ? 0 : v}${hearts ? "❤" : ""}`;
}

export function source(h) {
  return h.weapon && h.weapon.toLowerCase() !== h.source.toLowerCase() ? `${h.source} (${h.weapon})` : h.source;
}

export function killer(recap) { return recap.hits.at(-1)?.source ?? "Unknown"; }

/** "Lava did 80% of the damage." or "Your gear stopped 45% of the damage.", or "". */
export function fact(recap) {
  const dealt = sum(recap.hits, "dealt"), raw = sum(recap.hits, "raw");
  const by = new Map();
  for (const h of recap.hits) by.set(h.source, (by.get(h.source) ?? 0) + h.dealt);
  if (by.size > 1 && dealt > 0) {
    const [name, n] = [...by].sort((x, y) => y[1] - x[1])[0];
    const pct = Math.round(100 * n / dealt);
    if (pct >= 50 && pct < 100) return `${name} did ${pct}% of the damage.`;
  }
  const gear = sum(recap.hits, "armor") + sum(recap.hits, "enchants");
  return raw > 0 && gear / raw >= 0.25 ? `Your gear stopped ${Math.round(100 * gear / raw)}% of the damage.` : "";
}

export function tip(recap, hearts) { return whatHelps(recap, hearts) || fact(recap); }

/** Color presets. Bedrock text only has the game's own color codes, so there are no hex colors here. */
export const PALETTES = {
  default: { title: "§c", source: "§f", final: "§c", damage: "§6", armor: "§9", enchants: "§d", other: "§7", health: "§a", muted: "§7", tip: "§e" },
  colorblind: { title: "§6", source: "§f", final: "§6", damage: "§e", armor: "§9", enchants: "§b", other: "§7", health: "§b", muted: "§7", tip: "§e" },
  high_contrast: { title: "§f", source: "§f", final: "§e", damage: "§e", armor: "§b", enchants: "§b", other: "§f", health: "§a", muted: "§f", tip: "§e" },
  mono: { title: "§f", source: "§f", final: "§f", damage: "§f", armor: "§7", enchants: "§7", other: "§7", health: "§f", muted: "§7", tip: "§7" },
};
export const PALETTE_NAMES = ["Default", "Colorblind", "High contrast", "Mono"];

export function summary(recap, s) {
  const p = PALETTES[s.palette], n = recap.hits.length;
  if (!n) return `${p.muted}You died, but no damage was recorded.§r`;
  let out = `${p.muted}Killed by ${p.final}${source(recap.hits[n - 1])}${p.muted}: ${p.damage}${amount(sum(recap.hits, "raw"), s.hearts)}` +
    `${p.muted} in ${n} ${n === 1 ? "hit" : "hits"}.`;
  const parts = [["armor", "armor"], ["enchants", "enchants"], ["other", "other"]]
    .map(([k, name]) => [k, name, sum(recap.hits, k)]).filter((x) => x[2] >= 0.05)
    .map(([k, name, v]) => `${p[k]}${name} ${amount(v, s.hearts)}${p.muted}`);
  if (parts.length) out += ` Stopped: ${parts.join(", ")}.`;
  return out + "§r";
}

export function hitLines(h, s, last) {
  const p = PALETTES[s.palette], out = [];
  const when = h.ago < 50 ? "" : `${(h.ago / 1000).toFixed(1)}s before`;
  const kind = label(h.cause) === h.source ? "" : label(h.cause);
  out.push(`${last ? `${p.final}FINAL BLOW: ` : p.source}${source(h)}§r${kind || when ? ` ${p.muted}${[kind, when].filter(Boolean).join(", ")}§r` : ""}`);
  let line = `  ${p.damage}${amount(h.raw, s.hearts)} damage§r`;
  if (h.armor >= 0.05) line += `  ${p.armor}armor -${amount(h.armor, s.hearts)}§r`;
  if (h.enchants >= 0.05) line += `  ${p.enchants}enchants -${amount(h.enchants, s.hearts)}§r`;
  if (h.other >= 0.05) line += `  ${p.other}other -${amount(h.other, s.hearts)}§r`;
  out.push(line, `  ${p.health}${amount(h.left, s.hearts)} left§r`);
  return out;
}

const ROMAN = ["", "I", "II", "III", "IV", "V", "VI", "VII", "VIII", "IX", "X"];
export function itemText(i) {
  let out = i.count > 1 ? `${i.count}x ${i.name}` : i.name;
  if (i.enchants?.length) out += ` (${i.enchants.map(([id, l]) => `${pretty(id)} ${ROMAN[l] ?? l}`).join(", ")})`;
  if (i.max) out += ` ${i.max - i.damage}/${i.max}`;
  return out;
}

export function countLine(r) {
  if (!r.number) return "";
  const k = r.killerDeaths > 1 && r.hits.length ? ` ${killer(r)} killed you ${r.killerDeaths} times.` : "";
  return `Death number ${r.number}, ${r.session} since you joined.${k}`;
}

export function placeText(r) { return `${r.x}, ${r.y}, ${r.z} in ${pretty(r.dim)}`; }

export function recapText(r, s) {
  const p = PALETTES[s.palette], out = [summary(r, s)];
  if (s.tip) {
    const help = whatHelps(r, s.hearts), f = fact(r);
    if (help) out.push(`${p.tip}${help}§r`);
    if (f) out.push(`${p.tip}${f}§r`);
  }
  const shown = r.hits.slice(-25);
  out.push("");
  if (shown.length < r.hits.length) out.push(`${p.muted}(${r.hits.length - shown.length} earlier hits)§r`);
  shown.forEach((h, i) => out.push(...hitLines(h, s, i === shown.length - 1)));
  out.push("");
  if (s.gear && r.gear.length) {
    const worn = r.gear.filter((g) => g.worn).map(itemText), held = r.gear.filter((g) => !g.worn).map(itemText);
    if (worn.length) out.push(`${p.muted}Wearing:§r ${worn.join(", ")}`);
    if (held.length) out.push(`${p.muted}Holding:§r ${held.join(", ")}`);
  }
  if (r.level > 0) out.push(`${p.muted}You were level ${r.level}.§r`);
  if (s.stats && countLine(r)) out.push(`${p.muted}${countLine(r)}§r`);
  out.push(`${p.muted}Died at ${placeText(r)}.§r`);
  return out.join("\n");
}

/** The same item in several slots becomes one line. */
export function mergeItems(items) {
  const by = new Map();
  for (const i of items) {
    const key = JSON.stringify([i.name, i.enchants, i.max ? i.damage : 0, i.inside ?? []]);
    const old = by.get(key);
    if (old) old.count += i.count; else by.set(key, { ...i });
  }
  return [...by.values()];
}

export function dropsText(r, s) {
  const p = PALETTES[s.palette];
  if (r.kept) return "Keep Inventory was on, so you lost nothing.";
  if (!r.drops.length) return "You had nothing with you.";
  const n = sum(r.drops.filter((d) => !d.gone), "count");
  const out = [`${p.muted}You dropped ${n} ${n === 1 ? "item" : "items"} at ${placeText(r)}.§r`, ""];
  for (const d of r.drops) {
    out.push(`${itemText(d)}${d.gone ? ` ${p.final}vanished§r` : ""}`);
    for (const i of d.inside ?? []) out.push(`  ${p.muted}inside:§r ${itemText(i)}`);
  }
  return out.join("\n");
}

export function clock(seconds) {
  const s = Math.max(0, Math.ceil(seconds));
  return `${Math.floor(s / 60)}:${String(s % 60).padStart(2, "0")}`;
}

export function ago(ms) {
  const s = Math.max(0, Math.floor(ms / 1000));
  if (s < 10) return "just now";
  if (s < 60) return `${s} s ago`;
  if (s < 3600) return `${Math.floor(s / 60)} min ago`;
  if (s < 86400) return `${Math.floor(s / 3600)} h ago`;
  return `${Math.floor(s / 86400)} d ago`;
}

/** Where to go, as an arrow for a player looking along yaw (Bedrock: 0 = south, 90 = west). */
export function arrow(dx, dz, yaw) {
  const want = Math.atan2(-dx, dz) * 180 / Math.PI;
  const turn = ((want - yaw) % 360 + 360) % 360;
  return ["↑", "↗", "→", "↘", "↓", "↙", "←", "↖"][Math.round(turn / 45) % 8];
}

export function addDeath(stats, name) {
  stats.total++;
  stats.killers[name] = (Object.hasOwn(stats.killers, name) ? stats.killers[name] : 0) + 1;
  const all = Object.keys(stats.killers);
  if (all.length > 100) {
    const drop = all.filter((k) => k !== name).sort((a, b) => stats.killers[a] - stats.killers[b])[0];
    delete stats.killers[drop];
  }
  return stats.killers[name];
}

export function readStats(json) {
  const out = { total: 0, killers: Object.create(null) };
  const o = parse(json);
  if (!o) return out;
  for (const [k, v] of Object.entries(o.killers ?? {})) if (Number.isInteger(v) && v > 0) out.killers[clean(k)] = v;
  const counted = Object.values(out.killers).reduce((a, b) => a + b, 0);
  out.total = Math.max(Number.isInteger(o.total) ? o.total : 0, counted);
  return out;
}

export function statsText(stats, session) {
  const out = [`Total deaths: ${stats.total}`, `Since you joined: ${session}`];
  const top = Object.entries(stats.killers).sort((a, b) => b[1] - a[1] || a[0].localeCompare(b[0])).slice(0, 5);
  if (top.length) out.push("", "Top killers:");
  top.forEach(([k, n], i) => out.push(` ${i + 1}. ${k}: ${n} ${n === 1 ? "death" : "deaths"}`));
  return out.join("\n");
}

function parse(json) {
  try { const o = JSON.parse(json); return o && typeof o === "object" ? o : undefined; } catch { return undefined; }
}

/** A dynamic property holds 32767 bytes at most, so a huge recap loses its least important parts first. */
export const MAX_BYTES = 30000;
export function bytes(s) {
  let n = 0;
  for (const c of s) { const p = c.codePointAt(0) ?? 0; n += p < 0x80 ? 1 : p < 0x800 ? 2 : p < 0x10000 ? 3 : 4; }
  return n;
}
export function packRecap(r) {
  const c = { ...r, hits: r.hits.slice(-60), drops: r.drops.slice() };
  let s = JSON.stringify(c);
  if (bytes(s) > MAX_BYTES) { c.drops = c.drops.map(({ inside, ...d }) => d); s = JSON.stringify(c); }
  while (bytes(s) > MAX_BYTES && c.drops.length) { c.drops.pop(); s = JSON.stringify(c); }
  while (bytes(s) > MAX_BYTES && c.hits.length > 1) { c.hits.shift(); s = JSON.stringify(c); }
  return s;
}
export function unpackRecap(json) {
  const o = parse(json);
  return o && Array.isArray(o.hits) && Array.isArray(o.drops) && Array.isArray(o.gear) ? o : undefined;
}

export const DEFAULTS = {
  chat: true, autoOpen: true, hearts: true, tip: true, gear: true, stats: true, window: 10, palette: "default",
  marker: "off", markerMinutes: 5, hud: false, itemsWarning: true, sound: false,
};
export const OWNER_DEFAULTS = { history: 5, allowMarker: true, allowHud: true };
export const HISTORY_MAX = 10;
const CHOICES = { palette: Object.keys(PALETTES), marker: ["off", "particles", "beam"] };
const RANGES = { window: [1, 60], markerMinutes: [1, 30], history: [1, 10] };

/**
 * Anything missing or wrong falls back to its default, so a broken save can never break the add-on.
 * @template {Record<string, any>} T
 * @param {string | undefined} json
 * @param {T} defaults
 * @returns {T}
 */
export function readSettings(json, defaults = /** @type {any} */ (DEFAULTS)) {
  /** @type {any} */ const o = parse(json) ?? {};
  /** @type {any} */ const out = { ...defaults };
  for (const k of Object.keys(defaults)) {
    const v = o[k];
    if (typeof v !== typeof defaults[k]) continue;
    if (Object.hasOwn(CHOICES, k) && !CHOICES[k].includes(v)) continue;
    if (Object.hasOwn(RANGES, k)) {
      if (!Number.isFinite(v)) continue;
      out[k] = Math.min(RANGES[k][1], Math.max(RANGES[k][0], Math.round(v)));
    } else out[k] = v;
  }
  return out;
}
