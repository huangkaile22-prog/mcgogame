# Minecraft 围棋 · Agent 交接入口

- [项目代码与逻辑手册](docs/PROJECT_GUIDE.md) 包含代码入口、交互链路、存档格式、网络消息、资源分布与验证方法。
- [README](README.md) 面向游戏玩家，记录安装、玩法和合成。
- 当前源码版本为 `0.5.10`，版本和依赖以 [gradle.properties](gradle.properties) 为准。面向 Minecraft Java 26.1.2，使用 Java 25、Fabric Loader 0.20.1、Fabric API 0.155.3+26.1.2、Fabric Loom 1.15.5。

## 接手时先找这里

| 要改的内容 | 优先读的代码 |
| --- | --- |
| 落子、提子、禁入点、重复盘面、盘面格式 | [GoGame](src/main/java/dev/mcgogame/GoGame.java)、[GoBoard](src/main/java/dev/mcgogame/GoBoard.java) |
| 棋盘制作、路数和耗材 | [GoBoardMakerMenu](src/main/java/dev/mcgogame/GoBoardMakerMenu.java)、[GoBoardMakerScreen](src/client/java/dev/mcgogame/client/GoBoardMakerScreen.java) |
| 右键、挂壁与多格棋盘、棋盒、蒲团、数子器 | [GoFurniture](src/main/java/dev/mcgogame/GoFurniture.java) |
| 数子、势力与公告 | [GoInfluence](src/main/java/dev/mcgogame/GoInfluence.java)、[GoReading](src/main/java/dev/mcgogame/GoReading.java)、[GoScoreAnnounce](src/main/java/dev/mcgogame/GoScoreAnnounce.java) |
| 物品、方块、实体、通用网络注册 | [McGo](src/main/java/dev/mcgogame/McGo.java) |
| 客户端接包、渲染与界面注册 | [GoClient](src/client/java/dev/mcgogame/client/GoClient.java) |
| 棋魂跟随、召回与提示 | [GoSpirit](src/main/java/dev/mcgogame/GoSpirit.java)、[GoSpiritBoard](src/main/java/dev/mcgogame/GoSpiritBoard.java)、[GoSpiritRenderer](src/client/java/dev/mcgogame/client/GoSpiritRenderer.java) |
| KataGo、段位对局、阿尔法狗 | [GoRobotAi](src/main/java/dev/mcgogame/GoRobotAi.java)、[GoKataGo](src/main/java/dev/mcgogame/GoKataGo.java)、[GoElder](src/main/java/dev/mcgogame/GoElder.java)、[GoRobot](src/main/java/dev/mcgogame/GoRobot.java) |

## 构建与验证

Windows 将 `JAVA_HOME` 指向 JDK 25。使用 `.\gradlew.bat build` 打包并跑服务端测试，使用 `.\gradlew.bat runClientGameTest` 验证客户端交互和画面。JAR 位于 `build/libs/`，客户端实测截图位于 `build/run/clientGameTest/screenshots/`。当前工作区的本地离线工具链用法在手册中。

## 修改时要保住的行为

- 服务端决定实际盘面、消耗、奖励、对局状态和提示结果。客户端负责预览、界面与动画。涉及联机的改动从真正的右键、菜单或网络入口验证。
- 自由棋盘允许连下同色并支持空手取子。受棋手或阿尔法狗占用的棋盘由对应会话检查身份和轮次。猜先器与轮下铃提供提示。
- 多格棋盘只有西北角持有 `GoBoard`。定位棋盘优先走 `GoFurniture.boardAt()`。落点转换使用 `GoBoard.point()` 和 `surface()`。
- 已有世界和物品使用注册 ID、方块属性、数据组件与 NBT 键保存。修改任何一种格式时，核对旧存档、客户端同步、棋谱与结构模板。
- 资源修改位于 `src/main/resources`。`build/`、`run/`、`.gradle/` 和 `.toolchain/` 用于构建、运行或本机缓存。

## GitHub 同步

- 项目远端是 [huangkaile22-prog/mcgogame](https://github.com/huangkaile22-prog/mcgogame)，默认分支是 `main`。
- 每次完成并验证用户要求的项目修改后，检查差异，只提交本次任务的文件，再将提交推送到 GitHub。在交付说明里提供提交链接或说明同步受阻的原因。
- 推送前核对当前分支和远端状态。保留远端已有提交和用户的其它本地改动，使用普通推送。游戏存档、日志、构建产物和本机依赖缓存留在本地。
