# MMCPS Host 0.1.1-dev2 · 实测记录 / Verification

在 Windows 和 JDK 17 上运行五个版本的 Mindustry 桌面客户端。测试通过隐藏 SDL 窗口中的真实按钮开房。房主与访客使用独立的临时数据目录，走本机 TCP 和 UDP，没有使用专用服程序。原版主持开关测试只启动房主，其余场景包括两名玩家。

The harness ran five desktop game builds on Windows with JDK 17. It clicked the in-game buttons in hidden SDL windows with separate temporary profiles. Guests joined over loopback. Vanilla toggle checks used one client. The remaining scenarios used a host and a guest. No dedicated server binary was involved.

| 版本 / Build | 当前战役 / In campaign | 主菜单独立房间 / Separate rooms | 组数 / Cases |
| --- | --- | --- | --- |
| 140 | 从战役开房、取消勾选走原版 / Host, vanilla toggle | 合作 / Co-op | 3 |
| 147 | 从战役开房 / Host | 攻防 / Siege | 2 |
| 157.4 | 从战役开房、饱和火力 3.3.3.2、卸载后重启读档、访客建设 / Host, content mod, stock restart, guest construction | 合作、双队、点击科技树、同一内容模组 / Co-op, duel, research UI, content mod | 8 |
| 160.5 | 饱和火力 3.4.6.6 / Content mod | 攻防、同一内容模组 / Siege, content mod | 3 |
| 160.8 | 从战役开房、换区重开、端口占用、外部改档、写回中断、房间管理关房、退出后纯原版重启、原版开关、英文、取消加载、访客建设 / Host, rehost, port, conflict, rollback, close button, exit and stock restart, vanilla toggle, English, cancel, guest construction | 合作、双队、访客科研、双端模组、端口占用、独立进程、英文 / Co-op, duel, research, modded peer, port, worker JVM, English | 18 |

**34 组通过。** 其中 19 组从战役暂停菜单操作，15 组从主菜单开房。两组验证取消勾选后原版可以主持。其余各组共成功进入 48 次 MMCPS 房间。独立房间测试在同端口二次开房并检查访客重连。每次关闭独立房间后，测试都检查了是否仍有以隔离类加载器为上下文的活动线程。

**34 scenarios passed.** The 19 in-campaign scenarios included two vanilla toggle tests. Across both workflows the host entered 48 MMCPS rooms. All 15 separate-room scenarios checked reconnection after reopening on the same port and checked for surviving threads with the isolated loader as context after closing. This is a limited thread check, not a general memory-leak test.

## 存档检测 / Save checks

除了开房测试，还在 140、147、157.4、160.5、160.8 逐个运行 18 项存档检查，共 90 项。每项都对照预期分类核验，并确认读取后输入文件不变。检查包括仅旧模组名称缺失、原版映射别名、模组内容无法解析、注册表变化、缺少自定义实体或数据块、文件或区块信息缺失、区块信息解析失败、区块编号错误、格式不支持、截断、压缩校验失败、地图与自定义数据长度异常。文件既有旧模组记录又被截断时，优先报告损坏。

使用 157.4 真实战役副本进一步验证了两个旧模组由新模组替代的情况。从零号地区开房，直接分区进入核裂阵和深险峡湾，再正常关房写回。对照测试只在隔离目录移除《饱和火力》，两个区块均提示缺少该模组和无法解析的物品，关房后两份受保护地图的字节均保持不变。个人存档和第三方模组不随源码或测试报告分发。

Each of five desktop builds passed 18 additional read-only checks. These 90 cases cover historical mod IDs, aliases, the content registry, custom entities and chunks, missing or malformed metadata, sector identity, file format and corruption. Structural truncation takes precedence over a stale mod list. On 157.4, two copied campaign sectors opened with replacement tools. Removing a required content mod in a separate profile blocked both sectors and preserved both files byte for byte. The source archive contains no player maps or third-party mods.

## 当前战役 / Current campaign

- 测试在单人区块设置第 3 波、87 铜、一座铜墙和传送带已投入 2 铜，随后点击暂停菜单中的「创建联机游戏」和「创建」。原版访客能看到墙和库存，输入 `/research conveyor` 只扣余下 3 铜。房主进入埃里克尔，访客留在赛普罗时关房。
- 正常写回后，单人区块保留铜墙、第 3 波和 84 铜，传送带解锁，埃里克尔基地可以进入。157.4 和 160.8 的重启用例在原临时目录移走模组，验证纯原版能继续读取两个区块。
- 另两组建设测试中，房主切到埃里克尔后，原版访客在赛普罗实际建造一格传送带，库存从 84 降到 83 铜。移走模组后重启，逐格检查访客所选坐标并核对库存。
- 外部改档测试向隔离的原地图追加标记，确认模组拒绝覆盖，字节保持不变，工作副本仍在。中断恢复测试重建了写回结束前的待完成标记，再次启动后，库存回到 87 铜，传送带回到未解锁、已投 2 铜，新建的埃里克尔存档被撤回。此测试模拟日志状态，未执行物理断电。

The test began at wave 3 with a copper wall, 87 copper and 2 copper already invested in conveyor research. A guest paid just the remaining 3. The players split between Serpulo and Erekir, then the host closed the room. A normal writeback retained the wall, wave, 84 copper, unlock and both bases. Stock restarts verified the files without this mod. Two further cases checked the exact tile where a guest placed a conveyor while the host was on Erekir, plus the resulting 83 copper. A changed original map was preserved. Recreating the pending journal state and restarting restored the previous inventory and research and removed the new base. This simulates an interrupted writeback, not a physical power loss.

## 独立房间 / Separate rooms

- 房主在埃里克尔、访客在赛普罗时，两边各有一名存活玩家。集合后，两人在同一区块。双端装模组时，普通访客可打开只读星球地图。仅房主安装时，原版访客能通过聊天指令和原版菜单操作。
- 157.4 的房主通过科技树确认投入，160.8 的原版访客通过 `/research conveyor` 投入。两组均实际采铜，先验证只读限制，再从共享库存扣除 5 铜解锁传送带。双方都收到科技，重开后仍解锁。房主本地单人科技的解锁值保持为假。
- 双队和攻防模式下，两人分别进入黄队和红队，能在保存后恢复原对局的初始区块。160.8 的独立进程测试检查了额外 JVM 启动回报和玩家进出分区。
- 饱和火力独立房间的两组测试均由两端加载相同归档，验证了开房、加入、分区、集合和恢复。原模组存在部分素材或字段警告。测试没有遍历全部建筑、星球和脚本。
- 英文环境验证了主持和房间管理按钮。安卓部分仅校验了 DEX 文件结构、校验和、入口与类清单，未在实体手机上运行本版本。未逐一验证内容模组的专属星球、建筑和脚本。

One player stayed on Serpulo while the other visited Erekir. Research tests mined copper in-game, checked the read-only policy, spent five copper on a conveyor and confirmed both clients retained the shared unlock after reopening without changing the host's single-player unlock. PvP tests covered opposing teams and match recovery. The process test observed an actual local worker JVM. Both content-mod combinations completed the room lifecycle, with some upstream asset or field warnings.

## 范围 / Limits

同机双客户端测试没有覆盖跨公网、Steam 邀请、安卓真机、所有游戏小版本、长时间满载、完整战役通关或大规模 PvP 平衡。分包覆盖范围是加载器版本分档，表中列出实际运行的样本。

These were same-machine integration tests. Public Internet connectivity, Steam invites, physical Android devices, every intermediate game build, prolonged peak load, a full campaign and large-scale PvP balance remain unverified. Android checks covered DEX structure and class membership only.

运行 [构建与测试](BUILD.md) 中的场景后，可用 `python tests/report.py` 检查全套日志和 JAR 的 SHA-256 是否匹配。交付目录的 `verification.json` 只保留版本、测试场景和包校验值等摘要，不含玩家标识。
