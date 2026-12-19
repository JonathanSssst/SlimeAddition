# 网络分析仪 · 2.6.0-alpha.1 产线流向

2026-12-17 · [隔离联调摘录](NETWORK_ANALYZER_LINES_TESTS.txt) · M1 增量，未在生产服部署。

**主手空手、不潜行，右键一次有权使用的网络控制器，然后点「产线流向」。** 普通玩家无需 OP 或配方导出权限。物品流量查看器可以关着。蓝色行看供料，绿色行看回流，黄色行看待查原因。悬停可核对推送器或抓取器的位置。搜索框支持机器名、模板、方向和坐标。滚轮或翻页按钮可看后续接口。

![两台电炉分别接收石头、圆石并回流，进出记录关闭](screenshots/analyzer/line-directions.png)

## 如何读这条产线

隔离测试只投了 1 个圆石。两台电炉共享一个网络，分别配置圆石和石头模板。供电后第一台把圆石加工成石头，第二台可以取石头并加工出平滑石头。

| 工序 | 供料配置 | 回流配置 |
|---|---|---|
| 电炉 (3, 65, 5) | 网络 → 电炉，推送模板为圆石 | 电炉输出槽 → 网络 |
| 电炉 (3, 65, 3) | 网络 → 电炉，推送模板为石头 | 电炉输出槽 → 网络 |

每台机器的供料和回流排在一起。列表按设备分组，顺序不代表生产时序。两台机器之间只确认各自与网络的关系。即使共用同一种材料，也不会画出未经验证的机器直连，更不会追踪物品最后到了哪个抽屉或哪个玩家手里。

**箭头只表示配置。** 停机、缺料、输出堵塞和配方不匹配时，箭头仍可能存在。「输出槽」表示抓取器的来源，无法单凭它确定本次产物和数量。实际可取数在库存中核对。下图为本次实验第 10 次完整快照中的 1 个平滑石头。

![实际可取库存中的平滑石头](screenshots/analyzer/line-product.png)

## 支持范围与排查

| 界面所见 | 含义与核对方法 |
|---|---|
| 供料 / 回流 | 根据普通 Networks 推送器的方向与模板、抓取器方向，以及相邻 Slimefun `AContainer` 机器的输入或输出槽判断。模板不参与备货。先用[圆石搜索示例](screenshots/analyzer/line-filter.png)核对配置 |
| 导入 / 导出 | 只显示普通网络入口自身输入槽 → 网络或网络 → 普通网络出口的配置。未放入导出模板时列为待查，不延伸到接口外的容器 |
| 方向未设置 / 未放入模板 / 相邻机器未就绪 | 核对设备配置、模板、相邻方块和菜单。[宽屏示例](screenshots/analyzer/line-wide.png)与[小窗口第二页](screenshots/analyzer/line-issues.png)均保留其他可用接口 |
| 无法确认机器访问权 | 核对该机器研究、方块保护和菜单访问权。能查看网络的玩家未必能查看相邻机器。此时只列已授权的接口和原因，[隐藏机器名称、坐标与模板](screenshots/analyzer/line-restricted.png) |
| 该接口暂不支持 / 未识别到支持的产线接口 | 核对设备类型。智能推送和抓取、点对点、线性物流、原版容器、自动合成蓝图及其他机器尚未适配。网络根没有列出的设备不会出现在清单里 |
| 进出明细记录关闭 / 取出可能漏记 | 查看方向无需开记录。原生记录实验中，存入 50 + 50 后取出 40，库存正确剩 60，记录却只留下两笔 +50。2.1.123 的记录列表也可能被多个线程同时改写，桥接不会强读或补造流水 |
| 产线分页不完整 / 节点达到上限 / 区块未加载 | 只缺产线页时等待下一轮，完整库存仍可用。网络覆盖或库存无法核实时，停用该快照并说明原因。桥接不强制加载区块 |

点「可取库存」恢复原搜索。点「用于备货」临时替代 F8 主网，保留背包与独立来源。手填仓需自行核对是否重复。Esc 关闭后撤销临时来源。原有 F8 和管理员 `/saexport` 保留。

## 隔离验收

使用 E 盘全新本地世界，仅监听 127.0.0.1。测试客户端以临时非 OP 生存玩家模拟真实方块交互、搜索和按钮点击，截图取自游戏帧缓冲。造网、设置研究、给机器供电、改向和撤权均由测试夹具执行，发布的桥接只读。实验未改 Networks、未开启流量记录。

| 检查 | 结果 |
|---|---|
| M1 主流程 | 同版本普通玩家一次右键打开[独立界面](screenshots/analyzer/acceptance-summary.png)，11 节点、49 种、1,000 J。[四个网格订单](screenshots/analyzer/acceptance-plan.png)需 4 个下界之星，抵扣 3，缺 1。相邻网络只含 17 个绿宝石，另一网络读取 3,456,789,012 个金锭。控制台导出 JSON 共 2,549 条 |
| L1 供料和回流 | 扩为 20 节点，关记录且电炉未供电时已显示两组方向。供电后在可取库存核对成品。第一次固定时刻检查过早，存档已有产物，客户端当时尚未收到。改为在超时前等待新序列和成品同时出现，在新世界通过 |
| L2 权限与更新 | 最初账号没有电炉研究，4 个接口隐藏相邻机器信息。仅解锁测试账号电炉研究，保持非 OP，同一界面自动更新。取消圆石推送方向后[旧箭头消失，回流仍在](screenshots/analyzer/line-changed.png)。撤销分析权限后流向与库存同时清空，服务端订阅和观察计数归零 |
| 跨版本 | 在另一新建副本用 2.6 客户端连接 2.5 桥接，原库存可查，产线页[提示更新服务端桥接](screenshots/analyzer/legacy-fallback.png)。另一非 OP 测试账号被拒绝交互后仍可按 F8 打开备货页。未联机测试反向组合 |
| 协议和备货 | 协议 1 保留，双方支持能力位 2 才发送产线页。单页最多 32 行、总数上限 4,096、单包不超过 24 KiB。离线检查通过分页、跨会话、无效方向、过期、旧桥接、64 位数量、883 个固定配方目标及档案回归 |

20 节点网络从点击到服务器开始发送约 161 ms，首轮 4,437 字节、3,863 µs，解锁后有一轮 4,320 字节、1,973 µs。仅为本机样本，包含权限与编码开销。未在高负载生产服实测。隔离服缺少 SlimeGlue，GuizhanLib 使用 1.21 备用语言文件。需要服主另行核对实际插件构建、研究、跨领地和共享仓规则。2.5 的 A1–A9 完整记录独立保留，本版只列本轮复测范围。

## 安装与回退

| 产物 | SHA-256 |
|---|---|
| [Fabric 客户端](../build/libs/slimeaddition2-2.6.0-alpha.1.jar) | `C0571A4E86194A8494C6B5B28B473FF241ABA8B5DB904E88F1C44DF83B6E5D74` |
| [Paper 桥接](../server-bridge/build/libs/slimeaddition2-server-bridge-2.6.0-alpha.1.jar) | `8DF68976106ECB6372B85C0334742D7CA78E870147F91547350693122FBD6EDA` |

1. 备份现有双端 JAR、客户端 `config/slimeaddition2` 与服务端 `plugins/SlimeAdditionBridge`。客户端 Minecraft Java 1.21.11、Java 21、Fabric Loader 0.19.3、Fabric API 0.141.6+1.21.11。游戏关闭后在目标实例 mods 中只保留一个启用的 SlimeAddition 2 版本。
2. 隔离验证使用 Paper 1.21.11-133-55000b1、Slimefun 实际版本 `2f2a286-Beta`、NetworksExpansion 注册名 `Networks` 版本 `2.1.123`。桥接按插件运行时版本启用分析。缺少 Networks 或版本不符时保留导出。安装在服务端 plugins 目录，生产替换由服主另行安排维护窗口。日志应有 `Read-only Networks analyzer v1 enabled`。
3. 配置文件为 `plugins/SlimeAdditionBridge/config.yml`，`enabled` 默认 true，`debug` 默认 false。普通分析权限 `slimeaddition.bridge.analyze` 默认 true，同时核查 Slimefun 使用权、保护与菜单权限。导出权限 `slimeaddition.bridge.export` 默认 OP。实服保护规则未核实时，先禁用分析或限制权限。不要复制测试夹具、世界、离线设置或数据库。
4. 如需回退，关闭分析界面，在维护窗口还原原双端 JAR 和配置。无需迁移库存档案。已保留 2.5 产物。指定的 DT 客户端实例仍为 2.4，未执行安装。

## 在源码工程复现

构建使用 Java 21 和项目的 Gradle 缓存，不会启动服务器。

```powershell
$gradle = 'E:\Dev\tools\gradle-9.8.0\bin\gradle.bat'
$cache = 'E:\Dev\SlimeAddition\.gradle-home'
& $gradle --gradle-user-home $cache --offline --console plain checkPlanner build
& $gradle --gradle-user-home $cache --offline --console plain --project-dir server-bridge build
```

仅在已同意 EULA 的新建本机隔离世界复测。按工程中 `docs/NETWORK_ANALYZER_M1.md` 的隔离要求准备 Paper 副本，编译 `tools/m1/BuildFixture.ps1`，将输出的测试夹具和 **2.6** 桥接放入副本。固定监听 127.0.0.1，禁用 RCON、查询，启动参数加 `-Dsa.disposable=true`。**夹具会更改测试世界、清空临时账号背包、修改研究和供电，严禁用于常用世界。**

在新世界依次执行 `tools/m1/TestClient.ps1 acceptance 25865 PlainTester`、`tools/m1/Peer.ps1 LineTest line 25865`，端口替换为副本端口。只使用新建的 LineTest 临时档案，第二次测试须从未解锁状态开始。分别核对 `LAB PASSED acceptance` 和 `LAB PASSED line`。测试结束仅正常停止本次副本，并恢复临时登录和协议设置。

复测旧桥接时，另建同条件副本，只放入 **2.5** 桥接与夹具，使用上一步已编译的 2.6 测试客户端。运行 `tools/m1/Peer.ps1 OldBridge legacy 25866`、`tools/m1/Peer.ps1 Restricted deny 25866`。独立客户端界面测试可在联机测试后执行 `tools/m1/TestClient.ps1 ui`。
