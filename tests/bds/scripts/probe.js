// What does the game report before and after a hit, with and without armor?
import { world, system, ItemStack, EnchantmentType, GameMode, EntityDamageCause as C, EquipmentSlot as S } from "@minecraft/server";
import { spawnSimulatedPlayer } from "@minecraft/server-gametest";
const log = (...a) => console.warn("PROBE " + a.join(" "));
let b;
world.beforeEvents.entityHurt.subscribe((e) => { if (e.hurtEntity.typeId === "minecraft:player") b = [e.damage, e.hurtEntity.getComponent("health").currentValue, e.damageSource.cause]; });
world.afterEvents.entityHurt.subscribe((e) => { if (e.hurtEntity.typeId === "minecraft:player") log(tag, "before", b, "after", e.damage, "hp", e.hurtEntity.getComponent("health").currentValue, e.damageSource.cause); });
world.afterEvents.entityDie.subscribe((e) => { if (e.deadEntity.typeId === "minecraft:player") log(tag, "DIE", e.damageSource.cause, "items", [...Array(36).keys()].filter((i) => e.deadEntity.getComponent("inventory").container.getItem(i)).length); });
let tag = "";
const set = (p, mat, ench) => { const eq = p.getComponent("equippable"); for (const [s, n] of [[S.Head, "helmet"], [S.Chest, "chestplate"], [S.Legs, "leggings"], [S.Feet, "boots"]]) { if (!mat) { eq.setEquipment(s); continue; } const it = new ItemStack(`minecraft:${mat}_${n}`); if (ench) it.getComponent("enchantable").addEnchantment({ type: new EnchantmentType(ench[0]), level: ench[1] }); eq.setEquipment(s, it); } };
world.afterEvents.worldLoad.subscribe(() => system.runTimeout(async () => {
  try {
    const dim = world.getDimension("overworld"), sp = world.getDefaultSpawnLocation(); log("spawn", JSON.stringify(sp));
    const p = spawnSimulatedPlayer({ x: sp.x, y: -60, z: sp.z, dimension: dim }, "Tester", GameMode.Survival);
    await system.waitTicks(60);
    const h = p.getComponent("health"); log("armor0", p.getComponent("equippable").totalArmor);
    for (const [name, mat, ench, res] of [["bare"], ["iron", "iron"], ["iron+prot4", "iron", ["protection", 4]], ["iron+res2", "iron", null, 1], ["diamond", "diamond"], ["leather+fire4", "leather", ["fire_protection", 4]], ["netherite+prot4", "netherite", ["protection", 4]]]) {
      set(p, mat, ench); if (res) p.addEffect("resistance", 400, { amplifier: res });
      for (const c of [C.entityAttack, C.fall, C.lava, C.fireTick, C.entityExplosion, C.magic, C.contact, C.lightning, C.anvil, C.magma, C.thorns]) {
        h.resetToMaxValue(); await system.waitTicks(11); tag = name + ":a" + p.getComponent("equippable").totalArmor; let r = true; try { r = p.applyDamage(10, { cause: c }); } catch (e) { log(c, "invalid"); } if (!r) log(tag, c, "refused"); await system.waitTicks(1);
      }
      p.removeEffect("resistance");
    }
    set(p); p.getComponent("inventory").container.addItem(new ItemStack("minecraft:dirt", 5));
    tag = "absorb"; p.addEffect("absorption", 400, { amplifier: 1 }); h.resetToMaxValue(); await system.waitTicks(15); p.applyDamage(10, { cause: C.entityAttack }); await system.waitTicks(15);
    tag = "kill"; p.runCommand("kill @s"); await system.waitTicks(40); log("respawn", p.respawn()); await system.waitTicks(20);
    p.getComponent("inventory").container.addItem(new ItemStack("minecraft:dirt", 5));
    tag = "lethal"; p.applyDamage(50, { cause: C.lava }); await system.waitTicks(30);
  } catch (e) { log("ERR", e, e.stack); }
  log("TESTS DONE");
}, 40));
