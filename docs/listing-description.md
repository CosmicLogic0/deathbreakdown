![Death Breakdown](https://raw.githubusercontent.com/CosmicLogic0/deathbreakdown/main/docs/images/header.png)

**Stop guessing. See exactly what killed you.**

**Forge · NeoForge · Fabric · Paper plugin**

You die, and the death message says "slain by Skeleton". But you were also on fire, fell off a ledge and got clipped by a creeper first. What actually happened? **Death Breakdown shows you, hit by hit.**

---

🧩 **Works with modded mobs, weapons and damage types too.**

## ▶️ How to use
1. Install it (on the server too, if you play multiplayer). No setup needed.
2. Die. The recap opens by itself on the death screen (or click **☠ Death Breakdown** in the corner).
3. Point at a row for every number. Press **K** any time to see it again, and **<** / **>** to look at your last few deaths.

## 🔥 What it does

### 💀 A recap the moment you die
A clean screen opens on the death screen with **every hit from your last 10 seconds**, oldest at the top and the **final blow** highlighted at the bottom.

### 🗡️ Who or what hit you
The mob, player, arrow, block or effect, plus the **weapon** they were holding ("Zombie (Iron Sword)", "Skeleton (Arrow)").

### 🔥 What kind of damage
Melee, arrow, fire, lava, fall, explosion, magic, poison, wither, drowning and more. Modded damage gets a readable name too.

### 🛡️ What your armor and enchantments blocked
Every row shows how much your **armor** stopped and how much your **enchantments** (Protection, Blast/Fire/Projectile Protection, Feather Falling) stopped, **separately**. Resistance, absorption hearts and shields get their own column.

### ❤️ How close it was
See your health after every hit, and a one-line summary like *"Killed by Skeleton (Bow): 11❤ in 4 hits. Stopped: armor 3❤, enchants 1❤. Most damage: Lava."*

### 🔁 Open it again anytime
Press **K** to reopen your last recap, or use the **☠ Death Breakdown** button on the death screen.

### 📜 Your last few deaths *(new in 1.1.0)*
Your **last 10 deaths** are kept, even after you leave, reload or restart. Flip through them with **<** and **>**, or list them with `/db history` and click one. Filter them by what killed you: `/db history creeper`, or the filter button in the recap screen. **All your deaths in one screen:** the **List** button shows every saved death. Search by killer, weapon or something you dropped (which death had my diamonds?), sort them, and **pin** the ones you want to keep. In chat: `/db find diamond`, `/db pin` and `/db pins`. Settings keep up to 50 deaths, plus 10 pinned ones.

### 🎒 What you had on *(new in 1.3.0)*
Your armor and both hands as a row of icons, with durability bars. Hover an icon for its enchantments and uses left.

### 📊 Your death stats *(new in 1.4.0)*
*"Death number 12, 3 since you joined. Zombie killed you 5 times."* `/db stats` shows your totals and your top 5 killers.

### 🎒 What you lost *(new in 1.7.0)*
The **Items** button (or `/db items`) lists everything you dropped, with counts and enchantments, and even what was inside your shulker boxes. A countdown shows about how long your items stay on the ground, and you get a warning above the hotbar when a minute is left. It also tells you which level you lost.

### 📣 Show it to your friends
`/db share`, or the **Share** button in the recap, shows your death to everyone on the server: one line in chat, and a click opens the whole recap. `/db share Steve` shows it only to Steve. It never says where you died, and what you dropped is left out, so nobody runs for your loot. `/db shared` lists what others shared.

### 📊 Statistics
**List** and then **Statistics** shows your deaths as charts: what killed you, which kinds (mobs, falls, explosions...) and the last 14 days. Next to them: how long you've been alive, your longest life, how often you die on average, the biggest hit you ever took and the most items you lost at once. In chat: `/db stats` and `/db stats killers`.

### 😮‍💨 While you're still alive
`/db now` looks at your last seconds before it's too late: what hit you and how often, what your gear stopped, and *"At this pace you have about 6 seconds left."* When you get out of a fight with almost no health, one line tells you what nearly got you: *"Close call! 1.5❤ left after Creeper."* Hover it for the whole fight, or type `/db close` later. `/db stats` counts your close calls. You can turn the message off or pick how many hearts count.

### 💓 How your health went down
The **Health** button draws your last seconds as a graph: your health, your gold hearts, a line for every hit and green where you healed. Hover it to see what happened at that moment. It also says it in one line, like "From 10❤ to 0 in 4.2 seconds. You got 3❤ back on the way.", or that you were too hungry to heal. `/db health` shows the same in chat.

### 🧪 Your potion effects
The recap shows every effect you had when you died, with its level and the time left: green helped, red hurt. Hover one to read what it does. The ones that ran out in your last seconds are there too, and you get a tip like *"Your Fire Resistance ran out 2.4s before you died."* or *"You had a Totem of Undying, but not in your hand."* `/db effects` shows them in chat.

### 💡 What would have helped *(new in 1.6.0)*
It works out which protection would have made the biggest difference: *"Fire Protection IV would have stopped 4.8❤ more."* If nothing would have, you get one line that sums it up instead: *"Lava did 80% of the damage."* or *"Your gear stopped 60% of the damage."*

### 📋 Copy it *(new in 1.1.0)*
The **Copy** button puts the whole recap on your clipboard as text, ready for Discord or a bug report.

### 🖥️ Works on servers
Put it on the server too and players with the mod get the full screen. Players without it can still join and get the recap in chat, with every hit in the hover text.

### ⚙️ Settings screen *(new in 1.1.0)*
Click **Config** in the mod list (on Fabric, with [Mod Menu](https://www.curseforge.com/minecraft/mc-mods/modmenu)) or **Settings** in the recap to change everything with a short explanation for each option: the time window (5–60 seconds), which columns you see, hearts or health points, whether it opens by itself, the chat summary, the tip line and how many deaths are kept. It's all saved in `config/deathbreakdown.properties`.

## 🎨 Make it yours *(new in 1.2.0)*

### 🌈 Your colors
Change **every color** the mod draws: pick a preset (default, **colorblind**, high contrast, soft, mono) or type a hex code like `#FF8800` for any single color. The colorblind preset uses colors that people with color blindness can tell apart.

### 📍 Death marker
Mark the spot where you died with **particles** or a **beam** straight up. Pick the particle (dust, flame, end rod, heart and more), its size and spacing, how long it stays, how far away you see it, and whether it hides once you're back. Off by default.

### 🧭 Death HUD
A small box in the corner of your choice: what killed you, **how far away the spot is and which way**, and how long ago. Set the corner, offset, size, background and which lines show, or use the one-line compact mode. Off by default.

### 🔔 Sound, layout and keys
A sound when the recap opens (with volume), a compact recap layout, panel and stripes on or off, the death screen button in any corner, and keys to toggle the HUD and the marker.

### ⚙️ Settings screen with a live preview
Every option is on a page (General, Recap screen, Colors, Death marker, HUD, Sound) with a **live preview** and a **Reset to defaults** button. Nothing changes unless you want it to: the defaults look exactly like before, and your old config keeps working.

## 🎮 Controls
| Key | What it does |
|---|---|
| **K** | Open your last death recap |
| *(not set)* | Toggle the death HUD / the death marker (pick a key in Controls) |
| **Scroll** | Scroll when there are lots of hits |
| **Hover a row** | Every detail about that hit |

Change the key in Options → Controls → Key Binds.

| Command | What it does |
|---|---|
| `/db` (or `/deathbreakdown`) | Your last recap |
| `/db history` | Your last deaths, click one to open it |
| `/db show <number>` | Open one from the history (1 = newest) |
| `/db history <cause>` | Only deaths by that cause, like `creeper`, `lava` or `players` |
| `/db find <words>` | Deaths by killer, weapon or something you dropped, like `diamond` |
| `/db pin`, `/db unpin`, `/db pins` | Keep a death when newer ones push the others out, stop keeping it, list the kept ones |
| `/db items` | Everything you dropped (add a number for an older death) |
| `/db health` | How your health went up and down before you died |
| `/db effects` | The potion effects you had, and the ones that had just run out |
| `/db now` | While you're alive: what just hit you and how long you'd last |
| `/db close` | Your last close call again |
| `/db share` | Show your last death to everyone (add a player's name, or a number for an older death) |
| `/db shared` | The deaths others shared, click one to open it |
| `/db stats` | Your total deaths, top killers, records and close calls |
| `/db stats killers`, `kinds` or `days` | A chart of what killed you, which kinds of death, or the last 14 days |
| `/db copy` | Copy your last recap as text |
| `/db help` | All of this, in game |
| `/db player <name>` | Another player's last recap (ops) |
| `/db reload` | Reload the config and show anything that was wrong in it (ops) |

## 📦 Requirements
- **Forge:** Minecraft 1.12.2 to 26.4.1
- **NeoForge:** Minecraft 1.20.1 to 26.4.1
- **Fabric:** Minecraft 1.16.5, 1.18.2, 1.19.2, 1.20.1, 1.21.1, 1.21.11, 26.1.2, 26.2, 26.3, 26.4 and 26.4.1, with [Fabric API](https://www.curseforge.com/minecraft/mc-mods/fabric-api) (required). [Mod Menu](https://www.curseforge.com/minecraft/mc-mods/modmenu) is optional: it adds the Config button.
- **Paper:** get the plugin version here: [Death Breakdown Plugin](https://www.curseforge.com/minecraft/bukkit-plugins/death-breakdown-plugin)
- Pick the file for your Minecraft version and loader on the Files tab.
- Install it on the **client** for the recap screen, and on the **server** so the server can record your hits. Singleplayer just works.

Source and bug reports: https://github.com/CosmicLogic0/deathbreakdown

---

## ❤️ Support the mod
![Help keep this mod alive](https://raw.githubusercontent.com/CosmicLogic0/deathbreakdown/main/docs/images/donate.png)

Death Breakdown is free. Donations keep the mod up to date with fixes, new Minecraft versions and new features. [Donate with PayPal](https://www.paypal.com/paypalme/DylanEMason) - any amount helps. Thank you!

---

## 🎮 Play on the creator's server
**Logic Survival** (`play.logicsurvival.fyi`) is the survival server run by the maker of this mod. Death Breakdown does **not** add it (or anything else) to your Multiplayer server list. Add it yourself if you'd like to visit.
