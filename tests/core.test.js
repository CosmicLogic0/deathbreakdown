import test from "node:test";
import assert from "node:assert/strict";
import * as c from "../pack/scripts/core.js";
const hit = (o = {}) => ({ ago: 0, source: "Zombie", weapon: "", cause: "entityAttack", raw: 4, armor: 0, enchants: 0, other: 0, dealt: 4, left: 0, ...o });
const recap = (o = {}) => ({ hits: [hit()], gear: [], drops: [], level: 0, number: 1, session: 1, killerDeaths: 1, x: 1, y: 2, z: 3, dim: "minecraft:overworld", ...o });
test("names", () => {
  assert.equal(c.pretty("minecraft:cave_spider"), "Cave Spider");
  assert.equal(c.pretty("mymod:acid_rain"), "Acid Rain");
  assert.equal(c.label("fireTick"), "Burning");
  assert.equal(c.label("newThing"), "New Thing");
  assert.equal(c.label("constructor"), "Constructor");
  assert.equal(c.clean("§cBob\n§l!"), "Bob !");
});
// [what the real server left of 10 damage, cause, gear] from tests/bds/scripts/probe.js
const near = (a, b) => assert.ok(Math.abs(a - b) < 0.01, `${a} != ${b}`);
test("split finds the damage before protection", () => {
  const iron = { armor: 15, helmet: true }, nether = { armor: 20, toughness: 12, helmet: true };
  for (const [left, cause, gear] of [
    [6, "entityAttack", iron], [10, "fall", iron], [4.125, "anvil", iron], [2.16, "lava", { ...iron, points: 16 }], [3.6, "magic", { ...iron, points: 16 }],
    [3.6, "entityAttack", { ...iron, resistance: 2 }], [3, "thorns", { armor: 20, toughness: 8 }], [9.2, "contact", { armor: 7 }],
    [1.84, "lava", { armor: 7, points: 20 }], [1.008, "entityAttack", { ...nether, points: 16 }], [0.702, "anvil", { ...nether, points: 16 }], [10, "void", { ...iron, resistance: 2 }],
  ]) {
    const s = c.split(left, cause, gear);
    near(s.raw, 10); near(s.raw - s.armor - s.enchants - s.other, left);
  }
  assert.deepEqual(c.split(5, "entityAttack", {}), { raw: 5, armor: 0, other: 0, enchants: 0 });
  assert.equal(c.split(0, "lava", iron).raw < 0.01, true);
});
test("protection points", () => {
  assert.equal(c.protectionPoints([["protection", 4], ["fire_protection", 4]], "lava"), 12);
  assert.equal(c.protectionPoints([["fire_protection", 4]], "fall"), 0);
  assert.equal(c.protectionPoints(Array(4).fill(["protection", 10]), "fall"), 20);
  assert.equal(c.protectionPoints([["protection", 4]], "void"), 0);
});
test("tips", () => {
  assert.match(c.whatHelps(recap({ hits: [hit({ cause: "lava", source: "Lava", raw: 20, dealt: 20, armor: 0 })] }), true), /^Fire Protection IV would have stopped 8❤ more\.$/);
  assert.match(c.whatHelps(recap({ hits: Array(5).fill(hit()) }), true), /^Iron armor would have stopped 5.2❤\.$/);
  assert.equal(c.whatHelps(recap({ hits: [hit({ cause: "void", raw: 20, dealt: 20 })] }), true), "");
  assert.equal(c.fact(recap({ hits: [hit({ source: "Lava", dealt: 8 }), hit({ dealt: 2 })] })), "Lava did 80% of the damage.");
});
test("text", () => {
  const s = c.DEFAULTS;
  assert.equal(c.summary(recap(), s).replace(/§./g, ""), "Killed by Zombie: 2❤ in 1 hit.");
  assert.match(c.summary(recap({ hits: [] }), s), /no damage/);
  assert.match(c.recapText(recap({ hits: Array.from({ length: 40 }, () => hit()) }), s), /15 earlier hits/);
  assert.equal(c.amount(2.5, true), "1.25❤"); assert.equal(c.amount(-0, false), "0");
  assert.equal(c.clock(272), "4:32"); assert.equal(c.ago(125000), "2 min ago");
  assert.equal(c.itemText({ name: "Iron Helmet", count: 1, enchants: [["protection", 4]], max: 165, damage: 5 }), "Iron Helmet (Protection IV) 160/165");
});
test("arrow", () => {
  assert.equal(c.arrow(0, 10, 0), "↑"); assert.equal(c.arrow(-10, 0, 0), "→"); assert.equal(c.arrow(10, 0, 0), "←");
  assert.equal(c.arrow(0, -10, 0), "↓"); assert.equal(c.arrow(-10, 0, 90), "↑");
});
test("settings fall back", () => {
  assert.deepEqual(c.readSettings(undefined), c.DEFAULTS);
  assert.deepEqual(c.readSettings("{broken"), c.DEFAULTS);
  assert.deepEqual(c.readSettings('{"palette":"toString","window":"banana","marker":5}'), c.DEFAULTS);
  assert.equal(c.readSettings('{"window":999}').window, 60);
  assert.equal(c.readSettings('{"history":0}', c.OWNER_DEFAULTS).history, 1);
});
test("stats", () => {
  const s = c.readStats(undefined);
  c.addDeath(s, "Zombie"); assert.equal(c.addDeath(s, "Zombie"), 2); c.addDeath(s, "constructor");
  const back = c.readStats(JSON.stringify(s));
  assert.equal(back.total, 3); assert.equal(back.killers.Zombie, 2);
  for (let i = 0; i < 150; i++) c.addDeath(s, "K" + i);
  assert.ok(Object.keys(s.killers).length <= 100); assert.equal(s.total, 153);
  assert.match(c.statsText(s, 1), /1\. Zombie: 2 deaths/);
});
test("saving always fits and survives garbage", () => {
  const item = { name: "Ж".repeat(40), count: 1, enchants: Array(10).fill(["protection", 4]), inside: Array(27).fill({ name: "x".repeat(40), count: 64 }) };
  const s = c.packRecap(recap({ hits: Array.from({ length: 200 }, () => hit({ source: "Ж".repeat(40) })), drops: Array(41).fill(item) }));
  assert.ok(c.bytes(s) <= c.MAX_BYTES); assert.equal(c.bytes(s), Buffer.byteLength(s));
  assert.ok(c.unpackRecap(s)); assert.equal(c.unpackRecap("nope"), undefined); assert.equal(c.unpackRecap("{}"), undefined);
});
test("items merge", () => {
  assert.equal(c.mergeItems([{ name: "Dirt", count: 64, enchants: [] }, { name: "Dirt", count: 20, enchants: [] }])[0].count, 84);
});
