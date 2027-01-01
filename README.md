# Sprinkle SMP (Fabric, Minecraft 26.3)

Server-side only: friends join with normal Minecraft.
**Status: the money logic is tested; the Minecraft code has never been compiled or run.**

## Build the jar (no coding tools needed)
1. Make a GitHub repository and upload everything in this folder, including the hidden `.github` folder.
2. Open the Actions tab. The "build" run compiles it.
3. Download `sprinklesmp-jar` from the run and take the jar that does not end in `-sources`.
If the run fails, copy the red error lines back to Claude.

Or on a computer with JDK 25 and Gradle 9.7.1: `gradle build`, jar appears in `build/libs`.

## Run it
1. Install a Fabric server for 26.3 (Loader 0.19.5 or newer).
2. Put the jar and Fabric API for 26.3 in `mods/`.
3. Start it, join, run `/setspawn` (needs op), then `/menu`.

Data is saved to `sprinklesmp.json` in the world folder. Back it up.

## Commands
| Area | Commands |
|---|---|
| Money | /bal /pay /baltop /daily /sell [all] /worth |
| Shops | /shop [search] (nearly every item), /shardshop (spawners, 10 shards per minute online), /enchants |
| Auction | /ah, /ah sell <price>, /ah search <item> |
| Orders | /orders, /orders create <amount> <priceEach> (hold the item), /claim |
| Homes | /sethome /home /homes /delhome (5 max) |
| Travel | /rtp /spawn /back /tpa /tpahere /tpaccept /tpdeny |
| PvP | /bounty <player> <amount> /stats /killtop, 15s combat tag |
| Teams | /team create, invite, join, leave, home, sethome, pvp, chat |

Prices are in `core/Prices.java`, spawners in `core/Spawners.java`.
