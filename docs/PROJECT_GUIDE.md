# Minecraft 围棋 · 项目代码与逻辑手册

这份手册对应源码 `6.2`。交接时先读 [AGENTS.md](../AGENTS.md)，玩法与合成见 [README.md](../README.md)。行为细节以对应源文件为准。

## 6.2 维护要点

- [inventory.gradle](../gradle/inventory.gradle) 在 processResources 阶段生成 135 款棋盘、9 名棋手和 20 款棋子的立体物品栏模型。display_context 仅在 gui 下切换模型，手持、掉落和展示框沿用原定义。检查 JAR 中的 assets/mcgogame/models/item/gui，铭牌与头带贴图位于 textures/block/gui。
- [GoHandMotion](../src/client/java/dev/mcgogame/client/GoHandMotion.java) 控制取放轨迹、透视缩放和交接时刻，`half` 对应单双凸模型高度的一半。[GoHandMesh](../src/client/java/dev/mcgogame/client/GoHandMesh.java) 按指节截面构建手掌、五指和腕部。第三人称 GoPlayerPlacement.extract 限制臂展，远处由棋子独立走完轨迹。
- GoFurniture.Stored 负责棋盘与棋盒的方块实体，蒲团和数子器只用 GoFurniture。四个围棋馆模板的外墙距边界两格，GoWorldgenClientTest 按实际结构片段检查六层外墙与门楣。
- GoReadingScreen 将同一 Evaluation 传给 GoGrid 和统计栏。终局读取 territory.ownerAt，未收官按 analysis.biasAt 绘制。GoKifuScreen 的进度条点击复用 seek。

## 目录

- [项目入口与目录](#项目入口与目录)
- [盘面与交互](#盘面与交互)
- [数子与观战屏](#数子与观战屏)
- [棋局图与棋谱](#棋局图与棋谱)
- [AI 与对局会话](#ai-与对局会话)
- [棋魂](#棋魂)
- [客户端画面与动画](#客户端画面与动画)
- [网络与存档](#网络与存档)
- [资源与世界生成](#资源与世界生成)
- [构建、测试与排查](#构建测试与排查)

## 项目入口与目录

| 路径 | 职责 |
| --- | --- |
| [gradle.properties](../gradle.properties)、[build.gradle](../build.gradle) | 版本和依赖。Minecraft 26.1.2、Java 25、Fabric Loader 0.20.1、Fabric API 0.155.3+26.1.2、Loom 1.15.5。Loom 分离通用和客户端源码集 |
| [src/main/java/dev/mcgogame](../src/main/java/dev/mcgogame) | 棋局、方块与实体、服务器交互、存档、数据组件、网络协议、引擎和世界生成 |
| [src/client/java/dev/mcgogame/client](../src/client/java/dev/mcgogame/client) | HUD、界面、模型、动画、客户端接包以及玩家渲染 Mixin |
| [src/main/resources](../src/main/resources) | Fabric 元数据、模型、贴图、本地化、配方、掉落、结构和 KataGo 文件 |
| [src/gametest](../src/gametest) | 服务端规则测试、客户端交互场景、真实结构生成测试 |
| `build/libs/`、`build/run/` | JAR、临时测试世界、日志和截图 |
| `.toolchain/` | 本机已有的 JDK、Gradle、依赖缓存、引擎验证工具与历次测试日志 |

[`fabric.mod.json`](../src/main/resources/fabric.mod.json) 声明模组 ID `mcgogame` 与两个入口。

- [`McGo.onInitialize()`](../src/main/java/dev/mcgogame/McGo.java) 注册方块和 BlockItem、棋子、方块实体、实体、头巾、创造栏、物品数据组件、记录菜单与网络负载。
- [`GoClient.onInitializeClient()`](../src/client/java/dev/mcgogame/client/GoClient.java) 注册渲染器、界面、HUD、世界渲染事件和客户端接包。通用代码通过负载、方块实体同步或原版实体追踪向客户端传递数据。
- [`mcgogame.mixins.json`](../src/main/resources/mcgogame.mixins.json) 声明 `FlatGoHallMixin` 和 `SeatedEyeMixin`。[`mcgogame.client.mixins.json`](../src/main/resources/mcgogame.client.mixins.json) 声明手部与玩家模型的客户端注入。映射或版号变化时，核对注入签名。

## 盘面与交互

### 盘面数据和规则

[`GoGame`](../src/main/java/dev/mcgogame/GoGame.java) 是独立的围棋规则对象。支持 9、13、19 路，行主序索引为 `x + z * size`。实体由方块变种取得路数，棋谱用可选的 `size` 字段记录，旧棋谱按 19 路读取。`0` 是空点，`1…10` 和 `11…20` 都映射到单面凸（兼容旧常规与旧单面凸编号），`21…30` 对应双面凸，每种形状按五种材质和黑白成对排列。通过 `color(byte)` 取得棋色。掉落、棋盒和棋谱保留材质与形状，气、提子和重复判定只看棋色。棋谱的旧落子码保持原有 11 步长，新棋型使用独立码段。

1. `preview()` 与 `play()` 共用规则入口，前者在副本上计算。校验棋色和落点，按正交相邻搜索棋块和气。先提走无气的对方棋块，再检查己方棋块是否无气。
2. 重复键将每点压成两位棋色并附上下一手棋色。已出现的键会返回 `REPEAT`，材质替换不会绕过判定。
3. 成功提交时写盘面、更新提子数与最后落点，清掉死棋标记和本轮虚手计数，下一手记录为对色。自由下棋允许玩家再次下同色，当前轮次供 AI、提示、虚手和记录使用。
4. `pass()` 要求行棋方符合当前轮次，两次连续虚手进入 `SCORING`。模型还提供整块死棋标记、双方确认和继续下棋的状态方法。数子器的实际公告从 `GoScoreAnnounce` 进入。
5. `take()` 手动取走一棋子，返回其材质编号并把动作写入棋谱。它会重新以当前盘面建立重复历史，取走最后一手时清掉落点标记。

### 棋盘方块、命中与服务端提交

[`GoFurniture`](../src/main/java/dev/mcgogame/GoFurniture.java) 统一管理普通棋盘、2×2、3×3、5×5、挂壁棋盘、棋盒、数子台和蒲团。附魂棋盘由单独的 `GoSpiritBoardBlock` 管理。

- 多格棋盘以西北角为 `part=0`，只由此处的 [`GoBoard`](../src/main/java/dev/mcgogame/GoBoard.java) 保存一局棋。其它格是占位和渲染用方块。2×2 延用历史 `facing` 编码，3×3 使用 `part 0…8`，5×5 由 `GoFurniture.Grand` 提供 `part 0…24`。
- `GoFurniture.boardAt(level, pos)` 把任一分块的坐标还原到锚点。放置检查占地、世界边界和空气，拆除时从锚点清理余格并统一处理盘上棋子。挂壁棋盘需要侧面支撑。
- `GoBoard.point(hit)` 把世界空间命中点吸附到最近交叉点，`surface(point, height)` 做反向映射。`span()` 控制平放棋盘面积，`face()` 决定挂壁朝向。高亮、棋子、AI 手臂和棋谱缩略图应与这组坐标保持一致。
- `GoFurniture.useItemOn()` 按手中物品优先走清盘器、数子器、记录器或 `GoBoard.play()`。棋子点击需要命中棋盘的行棋面。`GoBoard.play()` 在服务端先查机器人或棋手的保留与轮次，再执行规则。成功后消耗一枚棋子，把提子按材质和堆叠上限放入玩家背包，剩余部分掉地，然后同步盘面及落子动画。
- `useWithoutItem()` 处理取子或请教棋魂。双手空着且未潜行时，先尝试由召唤者自己的棋魂分析。潜行空手点击保留取子入口。已有 NPC 或机器人占用的盘面由其会话处理取子和清盘。
- `GoBoard.clear()` 释放仍在盘上的棋子并换成新棋局。盘面上的存量与已经发放的提子是两条路径。拆棋盘时也从锚点处理盘上的存量。

### 棋盒、蒲团、提示用具

| 功能 | 代码与行为 |
| --- | --- |
| 棋盒 | [`GoBowl`](../src/main/java/dev/mcgogame/GoBowl.java) 保存最多 300 枚棋子，内部按材质编号记录。持子右键尽量装入手中堆叠，空手依序取一枚，潜行右键由 [`GoBowlTake`](../src/main/java/dev/mcgogame/GoBowlTake.java) 请求一次取空，背包满则掉落。`GoBowlRenderer` 按内容和装填量显示堆面 |
| 蒲团 | [`GoSeat`](../src/main/java/dev/mcgogame/GoSeat.java) 是隐形可乘坐实体，`isAvailable()` 检查蒲团、顶部碰撞和已占座椅。玩家与棋手共享座椅。`SeatedEyeMixin` 和客户端 Avatar Mixin 分别调整视野与坐姿 |
| 轮下铃 | [`GoTurnBell`](../src/main/java/dev/mcgogame/GoTurnBell.java) 使用 `white_turn` 切换灯色、响铃并公告。阿尔法狗用 `setTurn()` 更新附近铃的状态 |
| 猜先器 | [`GoNigiriBlock`](../src/main/java/dev/mcgogame/GoNigiriBlock.java) 和 [`GoNigiri`](../src/main/java/dev/mcgogame/GoNigiri.java) 保存第一人的 UUID。不同的在线玩家完成随机分配后公告黑白和先手，等待灯复位。首位玩家潜行点击可撤销 |
| 指导棒 | [`GoGuideStick`](../src/main/java/dev/mcgogame/GoGuideStick.java) 使用原版“正在使用物品”状态。[`GoGuideRender`](../src/client/java/dev/mcgogame/client/GoGuideRender.java) 从玩家朝向渲染最多 5 格的杆身，旁观者也能看到 |
| 五子棋 | [`GoGomokuBlock`](../src/main/java/dev/mcgogame/GoGomokuBlock.java) 接收右键，[`GoGomoku`](../src/main/java/dev/mcgogame/GoGomoku.java) 单独保存 15 路盘面、轮次和胜者，同步给客户端。黑先且双方交替，连五即胜。空手可以拿起任意棋子，清盘器可清理盘面，数子和记录器仍只定位到围棋棋盘 |
| 围棋折扇 | [`GoFan`](../src/main/java/dev/mcgogame/GoFan.java) 在副手对空使用时切换 `fan_active`。该数据组件随物品同步，通过 Avatar 渲染状态驱动副手摆动。本地第一人称在 `HeldStoneMixin` 中对扇子模型单独应用摆动。扇动无需占用原版持续使用状态，因此可以同时主手落子 |

## 棋盘制作器

[GoBoardMakerBlock](../src/main/java/dev/mcgogame/GoBoardMakerBlock.java) 右键打开 [GoBoardMakerMenu](../src/main/java/dev/mcgogame/GoBoardMakerMenu.java)。菜单为每位玩家提供独立输入槽，用 DataSlot 同步路数与尺寸。服务端按方块位置、可选尺寸、材质和数量校验制作，再扣料、向背包发成品和空桶。菜单关闭或制作器被拆时，剩余投入会返还。普通围棋和五子棋的生存制作由这个菜单负责。金属材料用铁锭、金锭，钻石款使用单颗钻石。附魂棋盘没有制作配方。

四个棋馆模板各保留一处标记。两座模板池通过 go_hall_spirit_board 加载原版规则处理器，该处理器只替换这处标记。每座棋馆约有一成概率出现一张附魂棋盘，三种等概率，未抽中时标记还原为空气。

## 数子与观战屏

[`GoGame.territory()`](../src/main/java/dev/mcgogame/GoGame.java) 先移除标记为死的棋子，再用连通区统计活子、被单色包围的空点，以及无归属空点。`territory(true)` 额外把触边空区视为暂未围住。

- [`GoKataGo.ownership()`](../src/main/java/dev/mcgogame/GoKataGo.java) 通过 KataGo 分析进程读取逐点归属与黑方视角的 `scoreLead`。归属值以 0.025 为单位同步，黑白标记随归属倾向调整透明度和大小，围空统计仍采用 ±0.55 阈值，领先目数直接使用已含 7.5 目贴目的引擎结果。标准棋谱会重放，手动改盘或标记死棋后会导入当前盘面。连续两次虚手从分析棋谱尾部省略，以便评估仍可收官的盘面。
- [`GoScoring`](../src/main/java/dev/mcgogame/GoScoring.java) 在独立后台线程排队和缓存分析。同一盘面请求共用计算。棋盘若仍有可安全填入的公共空点，或单色盘面尚未确认封闭，就按 KataGo 估算结算。双活中不能安全填入的公共空点按半点平分。正式结算排除已标记死棋，计算活子与围空，黑贴 3¾ 子。提子单独显示。需要估算而引擎无法分析时，界面提示不可用。
- [`GoReading`](../src/main/java/dev/mcgogame/GoReading.java) 先传盘面、死棋和提子数，再推送分析结果。[`GoReadingScreen`](../src/client/java/dev/mcgogame/client/GoReadingScreen.java) 用 KataGo 标记棋盘，并显示适用的结算方式。手持界面只展示数值。台式数子器点选棋块会标记死棋并请求重算。
- [`GoScoreAnnounce`](../src/main/java/dev/mcgogame/GoScoreAnnounce.java) 校验到台式数子器的距离、棋盘快照和死棋整块选择。服务器独立结算，返回前复核棋盘与棋谱。棋手和阿尔法狗也使用相同的结算入口。
- [`GoDisplayLinker`](../src/main/java/dev/mcgogame/GoDisplayLinker.java) 先将棋盘锚点和维度写入连接器的 `display_source`，再点击显示墙。[`GoDisplay.link()`](../src/main/java/dev/mcgogame/GoDisplay.java) 找同向矩形的左下角锚点，校验完整 4∶3 模块。[`GoDisplayBlock`](../src/main/java/dev/mcgogame/GoDisplayBlock.java) 提供显示模块的朝向与方块实体 ticker。每约 10 游戏刻核对墙体与棋盘，读数变化才同步。缺块或源被拆会断开，区块尚未加载时保留连接。
- [`GoDisplayRenderer`](../src/client/java/dev/mcgogame/client/GoDisplayRenderer.java) 与 [`GoGrid`](../src/client/java/dev/mcgogame/client/GoGrid.java) 管理观战棋盘图形与右侧统计。HUD、菜单版棋盘和世界屏分别走各自的渲染入口。

## 棋局图与棋谱

两种记录器都保存一份数据组件，`GoFurniture.useItemOn()` 负责抓取。物品 ID 及按钮语义在 [`GoKifuItem`](../src/main/java/dev/mcgogame/GoKifuItem.java)、[`GoRecorderMenu`](../src/main/java/dev/mcgogame/GoRecorderMenu.java) 和客户端 `GoRecorderScreen` 中核对。

| 玩家看到的物品 | 内部 ID | 行为 |
| --- | --- | --- |
| 棋局保留器、棋局图 | `go_recorder`、`go_record` | 保存当前盘面。大棋盘按点击的分块切图，每格对应一张手持地图或展示框地图 |
| 棋谱保留器、棋谱 | `go_kifu_recorder`、`go_kifu_paper` | 在棋盘任一格复制整局，写入的棋谱既有地图外观，又能右键打开逐手回放 |

- [`GoKifu`](../src/main/java/dev/mcgogame/GoKifu.java) 是可持久化并网络同步的记录对象。字段 `initial`、`first_turn`、`initial_passes`、`moves`、`tile` 和 `size`。`0` 是虚手，`1` 是继续下棋，负数表示用 `-1 - point` 记录取子，落子码由 `GoKifu.placement()` 写入，`point()` 和 `stone()` 同时解码旧棋子和新棋型。棋谱回放通过 `start()`、`replay()`、`lastPosition()` 复用规则对象。
- [`GoKifuMap`](../src/main/java/dev/mcgogame/GoKifuMap.java) 绘制 128×128 地图并创建原版地图数据，支持 2×2、3×3、5×5 分片。平面图的 `tile` 为 0 时代表整盘，分片范围分别为 1–4、5–13、14–38。
- 记录器朝空右键打开服务端扩展菜单，纸槽只接收同类型空白载体，写入同时附加地图。菜单验证记录器仍在对应手上，关闭时归还纸槽内容。旧的已写入物品若缺地图数据，`GoKifuItem.inventoryTick()` 会补地图。
- 完整棋谱右键由 [`GoKifuView`](../src/main/java/dev/mcgogame/GoKifuView.java) 送至 `GoKifuScreen`。棋局图用于看当时盘面，棋谱可以按步回放。

## AI 与对局会话

### 引擎入口

[`GoRobotAi`](../src/main/java/dev/mcgogame/GoRobotAi.java) 通过两条后台线程处理计算。服务端提交棋局副本和棋谱，拿到结果后在服务端线程重新检查当前会话与合法性。

| 入口 | 当前算法 |
| --- | --- |
| `request()` 简单档 | 从合法点随机选点，尽量避开己方已围出的空 |
| `request()` 中等、困难档 | KataGo 分别用 38 visits / 1.1 秒与 420 visits / 5 秒。失败或建议点未通过校验时用 [`GoElderAi`](../src/main/java/dev/mcgogame/GoElderAi.java) 的战术搜索 |
| `requestRank()` | 1–3 段通过概率混合随机和战术搜索，4–5 段用战术搜索，6 与 8 段用不同 KataGo 搜索量并有回退，7 段等同中等，9 段等同困难 |
| `requestSpiritHint()` | 三种棋魂共用 96 visits / 2 秒，取当前行棋方。引擎不可用时提示，返回虚手时显示虚手建议 |

[`GoKataGo`](../src/main/java/dev/mcgogame/GoKataGo.java) 通过本机子进程运行 GTP，按盘面设置路数，采用中国规则和 7.5 目贴目。标准棋谱重放到当前局面后才执行 `genmove`。棋魂遇到手动取子、恢复对局或已有初始盘面时用已打包版本支持的 `set_position` 导入当前棋子，然后由服务端规则复查落点。引擎错误、超时或不支持的系统会返回 `UNAVAILABLE=-2`，引擎虚手返回 `-1`。

引擎优先读取该 Minecraft 实例的 `config/mcgogame/katago` 中成套的 `katago.exe`／`katago` 与 `weights.txt.gz`。打包内置的 Windows/Linux x64 引擎按需解包，配置取 [`src/main/resources/katago`](../src/main/resources/katago) 内的 `default_gtp.cfg`。

### 阿尔法狗

- [`GoRobotBlock`](../src/main/java/dev/mcgogame/GoRobotBlock.java) 的右键和 ticker 转到 [`GoRobot`](../src/main/java/dev/mcgogame/GoRobot.java)。`GoRobotControl.Menu` 发送菜单状态，`GoRobotControl` 带会话编号处理档位、虚手和结束。
- 开局优先找机器朝向的一格棋盘，再查其它相邻方向。对已有 AI 会话占用的棋盘给出提示。找到空闲棋盘后清盘、绑定玩家、随机决定机器棋色并公告。只有会话玩家可以为自己对应棋色按轮次落子。
- 机器先把点位、颜色和动画开始时间同步给 `GoRobotRenderer`，机械臂到第 12 刻才提交棋子，提下的棋子在机器位置掉落。两次虚手后算分并结束，或手动结束、拆机器、棋盘失效及玩家离开过久时释放会话。

### 段位棋手与对弈指挥器

- [`GoElder`](../src/main/java/dev/mcgogame/GoElder.java) 是现行所有段位棋手的实现。实体 ID `go_player` 为现行版本，`go_elder` 保留旧存档兼容。`GoElderDialogue` 和 `GoElderScreen` 处理邀请、虚手、认输、数子及休息状态。交互含会话修订号，避免旧面板改到新对局。
- 人类挑战由玩家邀请。`invite()`、`reserve()` 和 `approach()` 找附近的平放棋盘，优先走到空蒲团。就位后清盘，玩家执黑，NPC 执白。获胜时发同段位头巾。正式对局后休息 10 分钟，休息中提前约战需 1 颗绿宝石。违反会话行棋规则会累计提醒。
- 场馆棋手满足附近有观众等条件时，通过 `tryExhibition()` 找另一位空闲馆内棋手和场馆棋盘。[`GoMatchDirector`](../src/main/java/dev/mcgogame/GoMatchDirector.java) 则允许玩家指定两名空闲棋手，先选执黑、后选执白，用未开局的平放棋盘。第一位的 UUID 存在指挥器数据组件里，潜行右键可清除。
- NPC 落子前同步棋盘、点位、颜色与起始刻，棋子在第 12 刻出现。对局编号、执色、对手及行棋标志经实体数据同步给旁观者。结束时释放盘、取消计算、清头顶信息、撤离蒲团。

## 棋魂

| 入口 | 职责 |
| --- | --- |
| [`GoSpiritKind`](../src/main/java/dev/mcgogame/GoSpiritKind.java) | 佐为 `sai`、褚赢 `chu_ying`、柯洁 `ke_jie` 的稳定类型、名字和色调 |
| [`GoSpiritBoardBlock`](../src/main/java/dev/mcgogame/GoSpiritBoardBlock.java)、[`GoSpiritBoard`](../src/main/java/dev/mcgogame/GoSpiritBoard.java) | 三种附魂棋盘各自的方块 ID、`active` 亮灯属性、右键召唤与收回、拆除时清理，保存召唤出来的实体 UUID |
| [`GoSpirit`](../src/main/java/dev/mcgogame/GoSpirit.java) | 所有人、附魂棋盘锚点、服务端跟随、棋局分析请求与回包检查 |
| [`GoSpiritRenderer`](../src/client/java/dev/mcgogame/client/GoSpiritRenderer.java) | 读取三张原图，按人物轮廓算透明度，渲染约 2.75 格高、下缘淡出并轻微浮动的人影 |
| [`GoSpiritHints`](../src/client/java/dev/mcgogame/client/GoSpiritHints.java)、`GoBoardRenderer` | 缓存私有提示，按棋盘锚点与空点检查闪烁状态，再在世界里画出对应颜色菱形 |

召唤实体绑定召唤者 UUID 和 `GlobalPos` 形式的原棋盘。服务器按玩家朝向把人影排在后方，佐为较高，另外两位偏两侧。附近客户端通过实体追踪看到同一位置，原棋盘仍能收回实体。离开锚点时保留它的召唤关系，拆掉已加载的锚点后清理。召唤者离线或死亡时实体隐藏。旧存档里的 `anchor` 整数坐标可迁移为当前的 `home`。

向棋魂请教从普通棋盘右键进入 `GoSpirit.requestNearby()`，选自己 32 格内最近的有效棋魂。后台分析完成后，回到服务器线程核对玩家、锚点、棋盘及棋谱快照，检验建议点合法，然后只给召唤者发 [`GoSpiritHint`](../src/main/java/dev/mcgogame/GoSpiritHint.java)。客户端在约 44 刻的有效期内画五次脉冲。改外观时从 `GoSpiritRenderer`、`GoSpirit.followPosition()` 与 `textures/spirit/` 入手。改分析时从 `GoRobotAi.requestSpiritHint()` 与 `GoKataGo.hint()` 入手。

## 客户端画面与动画

| 功能 | 客户端入口与同步数据 |
| --- | --- |
| 棋盘、最后一步和死棋 | [`GoBoardRenderer`](../src/client/java/dev/mcgogame/client/GoBoardRenderer.java) 读取客户端盘面，沿 `GoStoneBoard` 的棋格间距缩放 3D 棋子。围棋盘同时绘制最后一手金标和棋魂提示 |
| 准星提示 | [`GoCursor`](../src/client/java/dev/mcgogame/client/GoCursor.java) 通过 HUD 元素投影目标交叉点，读取预判和同步的禁劫位 |
| 玩家第一人称 | `HeldStoneMixin` 调用 `GoPlayerPlacement.renderFirstPerson`。棋盘取放走 `GoStonePlacement`，棋盒取子使用 `GoPickup`。两者共享 `GoHandMotion.phase`，15 刻内完成。落子时食指侧移、中指轻压，第 8 刻交给棋盘绘制。取子时反向播放，第 7 刻交给手绘制。肩部固定在镜头边缘，近远点只改变伸手深度、掌腕姿态和棋子透视。手部用独立配色与固定光照，避免光影下发黑 |
| 玩家第三人称和旁观 | 围棋和五子棋落子或取子后向操作者和实体追踪者同步动作。`GoPlayerPlacement` 按玩家维护进度。`GoAvatarPose`、`AvatarStateMixin`、`AvatarRendererMixin`、`PlayerModelMixin`、`LivingEntityRendererMixin` 处理姿态和原版手持物的显隐。自定义手使用皮肤手部采样和世界光照，手腕沿实际肘部方向衔接前臂 |
| 盘面交接与提子 | `GoBoardRenderer` 先按动作还原尚未拿起的子、隐藏尚未放下的子，再用 [GoCaptureMotion](../src/client/java/dev/mcgogame/client/GoCaptureMotion.java) 按棋盘缓存上一帧。仅在提子数增量与消失的对方棋子吻合时，落子后用 5 刻上浮收起。初次加载、清盘与手动取子不补播。动画不改服务端盘面、背包、掉落或存档。`GoHandMotionTest` 检查双手镜像、正反轨迹、交接和提子时序 |
| 棋手与机器人 | `GoElderRenderer` 读实体同步数据并绘制手和头顶对局信息。对局时头部朝向棋盘，成功落子时同步一次点头。棋手的手腕轨迹由 `GoGeometry.placementGrip` 计算，玩家的手腕轨迹由 `GoHandMotion` 计算。`GoRobotRenderer` 读方块实体更新里的机械臂目标，同步放子 |
| 形状共用 | [`GoGeometry`](../src/client/java/dev/mcgogame/client/GoGeometry.java) 绘制第三人称手臂、棋手持子手势、菱形和世界形状。`GoHandMesh` 绘制玩家手掌、手指、腕部及第一人称衣袖。`GoGrid` 为棋盘界面和观战屏提供网格绘制 |
| 菜单与查看 | `GoReadingScreen` 数子、`GoKifuScreen` 回放、`GoRecorderScreen` 写入、`GoRobotScreen` 机器人、`GoElderScreen` 棋手交互 |

挂壁棋盘、地板棋盘和多格棋盘的坐标都要经过同一套 `GoBoard` 变换。调整世界渲染层时，棋盘提示、显示屏和实体动作分别验证。有光影时可额外使用本地光影测试环境。

## 网络与存档

### 网络消息

`McGo` 注册协议和服务器接收器，`GoClient` 注册客户端接收器。方块、物品和实体的常规右键先由 Minecraft 发送并校验。下表是模组自定义负载。

| 方向 | ID（均为 `mcgogame:`） | 用途 |
| --- | --- | --- |
| 服务端 → 客户端 | `reading`、`reading_update`、`kifu_view` | 打开数子界面、推送同一盘面的 KataGo 分析、发送可回放棋谱 |
| 服务端 → 客户端 | `robot_menu`、`elder_dialogue` | 告知当前 AI 对局面板及会话编号 |
| 客户端 → 服务端 | `robot_control`、`elder_choice` | 提交 AI 菜单操作。服务端重新查对象、距离、适用会话与玩家权限 |
| 客户端 → 服务端 | `announce_score`、`take_bowl` | 请求台式数子器重算或广播、潜行批量取子。服务端自己查当前位置和盘面或库存 |
| 服务端 → 客户端 | `pickup`、`stone_placement`、`spirit_hint` | `pickup` 发给取子者，客户端仅用它播放本人从棋盒取子的第一、第三人称动作。棋盘取放由 `stone_placement` 同步给本人和旁观者，同一交叉点的新动作会替换旧动作。`spirit_hint` 只发给棋魂召唤者 |

补充的常规同步路径包括 `GoBoard`、`GoBowl`、`GoRobot`、`GoDisplay` 的 BlockEntity update tag、方块状态（轮下铃、猜先灯、附魂棋盘亮灯）以及棋手和棋魂的实体追踪。记录器纸槽走原版容器同步。

### 存档索引

- `GoBoard.saveAdditional()` 保存 `stones`、`dead`、`turn`、`phase`、`passes`、`confirmed`、`last_placed_point`、双方提子、`history`、`kifu` 与可选的 `hall_board`。读取没有棋谱的旧盘面时把当前棋形作为起始图。较老记录可从已有棋谱尝试恢复提子和最后落点。
- `GoBoard.getUpdateTag()` 发送可见盘面、轮次等当前数据，再附两种棋色的禁劫点位图 `repeats`。完整历史和棋谱来自服务端持久化与独立棋谱操作。客户端测试用可见棋色和最后一手验证落子。
- 棋盒保存 `stones`，观战屏锚点保存 `source`、`width`、`height` 与上次读数。猜先器保存 `first_player`。附魂棋盘保存 `spirit`，魂体保存 `kind`、`owner` 和 `home`。棋手存档保存 `go_rank`、`go_hall_member` 和 `ready_at`。
- 棋手和阿尔法狗的会话引用、后台 Future 及动画计划属于运行中状态。重开世界后，盘面、棋手段位和休息期等持久化数据会恢复，AI 对局需要重新开启。会话协议字段调整时，兼顾旧界面和正在变更的会话。
- 注册的数据组件 `mcgogame:kifu`、`mcgogame:display_source`、`mcgogame:director_selection`、`mcgogame:fan_active` 各自定义磁盘 Codec 和网络 StreamCodec。存档兼容同时涉及数据组件和原版地图存储。

## 资源与世界生成

| 目录 | 内容 |
| --- | --- |
| [`assets/mcgogame/blockstates`](../src/main/resources/assets/mcgogame/blockstates) | 方块朝向、分块、铃色、猜先与附魂等状态到模型的映射 |
| [`assets/mcgogame/items`](../src/main/resources/assets/mcgogame/items)、[`models`](../src/main/resources/assets/mcgogame/models) | 物品外观定义，方块和物品模型 |
| [`assets/mcgogame/textures`](../src/main/resources/assets/mcgogame/textures)、[`equipment`](../src/main/resources/assets/mcgogame/equipment) | 棋具、棋手、屏幕和头巾资源。`textures/spirit/{ke_jie,chu_ying,sai}.png` 是原图 |
| [`assets/mcgogame/lang`](../src/main/resources/assets/mcgogame/lang) | `zh_cn.json`、`en_us.json`，含物品名、创造栏、提示、聊天与界面 |
| [`data/mcgogame/recipe`](../src/main/resources/data/mcgogame/recipe)、[`loot_table/blocks`](../src/main/resources/data/mcgogame/loot_table/blocks) | 工作台配方与方块掉落 |
| [`data/mcgogame/worldgen`](../src/main/resources/data/mcgogame/worldgen)、[`structure`](../src/main/resources/data/mcgogame/structure)、[`tags`](../src/main/resources/data/mcgogame/tags) | 棋馆的结构集、Jigsaw 配置、模板池、四份 NBT 模板，以及生物群系和结构标签 |

小馆与大馆权重为 4∶1。`go_halls.json` 使用 random spread（间距 21 区块、分离 7 区块），并在村庄结构集周围排除 3 区块。`has_go_hall` 包含 26 种陆地生物群系。结构方块和实体受模板 NBT 控制。场馆棋盘和馆内棋手分别以 `hall_board`、`go_hall_member` 进入场馆对局逻辑。修改生成数据后，在新生成的区块验证，可用 `/locate structure #mcgogame:go_halls` 查找。

[`GoVillagePlayers`](../src/main/java/dev/mcgogame/GoVillagePlayers.java) 监听主世界区块加载，识别村庄结构起始区块，用世界种子和区块坐标稳定抽取约六成机会，再找可站立地面。持久化 chunk attachment `village_player_checked` 记录已检查的起始区块，覆盖未抽中的村庄。 [`FlatGoHallMixin`](../src/main/java/dev/mcgogame/mixin/FlatGoHallMixin.java) 在超平坦结构白名单路径补入围棋馆和村庄，保留其它已选结构。

注册一个新玩法方块时，按功能核对 `McGo` 注册、方块状态、物品/方块模型、创造栏、中英文、配方、掉落以及实体类型或 BlockEntityType。修改已有 ID 或持久化属性时核对世界和物品兼容。

## 构建、测试与排查

在项目根目录使用 Java 25 与项目自带 Gradle Wrapper 9.4.0。

```powershell
.\gradlew.bat build
.\gradlew.bat runClientGameTest
```

当前 Windows 工作区的本地 JDK 和缓存已在 `.toolchain` 准备好。依赖就绪时，可离线重现最近一次构建。

```powershell
$env:JAVA_HOME = (Get-ChildItem .toolchain/jdk -Directory | Select-Object -First 1).FullName
$env:GRADLE_USER_HOME = (Resolve-Path .toolchain/gradle-cache).Path
& .toolchain/gradle-9.4.0/bin/gradle.bat --offline build runClientGameTest
```

| 测试入口 | 覆盖 |
| --- | --- |
| [`GoHandMotionTest`](../src/gametest/java/dev/mcgogame/client/GoHandMotionTest.java) | 由 GoClientTest 启动，检查左右手镜像、取放轨迹、棋子在手指与棋盘之间的交接时刻，以及提子动画与实际盘面的分离 |
| [`GoGameTests`](../src/gametest/java/dev/mcgogame/GoGameTests.java) | 禁劫与保存加载、自杀与提多块、贴目与势力、棋盒与背包溢出、最后一手、多格棋盘锚点和掉落、棋谱拼图、AI 打吃判断 |
| [`GoClientTest`](../src/gametest/java/dev/mcgogame/GoClientTest.java) | 入座、取子、落子、数子、清盘、棋谱与地图等实际点击。还覆盖巨型与挂壁棋盘、观战屏、棋手、阿尔法狗、轮下铃、头巾、对弈指挥器、猜先、远程玩家落子、棋魂跟随和真实 KataGo 提示 |
| [`GoWorldgenClientTest`](../src/gametest/java/dev/mcgogame/GoWorldgenClientTest.java) | 普通和超平坦世界定位远处棋馆、门和封檐、蒲团入座对局、棋手同步动画与配对、村庄棋手 |
| [`src/gametest/resources/fabric.mod.json`](../src/gametest/resources/fabric.mod.json) | 测试模组入口列表 |

- `build` 含服务端 GameTest，并在 `build/libs` 输出对应版本 JAR。`runClientGameTest` 会打开游戏窗口、运行脚本并保存截图。服务端日志位于 `build/run/gameTest/logs/`，客户端日志和截图分别在 `build/run/clientGameTest/logs/` 与 `build/run/clientGameTest/screenshots/`。
- 当前构建文件为 `build/libs/mcgogame-6.2.jar`。
- 本机提供 `.toolchain/shader-test.init.gradle` 和 `.toolchain/shader-test/` 作为可选的 Iris/光影环境。日常规则验证可先用默认客户端。
- 看不到棋子、菱形或人物动作时，依次检查服务端提交、方块实体/负载或实体追踪、客户端数据接收、渲染坐标、渲染层和可见时段。多格棋盘可先核对锚点与朝向。
- 棋魂或困难 AI 提示无结果时，核对服务器的引擎与权重是否同处一个配置目录、系统架构、可执行权限、KataGo 日志及当前落点是否合法。棋魂在分析期间盘面变化时需要重新请教。
- 对迭代后的玩法，按真实入口测试一条成功路径和最相关的拒绝/清理路径，例如旧会话请求、占用棋盘、分块拆除、玩家离开及召回。联机视觉用第三人称或独立旁观者验证。
