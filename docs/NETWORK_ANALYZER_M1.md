# 网络分析仪 · 2.5.0-alpha.1 交付与验收

2026-12-16 · [项目书](NETWORK_ANALYZER.md) · [玩家说明](../README.md) · [联调摘录](NETWORK_ANALYZER_TESTS.txt)

**可在隔离环境使用。** 非 OP 生存玩家主手空手右键一次，打开独立分析界面，按当轮可取库存计算订单。A5 的原生进出明细受上游并发模型与漏记限制。未连接 MFHA，未部署，未改玩家档案，也未重启现有服务。

![独立分析界面，GUI 2，854×480](screenshots/analyzer/summary.png)

## 玩家操作

1. 到已授权的网络控制器旁，主手空手、不潜行，右键。无需命令、坐标、逐页 F8 或导出权限。位置显示世界名和控制器坐标。节点含控制器，储能取本轮根就绪时的 J，未测发电量或功率。
2. 输入物品名称或 ID 搜索，滚轮或按钮翻页，悬停核对标识和数量。小窗口点「节点分类」，[宽屏](screenshots/analyzer/wide.png)直接看右栏。进出记录仅在有可安全读取的样本时可点。关闭记录时请核对「物品流量查看器」。当前插件若显示「插件未提供线程安全的记录快照」，重新开启记录也不能解决。
3. 点击「用于备货」。按档案原有的订单和配方库开关计算。首次使用可在「配方库」启用 MFHA 库，搜 `NTW_GRID` 建单。当前网络临时替代整个 F8 主网，联网抽屉只列明细，背包、独立仓与手填仓继续按原规则抵扣。旧手填仓若包含主网副本，请在来源管理里核对归属或停用。搜索、排序和翻页均不改变用于计算的物品范围。
4. 「返回分析」保留搜索和本次备货界面。Esc 退出分析或关闭备货主界面即停止订阅。再按 F8 恢复原来源。保存订单仍按原规则写入档案，实时库存不写入。没有桥接、Networks 缺失、版本不匹配时继续使用 F8，普通方块保持原交互。

![4 个网格需要 4 个下界之星，抵扣 3 个，缺 1 个](screenshots/analyzer/plan.png)

## 产物与部署前核对

| 产物 | SHA-256 |
|---|---|
| [Fabric 客户端](../build/libs/slimeaddition2-2.5.0-alpha.1.jar) | `0F840B6B9CB1231780B585FF3941A9D5EAF4DF41D0448358B691569DEEABA7EB` |
| [Paper 桥接](../server-bridge/build/libs/slimeaddition2-server-bridge-2.5.0-alpha.1.jar) | `5A1E76DD33421A63F1352905559BBA0A121BAD3777F642DC9AB3D37D45FC1A79` |

- 本工作区无 Git 元数据。开工时已核对 2.4 的变更记录、安装日志、实例与构建 JAR。原客户端 2.4.0-alpha.1 的 SHA-256 为 `0648DCF17B5862D0BFC7F940F927546F3BC751CF8DAF388A5C1DEDBADDB438A4`。原桥接构建 2.1.0-alpha.1 为 `9A7229D46358069F30571B02E8DC62FBF84DFF196B47AD3E9A72B2196C74C0FE`。旧测试服插件目录另有 2.0.0-alpha.1，未用作新桥接。旧产物均保留。
- 客户端使用 Minecraft Java 1.21.11、Java 21、Fabric Loader 0.19.3、Fabric API 0.141.6+1.21.11。新增 networking-api-v1，隔离实例实际加载 5.1.6+6b6d71a53e。
- 本次使用 Paper 1.21.11-133-55000b1，启动 JAR 为 `2B1E11C038D4EA44D7932C3BBD00C41B120F7E5B7824DD008FDC4DD18E5E8DB1`。Slimefun 文件名虽为 f172239-Beta，内置版本是 **2f2a286-Beta**，SHA-256 为 `1D3B268A66CB407F4545C274BE946DBAF75227F8351BD56528005476D5434A13`。NetworksExpansion 注册名为 **Networks**，版本 **2.1.123**，SHA-256 为 `841B2FE83B324BACE06D3BEB60197D1705B70532993B64E4B3B82ECE74AC1667`。同服另有 GuizhanLibPlugin Build 62、InfinityExpansion UNOFFICIAL 和 JustEnoughGuide 2.1.56。
- 桥接按 Slimefun 与 Networks 的运行时版本字符串启用分析。服主部署前须比对实际构建、研究解锁、领地插件接入 Slimefun 的情况、跨领地及共享仓访问规则。隔离服提示未安装 SlimeGlue，无法据此确认 MFHA 的全部保护模块。未核实时先设置 `enabled: false` 或收回分析权限。禁止把测试服配置、数据库、世界、测试夹具或离线认证设置带到实服。

### 安装与回退

1. 备份现有双端 JAR、`config/slimeaddition2`、`plugins/SlimeAdditionBridge` 及自定义配方。客户端关闭后，目标实例 `E:\Minecraft\.minecraft\versions\DT-1.21.11-Fabric\mods` 仅保留一个启用的 SlimeAddition 2 JAR，保留 Fabric API。
2. 服务端由服主在批准的维护窗口按正常插件更新流程替换桥接。依赖 Slimefun，Networks 为软依赖。不要把插件依赖打入桥接。启用后检查日志中的 `Read-only Networks analyzer v1 enabled`。仅出现 `Export only` 时核对配置、依赖与构建。原 `/saexport [文件名.json]` 仍写在插件目录，权限 `slimeaddition.bridge.export` 默认 OP。
3. `plugins/SlimeAdditionBridge/config.yml` 中 `enabled` 默认 true，`debug` 默认 false，启动读取。测试时开启 debug 可记录订阅数、耗时与载荷字节数。普通玩家权限 `slimeaddition.bridge.analyze` 默认 true，可由权限插件否决。必须同时通过方块交互、Slimefun 使用权、保护管理器以及有关菜单的打开检查。此权限不授予导出权限。先用两名普通账号分别验证自己的、拒绝访问的和跨领地的网络。
4. 回退时让玩家关闭分析界面，必要时先撤销分析权限。按维护流程恢复之前的桥接与配置，或禁用分析后仅保留导出。关闭客户端后还原旧客户端 JAR。保留原配方和玩家档案。2.5 未引入库存存档迁移。没有执行生产安装、热加载或服务重启。

## M0 对照

在 E 盘 `run/m1` 下为每次启服新建目录和世界，仅监听 127.0.0.1。经用户确认 EULA 后使用离线临时普通账号。测试夹具负责造网、装填、能量设值和故障注入。客户端用 Fabric 的真实方块交互、屏幕与按钮发送操作，测试截图为游戏帧缓冲输出。未手动操作物理鼠标或登录正式账号。

| 对照点 | 原生读数 | 桥接与说明 |
|---|---|---|
| 点击 | 控制器主手 ALLOW，网格和电表由 Slimefun 打开原菜单 | 只观察未取消的主手事件。受限账号 DENY 时没有订阅 |
| 生命周期 | 默认 custom-ticker-delay 为 10。隔离日志多个不同根实例，异步 ForkJoinPool 工作线程，首次可能只有 1 个节点 | 仅对已订阅控制器发布本轮时间、实例标记和根电量。主线程回查当前根，换根丢弃未发的结果。不会长期保存旧根 |
| [网络探针](screenshots/analyzer/m0-probe.png) | 11/8000 节点，49 种共 62 件 | 含控制器。网桥、监控器、仅输入监控器、网格、存储单元、入口、出口、电力节点、电表和流量查看器各 1 个 |
| [网格第一页](screenshots/analyzer/m0-grid.png)与[第二页](screenshots/analyzer/m0-next.png) | 48 + 1 种，抽屉下界之星 3，单向输入抽屉的钻石 31 未出现 | 可取 49 种，星 3，钻石未计入。原版与粘液铜锭各 8 和 5 |
| 电力 | 原生电表第 4 槽说明为 1000 J | 网络电力节点 1 个，根就绪时 1000 J。另测 0 和 750 J，未测 Slimefun 发电或燃料 |
| 调用成本 | 首次调用网格同款 View 的一次观测为 3,941 µs | View 可复用旧缓存。桥接按需调用同源的长整型聚合函数取新结果。该函数可能填充插件缓存、触发存储定位事件，未调用取料、发电、重建网络或主动加载区块 |

## M1 验收

所有“通过”均限于列出的隔离条件。测试入口在 `tools` 和 `src/test`，发布包不含这些类。

| 编号 | 结论 | 证据与边界 |
|---|---|---|
| A1 | 通过 | 非 OP 生存玩家无导出权限。主手空手一次打开，普通箱子仍能打开。另一账号的交互由测试保护监听器取消，未建立订阅，F8 可用。真实领地规则待核 |
| A2 | 通过 | 关闭 A 再点相邻独立 B，[只有 17 个绿宝石](screenshots/analyzer/second.png)。旧会话与乱序更新另由协议测试注入 |
| A3 | 通过 | 两页网格、抽屉、只进不出存储同 M0。客户端不翻原生菜单，32 行一包完整接收两包。缺页以及跨页使用末行大数有独立回归 |
| A4 | 通过 | 预置 4 个网格订单和含 3 颗星的旧主网。背包空，[搜索](screenshots/analyzer/star.png)后点用于备货，实测总需 4、抵扣 3、缺 1。返回保留筛选，关闭后旧快照仍在 |
| A5 | **原生明细未通过，降级通过** | 原生存储单元连续存 50、50，实际取回 40，库存剩 60。记录只留两笔正数。开启时[说明并发限制](screenshots/analyzer/flow-unavailable.png)，关闭显示关闭。[安全列表合成样本](screenshots/analyzer/flow-synthetic.png)以相同毫秒注入两笔 +50 和一笔 −40，另有一笔超窗，重复刷新均得 100 / 40 / +60。此结果不代表原生记录完整 |
| A6 | 通过 | 夹具改变电力节点电量，实际读取 1000 → 0 → 750 J。只检验储能，并未运行发电机测试 |
| A7 | 通过 | [超载 10/10](screenshots/analyzer/limits-overload.png)禁用库存，[离开范围](screenshots/analyzer/limits-range.png)、换到下界、撤权、拆除和断线清理会话。[远端区块卸载](screenshots/analyzer/chunk-unloaded.png)后识别节点从 135 降至 85，23 个石英不再抵扣，显示覆盖不完整。夹具确认 20 秒后区块仍未加载 |
| A8 | 通过 | 无桥接的原生控制器、网格、探针、电表和 F8 正常。无 Networks 时客户端没有分析通道，F8 正常，控制台导出 2,267 条。协议 99 客户端点击无分析界面，F8 正常。完整环境导出 2,549 条，两份 JSON 均解析并核对条数 |
| A9 | 隔离样本通过 | 两个非 OP 客户端循环开关，同一轮双人共用一次聚合，离线后订阅与观察数均为 0。[两个抽屉合计 3,456,789,012](screenshots/analyzer/large.png)。4,096 行是协议合成样本，未在实服压测 |

### 性能记录

- 本机 49 行网络首次从交互到服务端开始发数据约 214 ms，首轮采样含校验和编码 15,196 µs，共 3,876 字节。随后四次分别为 5,123、2,223、2,364、1,578 µs，各 3,849 字节。受根轮转、JVM 预热和测试环境影响，未测显示器端到端延迟。
- 两人交叠的一轮共 7,725 字节、2,088 µs。相邻的 `mspt` 五秒窗口整服平均 / 最小 / 最大为 2.5 / 1.1 / 59.5 ms，包含登录和世界运行成本。字节为插件载荷长度，未计网络封装、压缩和重传。单条结果不能外推至大服。
- 合成 4,096 行、128 页、分页载荷 279,124 字节。客户端测试覆盖截断、超长消息、重复 ID、旧会话、乱序、缺页、真实空库存和未知库存。另跑 `checkPlanner` 的 883 条固定路线及隔离 `UiSmoke` 的三种窗口尺寸。

## 实现边界

- 通道 `slimeaddition2:analyzer` 复用现有连接。Fabric 看到通道才发 Hello，协议 1，能力位 1。服务端只接受握手、心跳和关闭。坐标来自 Paper 交互，身份由连接绑定。主线程复核世界 UUID、控制器坐标、方块数据实例、材料、8 格范围、权限、已加载节点和可输出监控器目标。没有固定的“控制器本人”字段，因此按现有使用权判断，不能替代服主的私有仓规则。
- 约每 2 秒按控制器分组采样。每次按玩家校验后共享汇总。Header 带会话、递增序号、根时间、节点类型、超载、储能和可用性。Page 每包最多 32 行，单包上限 24 KiB，End 校验同一序列。4,096 行以上明确停用该快照。完整快照约 6 秒未更新即过期，心跳约 2 秒，服务端超时 10 秒。上一批在新批收齐前仅在有效期内保留，缺页或撤权立即失效。
- 库存使用 `getAllNetworkItemsLongType()`，不累加组成明细。Slimefun 按 ID，普通物品按原版 ID，其余元数据物品按单位样本序列化 SHA-256 隔离。自定义物品可能无法与旧版 F8 的本地指纹匹配，不按同名推断。数量为 long，汇总溢出或来源无法核实时不可用于备货。读取为当轮插件可见的可取范围，不承诺跨设备事务一致性。
- 此构建 `ItemFlowRecord.getActions()` 的外层为 ConcurrentHashMap，原生值为 ArrayList。主线程点击和异步设备都可能写入。生产代码拒绝遍历这种列表，仅支持可安全迭代的 CopyOnWriteArrayList。未修改上游、开关或历史数据。单元提取路径可能在更新请求已收数量之前记账，未留下负数。后续需上游提供安全快照和完整事件，再校准真实路径。不能用库存差值补造进出量。
- 未覆盖全部仓储插件、无线跨区、多服代理、复杂自定义物品、长期高负载和实服权限组合。M2 至 M4 的拓扑、预测与供电诊断不在本次交付中。

## 复现

在项目根目录执行以下命令，使用本项目的缓存。构建不启动服务。

```powershell
$gradle = 'E:\Dev\tools\gradle-9.8.0\bin\gradle.bat'
$cache = 'E:\Dev\SlimeAddition\.gradle-home'
& $gradle --gradle-user-home $cache --offline --console plain checkPlanner build
& $gradle --gradle-user-home $cache --offline --console plain --project-dir server-bridge build
Get-FileHash build\libs\*2.5*.jar,server-bridge\build\libs\*2.5*.jar
```

客户端隔离回归可用 `tools/m1/TestClient.ps1 ui`。测试脚本只向 `run/m1/client` 副本加入额外入口。第一次准备副本时将隔离用的中文 options.txt 和资源包放入该副本的 run 目录。

联机复现只使用经授权的、接受 EULA 的新建本机测试世界。使用独立空闲端口，`server-ip=127.0.0.1`，关闭 RCON 和查询。本次使用临时离线账号和空权限表。不要复制现有世界、用户数据或数据库。用 `tools/m1/BuildFixture.ps1 -PaperHome <隔离分发目录>` 编译，夹具 JAR 仅可放进一次性测试副本。启动参数须显式指定 `-Dsa.disposable=true`。**夹具会建方块、清空测试玩家背包、注入库存、传送并拆除控制器，严禁部署到常用世界。**

- 无桥接副本执行 `tools/m1/TestClient.ps1 m0 25850 Probe`。有桥接副本先运行 `tools/m1/TestClient.ps1 release 25853 Verify`。测试机保留了构建依赖缓存，端口按新副本替换。
- 同一版本的后续独立客户端可执行 `tools/m1/Peer.ps1 PeerOne watch 25853`，另开一份用 PeerTwo。依次用账号与模式 `SafeSample safe`、`FlowTest flow`、`BreakTest break`。拆除测试排最后。拒绝交互可用 `Restricted deny`。协议不匹配用 `TestClient.ps1 wrong` 生成临时协议 99 副本，下一次正常测试会从源码恢复版本。
- 区块测试在新副本中使用视距和模拟距离 3，运行 `tools/m1/Peer.ps1 Chunks chunk 25854`。专用夹具在准备阶段用加载票建 133 个网桥和远端单元。首次只移除末端票时，邻接票让末端仍加载，断言失败。改为移除夹具的全部加载票，记录真实 ChunkUnloadEvent 与后续 isChunkLoaded=false 后通过。桥接从未申请加载票。
- 超载副本只调低测试环境 Slimefun 的 NTW_CONTROLLER.max_nodes 到 10，执行 `TestClient.ps1 limits 25852 Limits`。无 Networks 副本不装夹具，执行 `Peer.ps1 NoNetworks absent 25851`。联机记录以日志中的 LAB PASSED 和具体断言为准。结束后仅向本次创建的测试进程发送正常 stop，恢复临时协议与登录设置。
