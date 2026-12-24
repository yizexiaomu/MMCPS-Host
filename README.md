# MMCPS Host · 多线程战役与 PvP 联机

**[下载 v0.1.0-dev 预发布版](https://github.com/yizexiaomu/MMCPS-Host/releases/tag/v0.1.0-dev)** · [MMCPS 主项目](https://github.com/yizexiaomu/MMCPS) · [English](README.en.md) · [实测记录](TESTS.md) · [构建与复测](BUILD.md)

**MMCPS Host 是 [MMCPS](https://github.com/yizexiaomu/MMCPS) 的客户端开房附属模组，可单独安装。** 房主在 Mindustry 桌面版主菜单开房，朋友可以一起研究科技、分头经营不同区块，也可以在赛普罗打双队或攻防战役。房主离开时，房间自动保存并关闭。

只需在房主的桌面客户端安装对应的 JAR。原版访客可以直接加入，安卓端可作为访客。需要房主下线后仍能运行的专用服，请使用 [MMCPS 服务端版](https://github.com/yizexiaomu/MMCPS)。

## 从安装到加入

1. 找到游戏主菜单显示的版本号。下表中只需导入一个文件。旧的 MMCPS 客户端助手已集成，建议在游戏模组列表中停用旧助手，避免混用不同版本的界面。
2. 在 **模组 → 导入模组 → 导入文件** 选择对应 JAR，重启游戏。若文件选择器只显示 ZIP，可把这个 JAR 的副本改为 `.zip`。不要解压，也不要导入源码包。
3. 在主菜单点 **主持战役 / PvP**。填写昵称和端口，选一个存档。第一次玩合作可选 **赛普罗** 或 **埃里克尔**，下次选 **继续上次战役**。两个星球共用同一个合作存档。
4. 进游戏后按 **Esc → 房间管理**，查看局域网地址和端口。朋友在 **加入游戏 → 添加服务器** 输入房主可达的 IP 和端口，例如 `192.168.1.20:6567`。本机回环地址 `127.0.0.1` 仅供主持人内部连接。
5. 玩完选择 **保存并关闭房间**。也可正常退出对局，等提示房间已关闭再结束游戏。不要直接结束进程。

| 游戏版本 | 下载对应的 JAR |
| --- | --- |
| 154 至 160.8，含 157.4、160.5、160.8 | [MMCPS-Host-0.1.0-dev-154-160.8.jar](https://github.com/yizexiaomu/MMCPS-Host/releases/download/v0.1.0-dev/MMCPS-Host-0.1.0-dev-154-160.8.jar) |
| 147 至 153 | [MMCPS-Host-0.1.0-dev-147-153.jar](https://github.com/yizexiaomu/MMCPS-Host/releases/download/v0.1.0-dev/MMCPS-Host-0.1.0-dev-147-153.jar) |
| 140 至 146 | [MMCPS-Host-0.1.0-dev-140-146.jar](https://github.com/yizexiaomu/MMCPS-Host/releases/download/v0.1.0-dev/MMCPS-Host-0.1.0-dev-140-146.jar) |

分包适配不同版本的模组加载限制。房主和访客应使用相同游戏版本。未装本模组的原版访客也能加入，使用聊天指令和原版弹窗。装了内容模组时，双方均需启用同一套内容及版本。房主的隐藏类辅助模组不会被当成房间内容重复加载。安卓端可作为访客，包内包含访客界面的 DEX，当前版本仅支持桌面端主持。

默认使用游戏端口，通常为 **6567**。跨网络联机需要能到达房主同一端口的 TCP 和 UDP，可以使用已有的虚拟局域网或端口映射。模组不提供穿透、中继或 Steam 好友邀请。请仅向可信玩家分享地址。

![Mindustry 桌面客户端的主持战役与 PvP 界面](host-zh.png)

## 房间里能做什么

| 操作 | 入口或示例 |
| --- | --- |
| 看星球、研究科技 | 桌面按 **N** 和 **J**。无助手用 `/planetmap`、`/tech`、`/research conveyor`。科研默认全员可投，消耗房间的资源 |
| 授予管理权限 | 房主输入 `/campwho` 查询玩家，`/camprole set 玩家名 admin` 授予房间管理权限，`/camprole set 玩家名 player` 恢复普通权限。该权限组不改原版管理员名单 |
| 保存、调速与暂停 | `/campsave`、`/speed 2`、`/speed pause`、`/speed resume`。有原版访客时建议使用 1 倍速 |
| 并行区块 | **N → 并行区块** 或 `/multi`。房主可开放区块、设主区、调上限、指定集合地点 |
| 运输与发射 | `/camproute menu`、`/camplaunch`。遵循所用游戏版本、星球科技、区块解锁和库存条件 |
| 性能、休眠和备份 | `/campops`、`/campperf`、`/camplife list`、`/campbackup list serpulo 170`。区块编号以当前版本为准 |
| 语言 | `/lang zh`、`/lang en`、`/lang auto` |
| PvP | `/war` 管理对战，`/war save` 保存，`/war flights` 查看在途部队与预警 |

### 两个人分开玩

房主在赛普罗依次输入 `/multi on` 和 `/multi open erekir`。要去埃里克尔的玩家输入 `/multi join erekir`，另一人留在原区。开放区块不强制移动玩家。用 `/multi home erekir` 更改新玩家的到达区，`/multi off home` 将所有人集合到主区并关闭并行。需要指定集合星球和区块时可用 `/multi off erekir 10`。

默认使用进程内多线程。每个额外活动区块有独立世界和更新线程，事务、成员、科研和区际结算由房间统一处理。并行上限默认 4，最多 12，实际承载量取决于房主的处理器、内存和内容模组。不要一开始就拉满。可通过 `/campprocess mode process` 让后续新分区使用本机独立 JVM，`/campprocess mode thread` 切回。重开时保留设置。独立进程需要游戏运行时有可执行的 Java，使用同一份桌面游戏和模组，不连接远程节点。

### 赛普罗全球 PvP

**新建双队战役** 在同一随机区块给两队分配远距离出生点。**新建攻防战役** 从零号地区出发，双方分别扮演战役进攻方与原有守军。对战与合作存档分开。新建下一场后，**恢复上次对战** 指向最新对局。建议需要保留两场可选对局时使用不同存档位。

`/war` 可查看阵营、科技、发射条件和远征设置。双队联合强攻可用 `/war exp attacksize unlimited` 解除该类强攻的单批数量限制，仍需拥有实际可调兵力。可选设置包括 `/war exp points 128`、`/war exp firstcd on`、`/war exp travel 30`、`/war exp warning 10`。这组示例把每批兵力上限设为 128 点，开启首波增援冷却，并设置 30 秒航程和 10 秒预警。用 `/war exp` 核对当前配置。

## 存档和备份

在游戏数据目录的 `mmcps-host/room-1` 至 `room-3` 中，每个目录代表一个存档位。普通 Windows 版通常在 `%APPDATA%\Mindustry\mmcps-host\`，便携版和 Steam 以各自游戏数据目录为准。

- `campaign/` 保存合作区块及共享进度，`.history/` 存放区块历史版本。
- `campaign-pvp/` 按对局保存地图和阵营、远征状态。
- `settings.bin` 等文件记录科技、房间配置与最近对局。备份前关房，复制整个 `room-N` 文件夹。单个 `.msav` 无法完整还原房间。
- 新模组不会自动接管个人单人战役、旧 MMCPS 专用服存档或正在进行的普通地图。保留原版主持方式。跨版本或改内容模组前先做完整备份，PvP 用创建对局时的版本恢复。

## 来源

从 [MMCPS](https://github.com/yizexiaomu/MMCPS) 的 0.1.4-dev3 代码分出，基线提交 [`1002b2b`](https://github.com/yizexiaomu/MMCPS/commit/1002b2b9bd41dc8c00f8197a052be210cf4e235a)。新项目独立构建，模组 ID 为 `mmcps-host`。遵循 [GPLv3](LICENSE)。不含 Mindustry 游戏本体或第三方内容模组。
