# MMCPS Host · Multithreaded Campaign and PvP

**[0.1.1-dev2 · Download pre-release](https://github.com/yizexiaomu/MMCPS-Host/releases/tag/v0.1.1-dev2)** · [MMCPS](https://github.com/yizexiaomu/MMCPS) · [简体中文](README.md) · [Test results](TESTS.md) · [Build and test](BUILD.md)

**MMCPS Host is a standalone client add-on to [MMCPS](https://github.com/yizexiaomu/MMCPS).** Host your current campaign from the desktop pause menu, or start a separate room or planetary PvP match from the main menu. Friends can research together or play in separate sectors at the same time. Leaving saves the room and disconnects everyone.

Only the desktop host needs this mod. Stock clients and Android guests can join. For a dedicated server that stays online when the host leaves, use [MMCPS](https://github.com/yizexiaomu/MMCPS).

## Quick start

1. Match your game build to **one** JAR below. Remove the previous Host JAR and disable the old MMCPS companion if installed. This mod includes its controls.
2. Open **Mods → Import Mod**, choose the JAR and restart. If your file picker requires ZIP, rename a copy of the JAR to end with `.zip`. Do not unpack the mod or import the source archive.
3. Open a single-player campaign sector with a live core. Press **Esc → Host Multiplayer Game**, enter a name and port, leave **Host this campaign with MMCPS** checked and press **Host**. Uncheck it for vanilla hosting.
4. Press **Esc → Manage room** for the LAN address, manual save and player management. Friends enter the reachable host address and port in **Join Game → Add Server**, for example `192.168.1.20:6567`. The host connects to its own room automatically.
5. Use **Save and close room** or leave normally. Wait for **Campaign updated** before opening a sector again. The room closes to the main menu.

![Hosting a single-player sector from the pause menu](current-en.png)

For a separate save or a PvP match, select **Host campaign / PvP** on the main menu. Pick one of three slots and start or resume a campaign or match. These slots remain independent of your single-player campaign.

| Game builds | Download JAR |
| --- | --- |
| 154 through 160.8 | [MMCPS-Host-0.1.1-dev2-154-160.8.jar](https://github.com/yizexiaomu/MMCPS-Host/releases/download/v0.1.1-dev2/MMCPS-Host-0.1.1-dev2-154-160.8.jar) |
| 147 through 153 | [MMCPS-Host-0.1.1-dev2-147-153.jar](https://github.com/yizexiaomu/MMCPS-Host/releases/download/v0.1.1-dev2/MMCPS-Host-0.1.1-dev2-147-153.jar) |
| 140 through 146 | [MMCPS-Host-0.1.1-dev2-140-146.jar](https://github.com/yizexiaomu/MMCPS-Host/releases/download/v0.1.1-dev2/MMCPS-Host-0.1.1-dev2-140-146.jar) |

Use the same game build and enabled content mods on both sides. Stock guests can use chat commands and native menus. Installing the mod also gives guests the map and research controls. Android includes guest controls only. Desktop hosting requires a game installation with a loadable desktop JAR.

The game port is normally 6567. Both TCP and UDP must reach the host. Use an existing virtual LAN or port forwarding if needed. There is no built-in public relay, NAT traversal or Steam invite support. Share the address only with trusted players.

![Host campaign and PvP on the Mindustry desktop client](host-en.png)

## Play and manage

| Feature | Controls and examples |
| --- | --- |
| Shared research and travel | **J** for the tree, **N** for the planet. Stock guests use `/tech`, `/research conveyor` and `/planetmap`. Research draws from the room's inventory. |
| Roles | Check `/campwho`. The host can grant a room role with `/camprole set Name admin` and remove it with `/camprole set Name player`. Room roles are separate from the game's admin list. |
| Save, pause and speed | `/campsave`, `/speed pause`, `/speed resume`, `/speed 2`. Use normal speed with stock guests for best results. |
| Logistics and administration | `/camproute menu`, `/campops`, `/campperf`, `/camplife list`, `/campbackup list serpulo 170`. Sector IDs may differ by build. |
| Localization | `/lang en`, `/lang zh`, `/lang auto`. |
| PvP | `/war` opens team, launch and expedition controls. Use `/war save` and `/war flights` to save and check shipments. |

From Serpulo the host can run `/multi on` and `/multi open erekir`. One player can then use `/multi join erekir` while the other stays on Serpulo. Set arrivals with `/multi home erekir`. Regroup with `/multi off home` or choose a particular sector with `/multi off erekir 10`.

Each active secondary sector normally runs on its own simulation thread. The host coordinates membership, research, transfers and persistent state. The default active sector limit is 4 and the configurable maximum is 12. Start small and monitor resource usage. Use `/campprocess mode process` to start new or woken sectors in local worker JVMs, or `/campprocess mode thread` to restore the default. Workers require a runnable Java executable and reuse the desktop game and mod. Remote nodes are disabled.

**Duel** places two teams far apart on a random starting sector. **Siege** starts at Ground Zero with an attacker and a player-controlled campaign defender. Each save slot tracks its latest match separately from co-op. Start different matches in separate slots to keep them selectable. `/war exp` shows expedition rules. Options include `/war exp attacksize unlimited` for duel assaults, `/war exp points 128`, `/war exp firstcd on`, `/war exp travel 30` and `/war exp warning 10`. Forces must still exist at their source bases.

## Mod compatibility and save diagnostics

In 0.1.1-dev2 the planet map explains why a sector cannot open. Administrators can use `/campmods` or **Mod diagnostics** to review findings. Historical mod IDs alone no longer block a save. A removed utility or merged mod can be absent if the content registry, custom entity names and custom chunk readers still resolve. No manual resave is required in that case.

A missing dependency lists the mod ID when available and examples of unresolved content. An installed mod with changed content gets a separate compatibility message. An invalid or incomplete save, a missing file, unreadable sector metadata, unsupported format, wrong sector ID and disk errors have different messages. Preserve the original files and check the matching backup before any repair.

The registry may include unused entries. Unresolved names are protected conservatively because inventories, plans and opaque data may reference them. Registry checks cannot validate arbitrary mod scripts or private serialization formats. Network peers still need matching game builds and content mods.

## Backups

**Current campaign.** Before hosting, the game saves the open sector. MMCPS starts a local room from copies of your campaign maps and research, then reconnects you as host. A brief loading screen is expected. The game build and content mods must match. A room save or `/campsave` is a checkpoint in the working copy. On normal close, the mod writes changed maps, sector inventories, research and campaign progress back to the host's original profile. No manual save import is needed.

The game keeps the original sector files under `saves/` and campaign settings in `settings.bin`. The last two successful writebacks keep their previous versions of changed files and settings in `mmcps-host/current/run-*/before/`. A restart with the mod enabled attempts to roll back an interrupted writeback. If an original map changed during hosting, the mod refuses to overwrite it. Keep the indicated working directory and the original profile if an error occurs. A process kill during play can lose room progress. Back up the complete profile before trying a development build.

**Main-menu rooms.** Each independent slot lives under `mmcps-host/room-1` through `room-3` in the game's data folder. A typical Windows location is `%APPDATA%\Mindustry\mmcps-host\`. Steam and portable installs may use a different data directory. Close the room and copy the complete slot folder, including `campaign/`, `campaign-pvp/`, `settings.bin` and hidden metadata. One map file cannot restore the entire room. Keep a backup before changing game builds or content mods. Resume PvP using the build that created it.

The pause-menu option applies to offline campaign sectors only. Dedicated server data and non-campaign maps are outside this workflow.

Based on [MMCPS](https://github.com/yizexiaomu/MMCPS) 0.1.4-dev3, commit [`1002b2b`](https://github.com/yizexiaomu/MMCPS/commit/1002b2b9bd41dc8c00f8197a052be210cf4e235a). Mod ID `mmcps-host`. [GPLv3](LICENSE). The game and third-party content mods are not bundled.
