# MMCPS Host 0.1.0-dev · 实测记录 / Verification

在 Windows、JDK 17 上用原版桌面游戏 JAR 启动两个隔离的 SDL 客户端，分别扮演房主和访客。房主通过主菜单上的按钮开房。双方走游戏的 TCP/UDP 连接，没有启动独立的 Mindustry 专用服。每组都验证房主和访客权限、两人同时进入、房主离开后访客断开、同端口重开和访客重连。

The test runner launched two isolated desktop clients on a Windows PC with JDK 17. The host used the actual menu button and the guest joined over loopback. Each scenario checked both roles, disconnect, restart on the same port and reconnection. No dedicated server binary was involved.

| 游戏 / Build | 通过的场景 / Passed scenarios | 组数 / Cases |
| --- | --- | --- |
| 140 | 合作、分区和集合 / Co-op, split and regroup | 1 |
| 147 | 原版攻防及恢复 / Siege and restore | 1 |
| 157.4 | 合作、双队、点击科技树、饱和火力 3.3.3.2 / Co-op, duel, research UI, content mod | 4 |
| 160.5 | 原版攻防、饱和火力 3.4.6.6 / Siege, content mod | 2 |
| 160.8 | 合作、双队、原版访客科研、双方装模组、端口占用、本地独立进程、英文界面 / Co-op, duel, stock guest research, modded peer, busy port, local worker JVM, English UI | 7 |

**15 组通过，共 30 次成功开房和关闭。** 端口占用场景额外验证了被拒绝的首次尝试不会创建合作战役地图。每次正常关房后检查了以本模组隔离加载器作为上下文的活动线程，均为空。此检查不能证明所有第三方模组都没有资源泄漏。

**15 scenarios passed, with 30 successful room starts and stops.** An additional attempt on a busy port was rejected before the campaign map was created. The harness found no surviving threads with the isolated mod loader as their context after each close. This check does not constitute a general memory-leak test.

## 实测细节 / Observations

- 房主在埃里克尔、访客在赛普罗时，两边各有一名存活玩家。集合后，两人在同一区块。双端装模组时，普通访客可打开只读星球地图。仅房主安装时，原版访客能通过聊天指令和原版菜单操作。
- 157.4 的房主通过科技树确认投入，160.8 的原版访客通过 `/research conveyor` 投入。两组均实际采铜，先验证只读限制，再从共享库存扣除 5 铜解锁传送带。双方都收到科技，重开后仍解锁。房主本地单人科技的解锁值保持为假。
- 双队和攻防模式下，两人分别进入黄队和红队，能在保存后恢复原对局的初始区块。160.8 的独立进程测试检查了额外 JVM 启动回报和玩家进出分区。
- 饱和火力两组测试均由两端加载相同归档，验证了开房、加入、分区、集合和恢复。原模组存在部分素材或字段警告。测试没有遍历全部建筑、星球和脚本。
- 英文环境验证了主持和房间管理按钮。安卓部分仅校验了 DEX 文件结构、校验和、入口与类清单，未在实体手机上运行本版本。

One player stayed on Serpulo while the other visited Erekir. Research tests mined copper in-game, checked the read-only policy, spent five copper on a conveyor and confirmed both clients retained the shared unlock after reopening without changing the host's single-player unlock. PvP tests covered opposing teams and match recovery. The process test observed an actual local worker JVM. Both content-mod combinations completed the room lifecycle, with some upstream asset or field warnings.

## 范围 / Limits

同机双客户端测试没有覆盖跨公网、Steam 邀请、安卓真机、所有游戏小版本、长时间满载、完整战役通关或大规模 PvP 平衡。分包覆盖范围是加载器版本分档，表中列出实际运行的样本。

These were same-machine integration tests. Public Internet connectivity, Steam invites, physical Android devices, every intermediate game build, prolonged peak load, a full campaign and large-scale PvP balance remain unverified. Android checks covered DEX structure and class membership only.

运行 [构建与测试](BUILD.md) 中的场景后，可用 `python tests/report.py` 检查全套日志和 JAR 的 SHA-256 是否匹配。交付目录的 `verification.json` 只保留版本、测试场景和包校验值等摘要，不含玩家标识。
