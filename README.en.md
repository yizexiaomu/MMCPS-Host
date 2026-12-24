# MMCPS Host · Multithreaded Campaign and PvP

**[Download v0.1.0-dev pre-release](https://github.com/yizexiaomu/MMCPS-Host/releases/tag/v0.1.0-dev)** · [MMCPS](https://github.com/yizexiaomu/MMCPS) · [简体中文](README.md) · [Test results](TESTS.md) · [Build and test](BUILD.md)

**MMCPS Host is a standalone client add-on to [MMCPS](https://github.com/yizexiaomu/MMCPS).** Open a shared campaign or planetary PvP match from the Mindustry desktop main menu. Friends can research together or play in separate sectors at the same time. Leaving saves the room and disconnects everyone.

Only the desktop host needs this mod. Stock clients and Android guests can join. For a dedicated server that stays online when the host leaves, use [MMCPS](https://github.com/yizexiaomu/MMCPS).

## Quick start

1. Match your game build to **one** JAR below. Disable the old MMCPS companion if installed. This mod includes its controls.
2. Open **Mods → Import Mod**, choose the JAR and restart. If your file picker requires ZIP, rename a copy of the JAR to end with `.zip`. Do not unpack the mod or import the source archive.
3. Select **Host campaign / PvP** on the main menu. Enter a name and port, choose one of three save slots and select Serpulo, Erekir, New duel or New siege. Use **Continue campaign** or **Resume last match** to reopen a game.
4. Press **Esc → Manage room** for the LAN address, manual save and player management. Friends enter the reachable host address and port in **Join Game → Add Server**, for example `192.168.1.20:6567`. The host connects to its own room automatically.
5. Use **Save and close room** or leave normally. Wait for the room to close before quitting the application.

| Game builds | Download JAR |
| --- | --- |
| 154 through 160.8 | [MMCPS-Host-0.1.0-dev-154-160.8.jar](https://github.com/yizexiaomu/MMCPS-Host/releases/download/v0.1.0-dev/MMCPS-Host-0.1.0-dev-154-160.8.jar) |
| 147 through 153 | [MMCPS-Host-0.1.0-dev-147-153.jar](https://github.com/yizexiaomu/MMCPS-Host/releases/download/v0.1.0-dev/MMCPS-Host-0.1.0-dev-147-153.jar) |
| 140 through 146 | [MMCPS-Host-0.1.0-dev-140-146.jar](https://github.com/yizexiaomu/MMCPS-Host/releases/download/v0.1.0-dev/MMCPS-Host-0.1.0-dev-140-146.jar) |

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

## Backups

Each room lives under `mmcps-host/room-1` through `room-3` in the game's data folder. A typical Windows location is `%APPDATA%\Mindustry\mmcps-host\`. Steam and portable installs may use a different data directory. Close the room and copy the complete slot folder, including `campaign/`, `campaign-pvp/`, `settings.bin` and hidden metadata. One map file cannot restore the entire room. Keep a backup before changing game builds or content mods. Resume PvP using the build that created it.

The mod creates separate room saves. It does not automatically import or replace single-player campaigns, existing dedicated server data or vanilla hosting.

Based on [MMCPS](https://github.com/yizexiaomu/MMCPS) 0.1.4-dev3, commit [`1002b2b`](https://github.com/yizexiaomu/MMCPS/commit/1002b2b9bd41dc8c00f8197a052be210cf4e235a). Mod ID `mmcps-host`. [GPLv3](LICENSE). The game and third-party content mods are not bundled.
