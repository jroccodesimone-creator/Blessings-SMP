# Blessings (Paper 1.21.11)

## Build
Requires JDK 21 and Maven.

    mvn clean package

Drop `target/Blessings-1.0.0.jar` into your server's `plugins/` folder.

## Icons (resource pack)
`Blessings-ResourcePack.zip` gives every blessing and curse its own vanilla-style 16x16 pixel-art icon (on the items and in the menus).
Host the zip somewhere with a direct download link, then either:
- fill in `resource-pack.url` and `resource-pack.sha1` in `plugins/Blessings/config.yml`, or
- set `resource-pack` and `resource-pack-sha1` in `server.properties`.
SHA-1 of the zip shipped with this build: cbb51f7d441d21dac947503062e2f514e153ebc3
Without the pack everything still works, items just look like their vanilla fallback materials.

## Rules
Blessings
- Every player starts with 1 random blessing (first join only). Max 2 blessings (two slots).
- Killing a player steals one of their blessings. If you can't take it (slots full, you already hold it,
  or Recklessness vs Vitality) it drops as a glowing item.
- Right-click a blessing item to redeem it. If both slots are full, a menu lets you pick which one to replace;
  the replaced blessing comes back to you as an item.
- Dying loses all held blessings.
- `/blessings withdraw <1|2>` (or click a blessing in the menu) turns it into a tradeable item.
- `/blessings swap` swaps slot 1 and slot 2.

Reroll
- `/blessings reroll [slot]` replaces a blessing with a new random one and lifts any curse. No cooldown.
  (Set `reroll.command-enabled: false` in config.yml to make the Reroll Totem the only way to reroll.)
- **Reroll Totem** (craftable): right-click it to reroll; with two blessings a menu asks which one. Consumed on use.
  Recipe (D = diamond, G = golden apple, T = totem of undying):

        D G D
        G T G
        D G D
- 3% chance of a curse per reroll. Curses stay after death, can't be stolen, and only a reroll removes them.
- A reroll can't fill an empty second slot - that only comes from kills or trades.

## The 12 blessings
Swiftness (Speed I) | Prospector (Haste I + Hero of the Village I) | Leaper (no fall damage) |
Phantom (permanent invisibility; below 5 hearts: full invisibility incl. armor for 15s, 2 min cooldown) |
Fire Walker (Fire Resistance) | Sea Born (Water Breathing + Dolphin's Grace) | Vitality (+3 hearts) |
Lifeblood (Regeneration for 15s after every kill) | Resilience (Resistance I) | Berserker (+2 attack damage) |
Longarm (+1 block reach) | Fortune (Luck II)

## The 3 curses (each trades something for a power)
- Recklessness: -3 hearts, permanent Strength III. You can't hold Vitality (an existing Vitality is returned as an item).
- Famine: permanent Hunger, permanent Speed III.
- Bloodthirst: permanent Weakness I. Every player kill grants a permanent heart, stacking up to 20 hearts total.
  The hearts are lost on death or when the curse is removed. (`bloodthirst.player-kills-only: false` makes mobs count too.)

## Commands
/blessings - open the menu | /blessings info | list | withdraw <1|2> | swap | reroll [1|2]
/blessings admin give <player> <blessing> [slot] | item <player> <blessing> | curse <player> <curse|none> | clear <player> | reload

Permissions: blessings.use (default true), blessings.admin (op), blessings.reroll.bypass (op, skips the optional reroll cost).
Everything tunable is in config.yml. Player data lives in each player's persistent data container.
