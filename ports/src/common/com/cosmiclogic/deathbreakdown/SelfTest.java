package com.cosmiclogic.deathbreakdown;

import com.cosmiclogic.deathbreakdown.core.DamageLabels;
import com.cosmiclogic.deathbreakdown.core.Hit;
import com.cosmiclogic.deathbreakdown.core.HitLog;
import com.cosmiclogic.deathbreakdown.core.Recap;
import com.cosmiclogic.deathbreakdown.core.RecapCodec;
import com.cosmiclogic.deathbreakdown.core.RecapConfig;
import com.cosmiclogic.deathbreakdown.core.RecapStore;
import com.cosmiclogic.deathbreakdown.core.RecapText;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
//#if MC >= 1.19.4
import net.minecraft.world.damagesource.DamageSources;
//#endif
//#if MC >= 1.21.2
import net.minecraft.world.entity.EntitySpawnReason;
//#endif

import java.io.File;
import java.util.List;
import java.util.UUID;

/**
 * "/deathbreakdown selftest" (console / op 4). CI runs it on the real Forge and NeoForge servers of every version.
 * It checks the version-specific parts against real Minecraft objects: damage type ids, labels, who/what hit you,
 * the weapon, the chat summary and the packet string.
 */
public final class SelfTest {
    private SelfTest() {}

    public static int run(CommandSourceStack out) {
        StringBuilder report = new StringBuilder();
        try {
            ServerLevel level = out.getServer().overworld();
            //#if MC >= 26.2
            LivingEntity zombie = (LivingEntity) net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE
                    .getValue(net.minecraft.resources.Identifier.withDefaultNamespace("zombie")).create(level, EntitySpawnReason.TRIGGERED);
            //#elif MC >= 1.21.2
            LivingEntity zombie = EntityType.ZOMBIE.create(level, EntitySpawnReason.TRIGGERED);
            //#else
            LivingEntity zombie = EntityType.ZOMBIE.create(level);
            //#endif
            check(zombie != null, "zombie created");
            zombie.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.IRON_SWORD));

            //#if MC >= 1.19.4
            DamageSources ds = level.damageSources();
            DamageSource fall = ds.fall();
            DamageSource lava = ds.lava();
            DamageSource hit = ds.mobAttack(zombie);
            //#else
            DamageSource fall = DamageSource.FALL;
            DamageSource lava = DamageSource.LAVA;
            DamageSource hit = DamageSource.mobAttack(zombie);
            //#endif

            check("Fall".equals(DamageLabels.label(ServerTracker.typeId(fall))), "fall id = " + ServerTracker.typeId(fall));
            check("Fall".equals(ServerTracker.sourceName(fall)), "fall name = " + ServerTracker.sourceName(fall));
            check(ServerTracker.kind(fall) == Hit.Kind.ENVIRONMENT, "fall kind = " + ServerTracker.kind(fall));
            check("Lava".equals(ServerTracker.sourceName(lava)), "lava name = " + ServerTracker.sourceName(lava));
            report.append("environment ok (").append(ServerTracker.typeId(fall)).append("); ");

            check("Zombie".equals(ServerTracker.sourceName(hit)), "mob name = " + ServerTracker.sourceName(hit));
            check("Iron Sword".equals(ServerTracker.weapon(hit)), "weapon = " + ServerTracker.weapon(hit));
            check(ServerTracker.kind(hit) == Hit.Kind.MOB, "mob kind = " + ServerTracker.kind(hit));
            check("Melee".equals(DamageLabels.label(ServerTracker.typeId(hit))), "mob id = " + ServerTracker.typeId(hit));
            report.append("mob + weapon ok; ");

            // 1.3.0: the gear someone had on, with enchantments and durability
            ItemStack helmet = new ItemStack(Items.IRON_HELMET);
            helmet.setDamageValue(65);
            //#if MC >= 1.21.2
            helmet.enchant(level.registryAccess().lookupOrThrow(net.minecraft.core.registries.Registries.ENCHANTMENT)
                    .getOrThrow(net.minecraft.world.item.enchantment.Enchantments.PROTECTION), 4);
            //#elif MC >= 1.21
            helmet.enchant(level.registryAccess().registryOrThrow(net.minecraft.core.registries.Registries.ENCHANTMENT)
                    .getHolderOrThrow(net.minecraft.world.item.enchantment.Enchantments.PROTECTION), 4);
            //#else
            helmet.enchant(net.minecraft.world.item.enchantment.Enchantments.ALL_DAMAGE_PROTECTION, 4);
            //#endif
            zombie.setItemSlot(EquipmentSlot.HEAD, helmet);
            List<com.cosmiclogic.deathbreakdown.core.Gear> gear = GearReader.read(zombie);
            check(gear.size() == 2 && "Iron Helmet (Protection IV)".equals(gear.get(0).text()) && gear.get(0).damage == 65
                    && gear.get(0).maxDamage > 100 && "minecraft:iron_sword".equals(gear.get(1).id), "gear = " + gear.size() + " "
                    + (gear.isEmpty() ? "" : gear.get(0).text() + " " + gear.get(0).damage + "/" + gear.get(0).maxDamage));
            check(!GearReader.icon(gear.get(0)).isEmpty(), "gear icon");
            check(GearReader.icon(new com.cosmiclogic.deathbreakdown.core.Gear(com.cosmiclogic.deathbreakdown.core.Gear.Slot.HEAD,
                    "nomod:nothing", "x", 0, 0, null)).isEmpty(), "unknown item has no icon");
            report.append("gear ok; ");

            // 1.7.0: what someone drops, with the inside of a shulker box
            ItemStack shulker = new ItemStack(Items.SHULKER_BOX);
            ItemStack held = new ItemStack(Items.TORCH, 5);
            //#if MC >= 1.20.5
            shulker.set(net.minecraft.core.component.DataComponents.CONTAINER,
                    net.minecraft.world.item.component.ItemContainerContents.fromItems(java.util.Collections.singletonList(held)));
            //#else
            net.minecraft.core.NonNullList<ItemStack> in = net.minecraft.core.NonNullList.withSize(27, ItemStack.EMPTY);
            in.set(0, held);
            net.minecraft.nbt.CompoundTag box = new net.minecraft.nbt.CompoundTag();
            net.minecraft.world.ContainerHelper.saveAllItems(box, in);
            shulker.getOrCreateTag().put("BlockEntityTag", box);
            //#endif
            com.cosmiclogic.deathbreakdown.core.Drop dropped = GearReader.drop(shulker);
            check("5x Torch".equals(dropped.inside) && !dropped.gone, "shulker box: " + dropped.lines());
            check(GearReader.drop(new ItemStack(Items.TORCH, 7)).label().equals("7x Torch"), "dropped torches");
            report.append("drops ok; ");

            HitLog log = new HitLog(DeathBreakdown.config.windowMs());
            UUID id = UUID.randomUUID();
            long now = System.currentTimeMillis();
            log.add(id, new Hit(now - 4000, ServerTracker.sourceName(lava), "", ServerTracker.kind(lava),
                    ServerTracker.typeId(lava), 8, 0, 1.5F, 0, 0, 0, 6.5F, 13.5F, false));
            log.add(id, new Hit(now, ServerTracker.sourceName(hit), ServerTracker.weapon(hit), ServerTracker.kind(hit),
                    ServerTracker.typeId(hit), 20, 9, 2, 0, 0, 0, 9, 0, false));
            log.sample(id, now - 5000, 20, 0, 20);
            log.sample(id, now - 3000, 15.5F, 0, 20);
            Recap r = log.onDeath(id, "Tester", "Tester was slain by Zombie", now, null, gear);
            check(r.hits.size() == 2 && r.finalBlow().finalBlow, "recap built");

            String chat = ServerTracker.chatSummary(r, true).getString();
            check(chat.startsWith("[" + DeathBreakdown.NAME + "] Killed by Zombie (Iron Sword)"), "chat = " + chat);
            report.append("chat ok; ");

            Recap back = RecapCodec.decode(RecapCodec.encode(r));
            check(back != null && back.hits.size() == 2 && "Iron Sword".equals(back.hits.get(1).weapon), "packet round trip");
            check(RecapCodec.decode(RecapCodec.encodeDeath(r)).gear.size() == 2, "gear in the packet");
            check(ServerTracker.hover(r, true).getString().contains("Wearing Iron Helmet (Protection IV)"), "gear in the hover");
            report.append("packet ok; ");

            // 1.8.0: the health graph: healing between the hits, in the hover, the packet and chat
            check(com.cosmiclogic.deathbreakdown.core.HealthLine.healed(r.health) == 2, "healed " + com.cosmiclogic.deathbreakdown.core.HealthLine.healed(r.health));
            check(ServerTracker.hover(r, true).getString().contains("You got 1❤ back"), "healing in the hover");
            List<com.cosmiclogic.deathbreakdown.core.HealthLine.Row> rows = com.cosmiclogic.deathbreakdown.core.HealthLine.rows(
                    RecapCodec.decode(RecapCodec.encodeDeath(r)), true);
            check(!rows.isEmpty() && RecapCommand.healthRow(rows.get(rows.size() - 1), true).getString().contains("Zombie -4.5❤"), "health rows: " + rows.size());
            report.append("health ok; ");

            // 1.9.0: potion effects, read from a real one of this version, in the packet, the hover and chat
            zombie.addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.NIGHT_VISION, 1200, 1));
            List<com.cosmiclogic.deathbreakdown.core.Effect> fx = EffectReader.read(zombie);
            check(fx.size() == 1 && "Night Vision II (1:00)".equals(fx.get(0).text()) && fx.get(0).kind() == 1
                    && "minecraft:night_vision".equals(fx.get(0).id), "effects = " + (fx.isEmpty() ? "none" : fx.get(0).id + " " + fx.get(0).text()));
            HitLog fxLog = new HitLog(10_000);
            fxLog.effects(id, now - 3000, java.util.Collections.singletonList(new com.cosmiclogic.deathbreakdown.core.Effect("minecraft:fire_resistance", null, 1, 100)));
            fxLog.effects(id, now - 2000, fx);
            fxLog.add(id, new Hit(now, "Lava", "", Hit.Kind.ENVIRONMENT, "lava", 20, 0, 0, 0, 0, 0, 20, 0, false));
            Recap fxDeath = RecapCodec.decode(RecapCodec.encodeDeath(fxLog.onDeath(id, "Tester", "x", now, null)));
            check(ServerTracker.hover(fxDeath, true).getString().contains("You had Night Vision II (1:00). Fire Resistance ran out 2.0s before you died."), "effects in the hover");
            check("Your Fire Resistance ran out 2.0s before you died.".equals(RecapText.tip(fxDeath, true)), "effects tip: " + RecapText.tip(fxDeath, true));
            check(RecapCommand.effectLine(fxDeath.effects.get(1)).getString().contains("Fire and lava can't hurt you."), "effects in chat");
            report.append("effects ok; ");

            // 1.1.0: death/replay flag, history, saving in the world folder, capped hover, tip, broken config, Nether
            check(Boolean.TRUE.equals(RecapCodec.isDeath(RecapCodec.encodeDeath(r))), "death flag");
            check(Boolean.FALSE.equals(RecapCodec.isDeath(RecapCodec.encodeReplay(r))), "replay flag");
            HitLog hist = new HitLog(10_000);
            hist.setHistorySize(3);
            for (int i = 0; i < 5; i++) {
                hist.add(id, new Hit(now + i, "Lava", "", Hit.Kind.ENVIRONMENT, "lava", 4, 0, 0, 0, 0, 0, 4, 0, false));
                hist.onDeath(id, "Tester", "death " + i, now + i, null);
            }
            List<Recap> h = hist.history(id);
            check(h.size() == 3 && "death 4".equals(h.get(2).deathMessage), "history keeps the newest 3");
            File dir = out.getServer().getWorldPath(net.minecraft.world.level.storage.LevelResource.ROOT).resolve(DeathBreakdown.MOD_ID).toFile();
            UUID tmp = UUID.randomUUID();
            check(RecapStore.save(dir, tmp, h), "history saved in " + dir);
            List<Recap> loaded = RecapStore.load(dir, tmp);
            check(loaded.size() == 3 && "death 2".equals(loaded.get(0).deathMessage), "history loaded back");
            check(RecapStore.fileFor(dir, tmp).delete(), "test file removed");
            // 1.4.0: death stats, saved next to the history
            com.cosmiclogic.deathbreakdown.core.DeathStats st = new com.cosmiclogic.deathbreakdown.core.DeathStats();
            st.join(tmp, dir, h); // no stats file yet: starts from the saved recaps
            st.onDeath(tmp, r);
            check(com.cosmiclogic.deathbreakdown.core.DeathStats.save(dir, tmp, st.snapshot(tmp)), "stats saved");
            st.join(tmp, dir, null);
            check(st.of(tmp).total == 4 && st.of(tmp).session == 0 && st.of(tmp).by("Lava") == 3, "stats loaded back: " + st.of(tmp).lines());
            check(com.cosmiclogic.deathbreakdown.core.DeathStats.fileFor(dir, tmp).delete(), "stats file removed");
            check(ServerTracker.hover(r, true).getString().contains("Death number 4, 1 since you joined.") == DeathBreakdown.config.showDeathCount, "death count in the hover");
            report.append("stats ok; ");
            // 1.10.0: the same for someone still alive, a close call in chat, and the count in the stats file
            HitLog alive = new HitLog(10_000);
            alive.sample(id, now - 5000, 20, 0, 20);
            alive.add(id, new Hit(now - 4000, "Zombie", "", Hit.Kind.MOB, "x", 9, 3, 0, 0, 0, 0, 6, 14, false));
            alive.add(id, new Hit(now - 1000, "Creeper", "", Hit.Kind.EXPLOSION, "x", 14, 3, 0, 0, 0, 0, 11, 3, false));
            StringBuilder live = new StringBuilder();
            for (com.cosmiclogic.deathbreakdown.core.Fight.Line l : alive.fight(id, now, 3, 0).lines(true, false)) live.append(ServerTracker.fightLine(l).getString()).append('|');
            check(live.toString().equals("In the last 10 seconds: 2 hits, 8.5\u2764 lost. You have 1.5\u2764 left.| Creeper: 1 hit, -5.5\u2764| Zombie: 1 hit, -3\u2764"
                    + "| Stopped: armor 3\u2764.| At this pace you have about 1 second left.|"), "fight now: " + live);
            com.cosmiclogic.deathbreakdown.core.Fight closeCall = alive.closeCall(id, now + 5000, 4);
            check(closeCall != null, "close call seen");
            String told = ServerTracker.closeCall(closeCall, true).getString();
            check(told.equals("[" + DeathBreakdown.NAME + "] Close call! 1.5\u2764 left after Creeper. [What happened]"), "close call = " + told);
            com.cosmiclogic.deathbreakdown.core.DeathStats cs = new com.cosmiclogic.deathbreakdown.core.DeathStats();
            cs.join(tmp, null, null);
            cs.onCloseCall(tmp, closeCall);
            check(com.cosmiclogic.deathbreakdown.core.DeathStats.save(dir, tmp, cs.snapshot(tmp)), "close calls saved");
            cs.join(tmp, dir, null);
            check("Close calls: 1. The closest: 1.5\u2764 left after Creeper.".equals(cs.of(tmp).closeLine(true)), "close calls loaded back: " + cs.of(tmp).closeLine(true));
            check(com.cosmiclogic.deathbreakdown.core.DeathStats.fileFor(dir, tmp).delete(), "close call file removed");
            report.append("close call ok; ");
            // 1.11.0: showing a death to others: the line in chat, the copy without the items, "they" instead of "you"
            com.cosmiclogic.deathbreakdown.core.Shares shares = new com.cosmiclogic.deathbreakdown.core.Shares();
            com.cosmiclogic.deathbreakdown.core.Shares.Result shown = shares.share(id, "Tester", java.util.Collections.singletonList(r), "", null, new RecapConfig(), now);
            check(shown.share != null, "shared: " + shown.problem);
            String line1 = ServerTracker.shared(shown.share, true).getString();
            check(line1.startsWith("[" + DeathBreakdown.NAME + "] Tester shared a death: Killed by Zombie (Iron Sword)") && line1.endsWith(" [Open]"), "share line = " + line1);
            Recap theirs = RecapCodec.decode(RecapCodec.encodeReplay(shown.share.recap));
            check(theirs.foreign && theirs.drops.isEmpty() && ServerTracker.hover(theirs, true).getString().contains("They got 1\u2764 back"), "someone else's recap");
            check(ServerTracker.chatSummary(theirs, true).getString().contains("Tester's death: Killed by"), "whose death it was");
            report.append("share ok; ");
            report.append("history + world save ok; ");
            // 1.5.0: /db history <cause>
            check(com.cosmiclogic.deathbreakdown.core.DeathFilter.newestFirst(h, "lava").size() == 3
                    && com.cosmiclogic.deathbreakdown.core.DeathFilter.newestFirst(h, "creepers").isEmpty()
                    && com.cosmiclogic.deathbreakdown.core.DeathFilter.matches(r, r.finalBlow().source), "death filter");
            for (String line : new String[]{"db history", "db history iron sword", "db now", "db close", "deathbreakdown history creeper",
                    "db find diamond pickaxe", "db pin", "db unpin 2", "db pin @1700000000000", "db pins", "db stats", "db stats kinds", "db stats days", "db charts", "db list", "db share", "db share with Steve 2", "db shared", "db shared 3", "db shared off"}) {
                //#if MC >= 26.4
                check(out.getServer().getCommands().parseBox().parse(line, net.minecraft.commands.ParseContext.of(out))
                        .unpack().getTopContext().getCommand() != null, "command works: /" + line);
                //#else
                com.mojang.brigadier.ParseResults<CommandSourceStack> parsed = out.getServer().getCommands().getDispatcher().parse(line, out);
                check(!parsed.getReader().canRead() && parsed.getContext().getCommand() != null, "command works: /" + line);
                //#endif
            }
            report.append("filter ok; ");
            // 1.12.0: a pinned death survives the ones after it, in the file too, and can be found by what was dropped
            HitLog pins = new HitLog(10_000);
            pins.setHistorySize(1);
            pins.onDeath(tmp, "Tester", "lost it all", now - 60_000, new Hit(now - 60_000, "Lava", "", Hit.Kind.ENVIRONMENT, "lava", 20, 0, 0, 0, 0, 0, 20, 0, true), null,
                    java.util.Collections.singletonList(GearReader.drop(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.DIAMOND, 5))));
            com.cosmiclogic.deathbreakdown.core.DeathList.Result pinned = com.cosmiclogic.deathbreakdown.core.DeathList.pin(pins, tmp, "", true);
            check(pinned.text.startsWith("Pinned: Lava, 1 min ago"), "pin = " + pinned.text);
            for (int i = 0; i < 3; i++) pins.onDeath(tmp, "Tester", "x", now + i, new Hit(now, "Creeper", "", Hit.Kind.MOB, "mob", 20, 0, 0, 0, 0, 0, 20, 0, true));
            check(com.cosmiclogic.deathbreakdown.core.RecapStore.save(dir, tmp, pins.history(tmp)), "pins saved");
            List<Recap> kept = com.cosmiclogic.deathbreakdown.core.RecapStore.load(dir, tmp);
            check(kept.size() == 2 && kept.get(0).pinned && com.cosmiclogic.deathbreakdown.core.DeathList.rows(kept, "diamond", true, com.cosmiclogic.deathbreakdown.core.DeathList.Sort.NEWEST).size() == 1,
                    "pinned death kept: " + kept.size());
            check(com.cosmiclogic.deathbreakdown.core.RecapStore.fileFor(dir, tmp).delete(), "pin file removed");
            check(RecapCodec.isList(RecapCodec.encodeList(kept.get(0))), "list packet");
            report.append("pins ok; ");
            // 1.13.0: kinds, days, time alive and records: counted, saved, and a chart in chat
            com.cosmiclogic.deathbreakdown.core.DeathStats ns = new com.cosmiclogic.deathbreakdown.core.DeathStats();
            ns.join(tmp, null, null);
            for (int t = 100; t <= 72_100; t += 2) ns.alive(tmp, t);
            ns.onDeath(tmp, r);
            check(com.cosmiclogic.deathbreakdown.core.DeathStats.save(dir, tmp, ns.snapshot(tmp)), "numbers saved");
            ns.join(tmp, dir, null);
            String numbers = ns.of(tmp).facts(true).toString();
            check(numbers.contains("Your longest life: 1 h.") && numbers.contains("Biggest hit: 10\u2764 by Zombie."), "numbers loaded back: " + numbers);
            String bar = RecapCommand.chartLine(ns.of(tmp).chart(com.cosmiclogic.deathbreakdown.core.DeathNumbers.View.KINDS, now).get(0)).getString();
            check(bar.equals("\u2588\u2588\u2588\u2588\u2588\u2588\u2588\u2588\u2588\u2588 Mobs: 1 (100%)"), "chart line: " + bar);
            check(com.cosmiclogic.deathbreakdown.core.DeathStats.fileFor(dir, tmp).delete(), "numbers file removed");
            report.append("numbers ok; ");

            List<Hit> many = new java.util.ArrayList<>();
            for (int i = 0; i < 30; i++) many.add(new Hit(now - 3000 + i * 100, "Bee", "", Hit.Kind.MOB, "sting", 1, 0, 0, 0, 0, 0, 1, 20 - i * 0.5F, i == 29));
            Recap swarm = new Recap("Tester", "Tester was stung to death", now, 10_000, many);
            String hover = ServerTracker.hover(swarm, true).getString();
            int lines = hover.split("\n").length;
            check(lines < 60, "hover fits on screen (" + lines + " lines)");
            check(ServerTracker.chatSummary(swarm, true).getString().contains("[copy]"), "copy link");
            report.append("hover capped (").append(lines).append(" lines); ");

            File bad = new File(dir, "selftest-broken.properties");
            check(bad.getParentFile().isDirectory() || bad.getParentFile().mkdirs(), "test dir");
            java.nio.file.Files.write(bad.toPath(), "windowSeconds=banana\nhearts=maybe\nhistorySize=999\n".getBytes("UTF-8"));
            RecapConfig bc = RecapConfig.load(bad);
            check(bc.windowSeconds == 10 && bc.hearts && bc.historySize == 50 && bc.problems.size() >= 3, "broken config falls back: " + bc.problems);
            check(bad.delete(), "test config removed");
            report.append("broken config ok; ");

            // 1.2.0: every setting (good value works, bad value falls back, reset, file round trip) on this version
            java.util.List<String> settingsFail = com.cosmiclogic.deathbreakdown.core.SettingsCheck.run(dir);
            check(settingsFail.isEmpty(), "settings: " + settingsFail);
            com.cosmiclogic.deathbreakdown.core.RecapConfig colored = new com.cosmiclogic.deathbreakdown.core.RecapConfig();
            com.cosmiclogic.deathbreakdown.core.Option.get("colorTitle").set(colored, "#12AB34");
            RecapConfig keep = DeathBreakdown.config;
            DeathBreakdown.config = colored;
            try {
                String json = ServerTracker.chatSummary(swarm, true).toString();
                check(json.contains("12ab34") || json.contains("12AB34") || json.contains("1223476"), "chat uses the title color: " + json);
            } finally {
                DeathBreakdown.config = keep;
            }
            report.append(com.cosmiclogic.deathbreakdown.core.Option.ALL.size()).append(" settings ok; ");

            ServerLevel nether = out.getServer().getLevel(net.minecraft.world.level.Level.NETHER);
            check(nether != null, "nether loaded");
            //#if MC >= 1.19.4
            DamageSource netherLava = nether.damageSources().lava();
            //#else
            DamageSource netherLava = DamageSource.LAVA;
            //#endif
            check("Lava".equals(ServerTracker.sourceName(netherLava)), "nether lava name = " + ServerTracker.sourceName(netherLava));
            report.append("nether ok; ");

            check(DeathBreakdown.config.windowSeconds >= 1, "config loaded");
            check(!RecapText.fact(r).isEmpty() || r.hits.size() < 2, "tip");
            // 1.6.0: what would have helped, with this version's own damage names
            java.util.List<Hit> burnt = new java.util.ArrayList<>();
            burnt.add(new Hit(1, "Lava", "", Hit.Kind.ENVIRONMENT, "lava", 20, 8, 0, 0, 0, 0, 12, 0, true));
            String help = RecapText.tip(new Recap("x", "", 1, 10_000, burnt), true);
            check("Fire Protection IV would have stopped 4.8\u2764 more.".equals(help), "tip for lava: " + help);
            report.append("tip ok; ");
            report.append("config ok (window ").append(DeathBreakdown.config.windowSeconds).append("s, history ")
                    .append(DeathBreakdown.config.historySize).append(")");

            DeathBreakdown.LOG.info("Death Breakdown selftest PASS: {}", report);
            RecapCommand.ok(out, "Death Breakdown selftest PASS");
            return 1;
        } catch (Throwable t) {
            DeathBreakdown.LOG.error("Death Breakdown selftest FAIL: " + t, t);
            out.sendFailure(Txt.lit("Death Breakdown selftest FAIL: " + t));
            return 0;
        }
    }

    private static void check(boolean ok, String what) {
        if (!ok) throw new IllegalStateException("check failed: " + what);
    }
}
