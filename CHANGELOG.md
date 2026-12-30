# Changelog

## 1.13.0 "By the numbers"
### New
- **Statistics screen:** press **List** in the recap and then **Statistics**. Charts of what killed you, which kinds of death (mobs, players, shots, explosions, the world, magic) and the last 14 days.
- **How long you live:** how long you've been alive, your longest life, and how often you die on average. Only time you really play counts, not a paused game.
- **Records:** the biggest hit you ever took and who dealt it, the most items you lost at once, and the highest level you lost.
- **Charts in chat:** `/db stats killers`, `/db stats kinds` and `/db stats days`. They work for players without the mod.

### Improved
- `/db stats` shows the times and records too.
- What your saved deaths can tell about the time before this update is filled in, so the charts don't start empty.
- The numbers are saved when you leave, not only when you die.
- Your 1.12.0 settings, stats, pins and saved deaths keep working as they are.

### Fixed
- Nothing was broken in 1.12.0 that we know of.

## 1.12.0 "The whole list"
### New
- **All your deaths in one screen:** the **List** button in the recap shows every saved death with what killed you, how long ago, how many hits and how much you lost. Click one to open it, hover it for the date, the message and the items.
- **Search:** type a killer, a weapon or something you dropped. "diamond" finds the death where you lost your diamonds, also when they were inside a shulker box, and says so.
- **Sort** by newest, oldest, most items lost, most hits or killer.
- **Pin a death** to keep it: newer deaths push the old ones out, but never a pinned one. Up to 10.
- **In chat too:** `/db find diamond`, `/db pin`, `/db unpin` and `/db pins`. They work for players without the mod.

### Improved
- **Keep more deaths:** "Deaths kept" goes up to 50 now (it was 20), plus the pinned ones. New installs start with 10; your own setting stays.
- The screen gets all saved deaths from the server, also after you leave and come back. Before, it only knew the ones from this session.
- Long lists in chat stop after 20 lines and say how to find the rest.
- Your 1.11.0 settings, stats and saved deaths keep working as they are.

### Fixed
- When you were healed and hit in the very same moment, the health graph left out the healing.

## 1.11.0 "Look what happened"
### New
- **Share a death:** `/db share` shows your last death to everyone on the server. They get one line in chat, hover it for the details, and click **[Open]** to see the whole recap, just like you see it. `/db share 3` shares an older one.
- **For one player only:** `/db share Steve` shows it only to Steve.
- **Share button** in the recap screen, when someone else is online. It asks before it shares.
- **`/db shared`** lists the last 20 deaths people shared, click one to open it.
- **Private by default:** a shared death never says where it happened, and what you dropped is left out, so nobody runs for your loot.
- **Don't want to see them?** `/db shared off` hides them until you rejoin.
- **Settings:** Sharing (`shareDeaths`), Share what was dropped (`shareItems`, off) and Wait between shares (`shareSeconds`, 30 seconds). The server decides these.

### Improved
- Someone else's recap now talks about them: "Their Fire Resistance ran out 2.4s before they died."
- It works for players without the mod too: they get the details on hover.
- Your 1.10.0 settings, stats and saved deaths keep working as they are.

### Fixed
- `/db player <name>` put the other player's death into your own list, so the K key could show it instead of yours. It doesn't any more.
- Minecraft 1.12.2: pressing K without a saved death never asked the server for your last one. It does now.

## 1.10.0 "Still alive"
### New
- **`/db now`:** a recap while you're still alive. What hit you in the last seconds and how often, what your armor, enchantments and shield stopped, what you healed, the effects you have, and what would help most.
- **How long you'd last:** when you're losing health faster than you get it back, `/db now` says so: "At this pace you have about 6 seconds left."
- **Close calls:** when you get out of a fight with 2 hearts or less, one line in chat tells you what nearly got you: "Close call! 1.5❤ left after Creeper." Hover it to see the whole fight. A hit that a Totem of Undying saved you from counts too.
- **`/db close`** shows your last close call again.
- **In your stats:** `/db stats` counts your close calls and remembers the closest one, also after a restart.
- **Settings:** Close calls (`closeCalls`), on by default, and Close call at (`closeCallHearts`), from 1 to 5 hearts.

### Improved
- `/db stats` follows your hearts or health points setting.
- All of it works for players without the mod too, and the message comes at most once a minute.
- Your 1.9.0 settings, stats and saved deaths keep working as they are.

### Fixed
- Nothing was broken in 1.9.0 that we know of.

## 1.9.0 "What was in your blood"
### New
- **Potion effects:** the recap now shows every effect you had when you died, with its level and the time it had left. Green ones helped you, red ones hurt you. Hover one to read what it does.
- **What had just ended:** effects that ran out in your last seconds are listed too, in gray: "Fire Resistance (ran out 2.4s before)". The recap also tells a potion that ran out from one that was taken away, by milk for example.
- **Better tips:** the recap says so when a potion ran out too soon, when you had a Totem of Undying but not in your hand, a Potion of Fire Resistance you didn't drink, a Milk Bucket against Poison or Wither, or golden apples you still had.
- **`/db effects`** lists them in chat with what each one does, also for players without the mod. `/db effects 3` is for an older death.
- **Setting:** Potion effects (`showEffects`), on by default.

### Improved
- The chat details, the copied text and the saved deaths have the effects too. It works together with 1.2.0 to 1.8.0 on the other side: they just don't show them.
- Effects from other mods are listed with their own names.

### Fixed
- Nothing was broken in 1.8.0 that we know of.

## 1.8.0 "The last ten seconds"
### New
- **Health graph:** a new **Health** button in the recap draws how your health went up and down before you died, with a line for every hit in the color of its kind.
- **Healing:** the graph shows what you healed between the hits in green, from food, potions and golden apples alike. Until now the recap only knew about damage.
- **Gold hearts** are drawn on top of your health, so you see how long a golden apple held.
- **Hover** the graph for that exact moment: your health, your food, or everything about the hit under the mouse.
- **In one line:** "From 10❤ to 0 in 4.2 seconds. You got 3❤ back on the way." It also tells you when you were too hungry to heal.
- **`/db health`** shows the graph in chat, one row a second, also for players without the mod. `/db health 3` is for an older death.
- **Setting:** Health graph (`showHealth`), on by default.

### Improved
- The chat details, the copied text and the saved deaths have it too. It works together with 1.2.0 to 1.7.0 on the other side: they just don't show the graph.
- The buttons under the recap get narrower on small windows, so all of them fit.

### Fixed
- Nothing was broken in 1.7.0 that we know of.

## 1.7.0 "What you lost"
### New
- **Items you dropped:** a new **Items** button in the recap lists everything you lost, with icons, counts, enchantments and durability on hover. Enchanted things come first, and stacks of the same item are added up.
- **Inside shulker boxes and bundles:** the list shows what was in them, so you know which box to run back for.
- **Countdown:** about how long your items stay on the ground, on the list and as a new line on the death HUD. It counts like the game does: 5 minutes, and only while that place is loaded.
- **Warning** above the hotbar when about a minute is left and you're not back yet.
- **Lost levels:** the list says which level you were.
- **`/db items`** shows the same list in chat, also for players without the mod. `/db items 3` is for an older death.
- **Settings:** Items you dropped (`showDrops`), Items warning (`itemsWarning`) and the HUD line (`hudShowItems`). All on by default; the HUD itself is still off until you turn it on.

### Improved
- The chat details and the copied text have the items too.
- Things with Curse of Vanishing are marked as gone, and with the keepInventory rule on nothing is listed.
- The saved deaths keep the items as well. Works together with 1.2.0 to 1.6.0 on the other side: they just don't show the list.

### Fixed
- The death marker could think you were back already if you stayed on the death screen for more than 5 seconds, and then never showed. Now it waits until you've respawned.

## 1.6.0 "What would have helped"
### New
- **What would have helped:** the tip under the recap now works out which protection would have made the biggest difference, and how much: "Fire Protection IV would have stopped 4.8❤ more." It uses the game's own numbers for a full set and only counts what your gear didn't already stop.
- It picks between Fire, Blast and Projectile Protection, Feather Falling, plain Protection, and simply wearing iron armor if you had none on.

### Improved
- When nothing would have made a real difference (the void, starving, tiny hits), you still get the old tip, like "Lava did 89% of the damage." The copied text has both.

### Fixed
- Nothing was broken in 1.5.0 that we know of. The tip is tested in a real game on every version.

## 1.5.0 "Only the creepers"
### New
- **Filter your death history by cause:** `/db history creeper` lists only the deaths by creepers. It looks at the killer, the weapon and the kind of damage, so `lava`, `sword`, `explosions` and `players` work too, and press Tab to pick from what killed you.
- **Filter button in the recap screen:** next to the **<** arrow. Click it to go from all deaths to only the ones by each killer; the arrows then stay within those.

### Improved
- The numbers in a filtered list are the same as in the full one, so `/db show 4` always opens the same death.

### Fixed
- Nothing was broken in 1.4.0 that we know of. The filter is tested in a real game on every version.

## 1.4.0 "Keeping count"
### New
- **Death stats:** `/db stats` shows your total deaths, your deaths since you joined, and your top 5 killers with how often each one got you.
- **Death count in the recap:** "Death number 12, 3 since you joined. Zombie killed you 5 times." It's in the recap screen, the chat hover and the copied text.
- The numbers are saved in the world folder next to the death history, so they're still there after a restart. Your saved deaths from before 1.4.0 are counted too (up to the number your history keeps).
- **Death count** setting on the Recap screen page (`showDeathCount`), on by default.

### Improved
- Compact mode hides the death count, like the tip and the gear.
- Works together with 1.2.0 and 1.3.0 on the other side: they just don't show the count.

### Fixed
- Nothing was broken in 1.3.0 that we know of. The stats are tested in a real game on every version.

## 1.3.0 "What you had on"
### New
- **Your gear in the recap:** the armor you wore and what you held in both hands when you died, as a row of icons above the table with a durability bar. Hover an icon for its name, enchantments and uses left.
- The gear is saved with your death history, so older deaths show what you had on back then. Deaths from before 1.3.0 have no gear row.
- It's also in the chat hover (so players without the mod see it) and in the copied text.
- **Gear** setting on the Recap screen page (`showGear`), on by default.

### Improved
- Compact mode hides the gear row too, so it still fits the most hits.
- 1.3.0 and 1.2.0 work together: a player on the older version just doesn't see the gear.

### Fixed
- Nothing was broken in 1.2.0 that we know of. The gear row is tested in a real game on every version.

## 1.2.0 for Minecraft 26.4 and 26.4.1
### New
- Ported to **26.4 and 26.4.1** on Forge, NeoForge and Fabric, with everything the 26.3 version has. The two can't join each other's worlds, so each has its own file.

## 1.2.0 "Make it yours"
### New
- **Fabric:** Death Breakdown now runs on Fabric 1.16.5, 1.18.2, 1.19.2, 1.20.1, 1.21.1, 1.21.11, 26.1.2, 26.2 and 26.3, with everything the Forge and NeoForge versions have. Needs [Fabric API](https://www.curseforge.com/minecraft/mc-mods/fabric-api). With [Mod Menu](https://www.curseforge.com/minecraft/mc-mods/modmenu) installed, its Config button opens the settings.
- **Colors:** every color the mod draws can be changed. Pick a preset (default, **colorblind** (made with colors that people with color blindness can tell apart), high contrast, soft, mono) or type a hex code like `#FF8800` for any single color.
- **Death marker:** marks the spot where you died with particles or a beam (a line straight up). Pick the particle (dust, flame, end rod, happy villager, heart, portal, crit), its size, the spacing, how long it stays, how far away you can see it, and whether it hides once you get back. Off by default.
- **Death HUD:** a small box in a corner showing what killed you, how far away the spot is and which way, and how long ago. Pick the corner, the offset, the size, the background darkness, which lines show, and a compact one-line mode. Off by default.
- **Sound** when the recap opens (book page, bell or experience pickup) with a volume setting. Off by default.
- **Recap screen layout:** turn the death message, the summary line, the legend and the row stripes on or off, add a dark panel behind the table, or use the compact mode to fit more hits. Move the death screen button to any corner, or turn it off.
- **Keys:** "Toggle death HUD" and "Toggle death marker" in Controls (not bound until you pick a key), next to K.
- **Update speed** setting for the HUD and the marker.

### Improved
- **The settings screen** has pages (General, Recap screen, Colors, Death marker, HUD, Sound), a **live preview** of the recap, the HUD and the marker, a **Reset to defaults** button, and Cancel / Save.
- Every setting is also in `config/deathbreakdown.properties`, grouped and explained. Your 1.1.0 file keeps working as it is, and the defaults look exactly like 1.1.0.
- A bad value in the file (like `markerSize=banana` or a color that isn't a hex code) gives a warning and uses the default. Numbers outside the range are moved into it.

### Fixed
- Nothing was broken in 1.1.0 that we know of. Every setting is now tested on every version (it works, a bad value falls back, and reset works).

## 1.1.0
### New
- **Death history:** your last 5 deaths are kept (set it from 1 to 20). Browse them with **<** and **>** in the recap screen, or `/db history` and click one. They're saved with the world, so they're still there after you leave, reload or restart.
- **Tip line** under the summary, for example "Lava did 80% of the damage." or "Your gear stopped 60% of the damage."
- **Copy as text:** a Copy button in the recap screen (and `[copy]` in chat for players without the mod, on 1.15+), ready to paste into Discord or a bug report.
- **Settings screen:** every option with a short explanation. Open it from the mod list's Config button or the recap screen's Settings button.
- **New commands:** `/db help`, `/db history`, `/db show <number>`, `/db copy`, and for ops `/db player <name>` to see another player's last recap.

### Improved
- The chat hover shows the newest 6 hits (older ones are summed up), so it always fits on the screen.
- Pressing K after leaving and rejoining a server brings back your saved recap.
- `/db reload` and the log say exactly what was wrong in the config file, and bad values fall back to the defaults. Your 1.0.0 settings are kept.
- The recap screen fits at big GUI scales and in small windows: the legend wraps between its entries and long names are shortened.

### Fixed
- The one-line chat summary after a death never appeared when you had the mod installed.
- The recap was lost when you left and rejoined, or reloaded a single-player world.
- The legend under the recap ran off both edges of the screen at GUI scale 4.
- The chat hover ran off the screen when you took 7 or more hits.
- `/deathbreakdown help`, `history` and the other commands showed nothing on servers with the `sendCommandFeedback` game rule turned off.
- Minecraft 1.21.11 and 26.x logged errors about the mod's resource pack info (NeoForge 26.x too).
- In the settings screen, the "Columns in the recap" label touched the buttons.

## 1.0.0
First release.
- Recap screen when you die: every hit from your last 10 seconds, one row each, with the final blow highlighted
- For each hit: who or what hit you (and with what), the damage type, the damage, and how much your armor, your enchantments and other things (Resistance, absorption hearts, shields) blocked, plus the health you had left
- Press **K** (or use `/deathbreakdown`) to open your last recap again
- Short chat summary after each death, with hover details. Players without the mod see it too.
- Config `config/deathbreakdown.properties`: time window, which columns to show, hearts or points, open on death, chat summary
- Forge 1.12.2 to 26.3 and NeoForge 1.20.1 to 26.3
