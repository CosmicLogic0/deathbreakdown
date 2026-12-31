// Plays real deaths on a real server. ci/bds.py reads the RECAP/LOST/MENU/BAR lines that the pack under test logs.
import { world, system, ItemStack, EnchantmentType, GameMode, EntityDamageCause as C, EquipmentSlot as S } from "@minecraft/server";
import { spawnSimulatedPlayer } from "@minecraft/server-gametest";
const log = (...a) => console.warn("STEP " + a.join(" "));
const item = (id, n = 1, ench = []) => { const it = new ItemStack("minecraft:" + id, n); for (const [e, l] of ench) it.getComponent("enchantable").addEnchantment({ type: new EnchantmentType(e), level: l }); return it; };
const wait = (t) => system.waitTicks(t);
world.afterEvents.entityHurt.subscribe((e) => { if (e.hurtEntity.typeId === "minecraft:player") log("hit", e.damageSource.cause, e.damageSource.damagingEntity?.typeId, e.damageSource.damagingProjectile?.typeId, e.damage.toFixed(2), e.hurtEntity.getComponent("health").currentValue.toFixed(2)); });
world.afterEvents.worldLoad.subscribe(() => system.runTimeout(async () => {
  try {
    const dim = world.getDimension("overworld");
    const p = spawnSimulatedPlayer({ x: 0.5, y: -60, z: 0.5, dimension: dim }, "Tester", GameMode.Survival), h = p.getComponent("health"), eq = p.getComponent("equippable"), inv = p.getComponent("inventory").container;
    await wait(40); dim.runCommand("gamerule domobspawning false"); dim.runCommand("time set midnight");
    const again = async () => { await wait(12); p.respawn(); await wait(30); };
    p.runCommand("db"); await wait(5);

    log("zombie"); // a real mob with a weapon, against real armor
    eq.setEquipment(S.Chest, item("iron_chestplate", 1, [["protection", 4]])); eq.setEquipment(S.Feet, item("diamond_boots", 1, [["feather_falling", 4]])); eq.setEquipment(S.Offhand, item("shield"));
    inv.setItem(0, item("diamond_sword", 1, [["sharpness", 5], ["unbreaking", 3]])); inv.setItem(1, item("dirt", 64)); inv.setItem(9, item("dirt", 20));
    const box = item("shulker_box"); box.getComponent("inventory")?.container.addItem(item("diamond", 7)); inv.setItem(10, box);
    const named = item("stick"); named.nameTag = "§cMagic\nWand"; inv.setItem(11, named); p.addLevels(7);
    p.applyDamage(16, { cause: C.fall }); await wait(12);
    const z = dim.spawnEntity("minecraft:zombie", { x: 2, y: -60, z: 0.5 }); z.getComponent("equippable")?.setEquipment(S.Mainhand, item("iron_sword"));
    h.setCurrentValue(1);
    for (let i = 0; i < 25 && h.currentValue > 0; i++) { await wait(10); }
    z.remove(); await again();

    log("skeleton"); const sk = dim.spawnEntity("minecraft:skeleton", { x: 8, y: -60, z: 0.5 }); h.setCurrentValue(1);
    const at = p.location, arrow = dim.spawnEntity("minecraft:arrow", { x: at.x + 2, y: at.y + 1.2, z: at.z }), pr = arrow.getComponent("projectile");
    pr.owner = sk; pr.shoot({ x: -1.5, y: 0, z: 0 }); await wait(20); sk.remove(); await again();

    log("player"); const p2 = spawnSimulatedPlayer({ x: 1.8, y: -60, z: 0.5, dimension: dim }, "Rival", GameMode.Survival); await wait(20);
    p.teleport({ x: 0.5, y: -60, z: 0.5 }); p2.getComponent("inventory").container.setItem(0, item("diamond_axe")); h.setCurrentValue(1); await wait(5);
    p2.attackEntity(p); await wait(10); p2.remove?.(); await again();

    log("creeper"); h.setCurrentValue(6); dim.spawnEntity("minecraft:creeper", { x: 2, y: -60, z: 0.5 });
    for (let i = 0; i < 20 && h.currentValue > 0; i++) await wait(10);
    await again();

    log("absorption"); p.addEffect("absorption", 400, { amplifier: 1 }); await wait(5); p.applyDamage(10, { cause: C.entityAttack }); await wait(12); p.applyDamage(40, { cause: C.lava }); await again();

    log("keepinventory"); dim.runCommand("gamerule keepinventory true"); inv.setItem(3, item("apple", 3)); p.applyDamage(40, { cause: C.void }); await again(); dim.runCommand("gamerule keepinventory false");

    log("killcommand"); inv.setItem(4, item("bread", 2)); p.runCommand("kill @s"); await again();
    log("command"); for (const a of ["", "history", "items", "stats", "settings", "help"]) { const r = p.runCommand(("db " + a).trim()); if (!r.successCount) console.warn("FAIL command " + a); await wait(3); }
    const walk = { x: 30.5, y: -60, z: 0.5 }; p.teleport(walk); await wait(25);
  } catch (e) { console.warn("FAIL " + e + " " + e.stack); }
  console.warn("TESTS DONE");
}, 40));
