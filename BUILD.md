# 构建与测试 / Build and test

[中文说明](README.md) · [English guide](README.en.md)

## 本地构建 / Local build

使用 JDK 17 和 Python 3.10 或更新版本。设置 `JAVA_HOME`，并在 PATH 中提供同一套 `javac` 和 `java`。下列两个依赖只在构建时使用，不随模组分发。此项目不需要下载服务端 JAR。

Use JDK 17 and Python 3.10 or newer. Set `JAVA_HOME` and put its `bin` directory on PATH. Both build dependencies are checked against pinned SHA-256 values. No dedicated server binary is used.

| 本地文件 / Path | 来源 / Source |
| --- | --- |
| `desktops/160.8.jar` | [Mindustry desktop 160.8](https://github.com/Anuken/Mindustry/releases/download/v160.8/Mindustry.jar) · [SHA-256 and test builds](desktops.json) |
| `r8.jar` | [Google Maven R8 8.5.35](https://dl.google.com/dl/android/maven2/com/android/tools/r8/8.5.35/r8-8.5.35.jar) · `4733945987ee0a840fafc34080b135259e01678412e07212b23f706334290294` |

可用 `GAME_JAR` 和 `R8_JAR` 指向其他位置。若本地缺少依赖，构建脚本也会查询相邻的旧 MMCPS 工作目录。独立构建只需上面两份文件。

Override the inputs with `GAME_JAR` and `R8_JAR` if needed. The sibling MMCPS checkout is an optional cache. A fresh checkout only needs the two files listed above.

```console
python build.py
python tests/dex.py
```

每次生成三份 JAR，版本分档见 `versions.py`。其中的 Java 类使用 Java 8 目标字节码，Android DEX 只打入加入房间所需的界面和协议代码。安装时选择一份成品。

The build emits three loader variants with identical Java 8 classes and guest-only Android DEX. Install a single artifact from `build/`. DEX verification checks both checksums, the entry point and the class list.

## 双客户端回归 / Two-client regression

按测试版本把原版桌面 JAR 放到 `desktops/<version>.jar`。测试需要本机图形环境与 OpenGL。脚本编译独立输入驱动，用两个隐藏 SDL 客户端、隔离数据目录及随机空闲端口运行。测试驱动不进入成品。每组的日志位于 `build/test-版本-场景/session.log`。

Place each desktop game JAR under `desktops/<version>.jar`. Tests require a local graphics environment with OpenGL. Two hidden SDL clients use independent temporary profiles and an available TCP/UDP port. The test harness is excluded from the mod. Logs are written to `build/test-<version>-<mode>/session.log`.

```console
python tests/host.py 140 coop
python tests/host.py 147 siege
python tests/host.py 157.4 research-ui
python tests/host.py 157.4 duel
python tests/host.py 160.5 siege
python tests/host.py 160.8 research
python tests/host.py 160.8 peer
python tests/host.py 160.8 process
python tests/host.py 160.8 conflict
python tests/host.py 160.8 english
python tests/host.py 157.4 native-restart
python tests/host.py 160.8 native-build
python tests/host.py 160.8 native
python tests/host.py 160.8 native-recovery
python tests/host.py 160.8 native-external
python tests/host.py 160.8 native-vanilla
```

测试内容模组时先将 `CONTENT_MOD` 设为本地模组路径，再运行 `python tests/host.py 157.4 mods` 或 `python tests/host.py 160.5 mods`。脚本将其复制到两个测试目录，不修改原文件。第三方模组由测试者自行提供。

Set `CONTENT_MOD` to a compatible local mod archive before running `mods` or `native-mods`. The runner copies it into both test profiles. Third-party archives are not bundled.

`native` 系列从单人战役暂停菜单点击「创建联机游戏」。`native-restart` 只移走临时测试目录中的 Host 包，再用纯原版读档。`native-recovery` 在隔离目录中重建写回结束前的日志标记，检查重启回退。`native-external` 只改写测试用的区块文件，验证外部修改不会被覆盖。

The native cases click Host Game in the campaign pause menu. Restart tests remove the mod from the disposable profile and load both sectors with the stock client. Recovery recreates the pending journal state immediately before commit. The external-change test modifies only a disposable map and verifies that writeback refuses to overwrite it.

## 存档兼容测试 / Save compatibility tests

```console
python tests/compat.py
```

默认依次检查 140、147、157.4、160.5、160.8。也可在命令后追加版本号单独运行。每个版本用隔离的原版客户端创建测试存档，只在临时副本上构造旧模组记录、缺内容、区块错配、截断和校验错误等场景。每次检查后都比对输入字节。打包前需生成与本次模组 SHA-256 匹配的五份报告。

The default run creates disposable saves on all five desktop builds. Pass one or more versions to run a subset. Each case tests the shipped reader and compares the input bytes before and after inspection. Packaging checks all five build hashes and includes the classification report in `save-checks.json`.

## 运行结构 / Runtime

- `client/mmcpshost/HostMod.java` 是唯一模组入口。桌面端通过 `DesktopHost` 与 `Session` 启动房间，安卓只加载访客界面。
- `src/coopcampaign/HostedRoom.java` 在房主 JVM 的独立类加载器里复用桌面游戏的逻辑与网络。房主通过回环连接加入同一房间，只有本机地址和本次主持身份都匹配才分配房主角色。
- `SimulationApp` 为房间和分区提供不渲染的更新循环。引擎对象不跨世界传递。默认分区使用专属线程，显式选择进程模式后，子进程只通过本机管道交互。
- `GroupSave` 负责成组提交、恢复和镜像。房间目录使用独占文件锁。卸载世界时先完成存档和监听器清理，再关闭执行器。
- `NativeCampaign` 负责快照、原文件校验、备份和中断回退。`CampaignValues` 只传递选定战役设置。`NativeMap` 清除房间协议字段，保留地图、实体及自定义数据块。

The desktop host reuses the running game's JAR in an isolated class loader. The UI joins by loopback with a host identity check. Each world has its own simulation owner and event queue. An opt-in worker JVM uses local pipes. Grouped snapshots, replica recovery and an exclusive slot lock protect room state. The desktop runtime is never loaded on Android.

## 打包 / Packaging

`tests/report.py` 中的 `matrix` 是完整测试清单。打包前请逐项运行，包括两个版本的 `mods` 和 `native-mods`。脚本通过日志核对每组的 JAR 哈希、进出房间和关键场景。

Run every case in the `tests/report.py` matrix before packaging, including both content-mod cases on both builds. The packager checks the logs against the current build. The default output directory is `build/release`.

```console
python tests/report.py
python package.py
```
