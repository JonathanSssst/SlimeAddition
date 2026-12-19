# SlimeAddition 2 项目知识库

更新于 2026-12-17。面向在该服游玩粘液科技的 Java 版客户端 Mod 项目。开发流程、范围和验收见 [DEVELOPMENT_PLAN.md](DEVELOPMENT_PLAN.md)。历史决策见 [CHANGELOG.md](CHANGELOG.md)。

## 1. 证据与适用范围

- 压缩包为 `E:\Users\Administrator\Desktop\plugins.zip`，170,509,716 字节，共 570 个条目。前期使用只读的归档查看，分析根级 JAR 的 `plugin.yml`、少量配置键、相关类名及内置语言条目。后续仅将选定插件 JAR 复制到隔离测试目录，生产数据库和个人数据不参与导出。
- 根级 `plugins/*.jar` 是候选启用插件。`plugins/.paper-remapped/`、嵌套依赖库与 `.jar.disabled` 在清点时单列。数据目录和 `enabled: true` 仅表明这份包里的配置情况，加载情况、玩家权限、版本与服内行为需要现场核对。
- 官方 Wiki 页面取得了 Getting Started、Enhanced Crafting Table、Cargo Management 及开发者 Researches 等索引条目，连接在传输中超时。通用玩法脉络结合包内线索整理；该服配方数量、解锁条件、随机概率和机器效率等数据待测。 [Slimefun 官方 Wiki](https://github.com/Slimefun/Slimefun4/wiki)
- 玩家具备后端权限，决定优先交付客户端 Mod。客户端可以核对自身背包及玩家正常打开的界面，菜单是否曝光精确库存、内部标识和工作站状态取决于版本及布局。旧 1.0 工程和旧知识库未作为本轮依据。

## 2. 该服可复查的插件线索

下表路径相对于压缩包的 `plugins/`。样本变化时先比对文件名、描述与校验值，再核对玩家打开的菜单。

| 对象 | 归档内位置 | 本轮核对结果 |
| --- | --- | --- |
| Slimefun | `Slimefun-f172239-Beta.jar` → `plugin.yml`、`git.properties`；`Slimefun/Items.yml`、`Slimefun/Researches.yml` | 描述版本 `2f2a286-Beta`，内置 Git 短号 `2f2a286`。`Items.yml` 有启用的 `ENHANCED_CRAFTING_TABLE`、`BASIC_CIRCUIT_BOARD`、`ADVANCED_CIRCUIT_BOARD`、`ELECTRIC_MOTOR`、`COPPER_WIRE`、`ELECTRIC_DUST_WASHER`、`ELECTRIC_INGOT_FACTORY`、`CARGO_MANAGER`。类中有洗矿、磨矿、熔炉、电网和货运实现 |
| JEG | `JustEnoughGuide-2.1.56.jar` → `plugin.yml`；`JustEnoughGuide/config.yml` 第 10–12、36、108、111 行 | `pinyin-search`、`bookmark`、`rts-search`、`auto-add-recipe-complete-button`、`recipe-complete` 在归档里为 `true`，`max-recipe-completion-times` 为 `3456`。JAR 中有配方补全和指南历史类。实际界面由普通权限角色核对 |
| NetworksExpansion | `NetworksExpansion-2.1.123.jar` → `plugin.yml`、`lang/zh-CN.yml`；`Networks/config.yml` | 插件名 `Networks`，含 `NetworkGrid`、`NetworkGridNewStyle`、`NetworkProbe`、`AutoCrafter` 和 `AdvancedAutoCrafter` 等。语言条目 `NTW_MONITOR` 说明监控器用于对接方块；`NTW_AUTO_CRAFTER` 写明需要合成蓝图；`NTW_EXPANSION_SMART_NETWORK_CRAFTING_GRID_NEW_STYLE` 说明可查看和存取网络物品。需实测终端如何呈现分页、搜索和精确数值 |
| InfinityExpansion | `InfinityExpansion-UNOFFICIAL.jar` → `plugin.yml`；`InfinityExpansion/config.yml`；`Slimefun/Items.yml` | JAR 版本为 `UNOFFICIAL`，含 `Quarry`、`GeoQuarry`、`VoidHarvester`、`StorageUnit` 和 `SingularityConstructor`；配置有启用的 `INFINITY_QUARRY` 和 `INFINITY_FORGE`。实际生产路线应按本服构建取样 |
| SlimeHUD | `SlimeHUD-Build 18 (git 73ee41b).jar` → `plugin.yml`；`SlimeHUD/config.yml` | 描述为对已放置粘液物品显示可切换 HUD。需要实测 HUD 内容后才能知道玩家能据此排查哪些问题 |
| ExtraGear、ExtraTools | `ExtraGear-Build 2 zh-CN(ybw0014) (git ff13031).jar`、`ExtraTools-Build 6 (git 204b2a5).jar` → 各自 `plugin.yml` | 两者均依赖 Slimefun。装备和工具用于检验配方适配以及耐久、附魔对识别的影响 |
| GuizhanLibPlugin | `GuizhanLibPlugin-Build 61 (git 7bc1f09).jar` → `plugin.yml` | 描述版本为 `Build 62 (git aad97af)`，比文件名准确地反映这份归档所读的内置版本 |
| 可选对照 | `.jar.disabled` 的根级文件 | InfinityExpansion Build 16、InfinityExpansion2 preview、SlimefunTranslation、ResourcePackHost 与另一构建的 ProtocolLib。版本对照先保留元数据，启用后再验证菜单 |

改版时可用以下 SHA-256 核对关键 JAR。

| 对象 | SHA-256 |
| --- | --- |
| Slimefun | `1d3b268a66cb407f4545c274be946dbaf75227f8351bd56528005476d5434a13` |
| JustEnoughGuide | `8f75c7c5e29e4a8a3fafe49da29a42f1bf2d036d2fc3655cb3c3a9745ac1160e` |
| NetworksExpansion | `841b2fe83b324bace06d3beb60197d1705b70532993b64e4b3b82ece74ac1667` |
| InfinityExpansion UNOFFICIAL | `9fb8897436031cdf5a2d2ce0a7c1b6d28d28d948416474f49d1f7496081c43a4` |
| SlimeHUD | `aacc36184a56391c06e272a512636c00da096ce6bb604f6c53bc52ee06f28e5d` |

上游资料可用来找概念与接口。不同分支和构建以归档证据与实际界面落地。 [JustEnoughGuide](https://github.com/balugaq/JustEnoughGuide) · [NetworksExpansion](https://github.com/ytdd9527/NetworksExpansion) · [InfinityExpansion](https://github.com/Mooy1/InfinityExpansion) · [SlimeHUD](https://github.com/SchnTgaiSpock/SlimeHUD) · [ExtraTools](https://github.com/Sfiguz7/ExtraTools)

## 3. 实现时可复用的约定

- **物品身份。** 原版注册 ID 和附属物品身份各有自己的匹配规则。同名附属物品、带动态提示的物品、自定义材质和原版同底材物品均需要碰撞样本。游戏对象转换为本地快照前保留原始可见名称，以便玩家复核。
- **配方数据。** 记录成品数量、输入数量、输入槽位或顺序、工作站、选定来源与证据日期。对普通、无序、大型和随机产出配方分别记样本类型。解锁状态与工作站可用性单独记录，同一配方可在不同玩家进度下复用。
- **库存数据。** 记录来源、是否看完、时间和计数可靠度。背包、插件界面下方的玩家槽位、网络结果页分别处理；同一个网络的不同分页合并到一个逻辑来源，并标明搜索或分页覆盖范围。`0` 表示已核对为零，`未知` 表示无法定量。大数须按布局解析，`1.2M` 或 `∞` 不能直接当作精确数量。
- **项目存储。** 源码、构建与材料优先留在 `E:\Dev\SlimeAddition`，Gradle 用户目录与测试实例也使用 E 盘位置。采集样本只保留复现所需的菜单结构、物品与数量，对玩家名、服务器地址、坐标和聊天内容脱敏。

## 4. 首轮实服采样清单

| 样本 | 记录字段 | 支持的判断 |
| --- | --- | --- |
| 客户端环境 | Minecraft 版本、Java 版本、已用加载器及相关显示 Mod | 选择 Fabric 目标兼容组合及菜单冲突验证范围。压缩包内的 `api-version` 属于服务端插件声明 |
| Slimefun 核心目标 | 从指南到最终成品，记录所有已选配方、每批数量、研究提示与工作站 | `2.0.0` 首条完整路线。优先看电动淘洗机，证据不足时换成另一件能当场验证的核心机器 |
| JEG 变化样本 | 普通配方、机器加工配方、锁定提示、含补全按钮的布局 | 捕获的数据范围、可靠的菜单特征与回退时机 |
| Networks 网格 | 普通或新式终端、搜索前后、翻页前后、普通数值与大数、同库两个入口 | 后续库存快照的覆盖范围、去重和精确计数策略 |
| 后期路线与装备 | InfinityExpansion 一条确定性路线、一个 ExtraGear 装备、一个 ExtraTools 工具；按现场可用性附一条随机路线 | 工作站、同名物品、耐久与附魔、固定和随机产出边界 |

## 5. 可选服务端方案的接口线索

2026-12-16 对原归档中两个 JAR 进行静态接口核对，适用于第 2 节记录的构建。

- **Slimefun 配方与研究。** `SlimefunItem` 提供 `getId()`、`getRecipe()`、`getRecipeType()`、`getRecipeOutput()` 和 `getResearch()`，还可按物品栈识别粘液物品。`PlayerProfile.hasUnlocked(...)` 可核验个人研究；可读取已拿到的 `MachineRecipe` 的输入、输出和耗时。机器配方的采集方式仍需按实现验证。
- **Networks 库存与调度。** `NetworkRoot` 有以 `long` 计数的网络存量方法，也有带位置的 `requestItem(...)` 和 `addItem(...)`。`GridItemRequest` 带玩家信息，`AutoCrafter` 有蓝图有效性检查。方法可见性提供了适配入口；库存的可取用范围、访问权限、缓存时点、并发扣料以及如何安全提交生产须用该服构建实测。
- **机器排障。** `EnergyNet` 可定位能源网络并读取发电机、电容、用电设备集合。能否判断某台机器正在缺电、等待原料或输出堵塞，还取决于该类机器如何公开状态与库存。

## 6. 内置库与可选导出 · 2.1.0-alpha.1

- 本地 Paper 1.21.11 加载了 Slimefun、GuizhanLibPlugin、InfinityExpansion、Networks 和 JustEnoughGuide。使用测试服默认配置，未加载 ExtraGear、ExtraTools。最新桥接代码已构建，尚未重新启动 Paper 验证。当前内置数据来自此前成功导出的 schema 1 文件 `run/recipe-server/plugins/SlimeAdditionBridge/recipes.json`，时间为 2026-12-16 13:04:02 UTC+8。
- `/saexport` 需要 `slimeaddition.bridge.export`。桥接端枚举运行时启用物品的输出、槽位、工作站和可用研究字段，写完关闭文件后再替换。新构建不再导出整份插件清单。研究字段不能证明玩家已解锁。
- 日志里的 1,045 个注册物品、1,470 条配方快照与桥接枚举口径不同。2,549 条记录中有 1,603 条空的 `slimefun:null` 和 3 条无材料的采集项。其余 943 条里，8 条产出与注册 ID 不一致的原版覆盖暂不选路线，52 条获取方式不展开。最终 883 条进入计算，55 条只给获取提示。洗矿、交易、掉落、多方块和奇点展示数量等不可当作固定耗材。
- `python tools/make_catalog.py run/recipe-server/plugins/SlimeAdditionBridge/recipes.json` 在根目录生成精简资源。它保留 946 条含提示的记录，过滤与重复槽位合计由 Java `RecipeCatalog` 统一执行。`checkPlanner` 核验同时间原始导出和内置库解析结果一致，逐个目标空库存试算，当前触达循环的目标数为 0。覆盖中文搜索、十六进制色码、ID 空格、整数校验、手填覆盖、铜线、电动马达、电动洗矿机、网格和无尽工作台。
- Slimefun 构造 `CustomItemDataService` 时传入 `slimefun_item`。客户端尝试从物品 custom data 内的 `PublicBukkitValues` 读取 `slimefun:slimefun_item`。实服是否向客户端传递该字段有待验证。读不到时自定义物品使用本地指纹，可能无法自动抵扣对应粘液材料。
- 目录优先级为当前档案手填、实例 `config/slimeaddition2/import/recipes.json`、JAR 内置库。外部文件存在且有效时整体替换基础库。旧版已合并的配方无法可靠区分来源，保留旧值。开关字段 `useCatalog` 缺失时按服务器名称或地址是否包含 mfha 判定。
- `tools/UiSmoke.java` 只在隔离副本 `run/ui-smoke` 注册为额外 client 入口。它在 Fabric 开发客户端标题界面调用面板控件，测试启用、翻页、中文搜索、建单、重开、缺料过滤和库存替换。截图位于 `docs/screenshots/`。发布 JAR 不含测试入口。这个测试没有登录 MFHA，也没有测试真实输入法和服务器下发物品。
- 本地测试服保持关闭，已设置仅绑定 127.0.0.1、开启在线验证、恢复 eula=false。后续启动先由用户确认协议。管理测试程序只操作对应会话，使用正常关停流程。

## 7. 材料树与客户端渲染 · 2026-12-16

- MaterialTree 使用 Planner.Result 的工序和实际批次输入。最后一条工序是根，子项按 ID 排序。每个可见材料首次出现时显示整单合计，后续引用仅显示当前边的用量。折叠后重新分配首个可见位置，隐藏的分支仍参与需求和库存运算。循环节点、库存充足项和没有确定配方的物品是叶节点。
- 工序与缺料视图用同一份计算结果。获取方式优先使用工序工作站、导入提示，部分原版材料给出常见途径，未知时引导查指南。用量为固定配方计算值，概率获取保留提示。
- 1.21.11 的 PressableWidget.renderWidget 为 final，自绘按钮通过 drawIcon 实现，保留 ButtonWidget 的按键与焦点逻辑。仅加载所需 Fabric API 模块时，测试客户端资源管理器未加载模组图标，标题改为直接绘制像素图形，模组列表仍使用原 PNG。
- 隔离客户端以 854×480 和 GUI 缩放 2 运行，面板逻辑宽 427、高 240，可见 5 行。树形验收使用电动马达 3 个、仓库已有电磁铁 3 个和粘液铜锭 2 个，以及网格 4 个。全量测试检查每种材料的总计行唯一、子边数量与输入一致、获取文案非空。

## 8. 物品图标 · 2.2.1-alpha.1 · 2026-12-16

- ItemIcons 按当前资源包的命名空间、文件名和别名匹配专属 PNG。多帧纵向贴图显示第一帧。材质包声明的格式版本与当前客户端不完全匹配，实例已记录启用。未改动目标实例的 options.txt 和资源包。不要使用普通 ZIP 解压流程重打包，该文件的目录名和本地头存在差异。游戏自身可读。
- 工具 tools/collect_materials.py 通过 javap 静态检查归档中的 NetworksExpansion、Slimefun、InfinityExpansion、JustEnoughGuide 注册代码，生成 assets/slimeaddition2/materials.json。当前 938 个粘液物品均有原版底材。专属图标缺失时先使用本面板收到的实际物品底材，再使用注册表映射。新手填且无底材的条目保留文字。物品身份与渲染完全分开。
- 在隔离 Minecraft 1.21.11 Fabric 实例仅启用原版和指定材质包，测试工具逐项用 NativeImage 解码，599 个条目成功匹配专属图标，含 547 个可计算成品。其余 336 个可计算成品可显示底材。全部目录底材通过客户端物品注册表查找。图标内容未逐项人工确认，插件升级后需重新核验。

## 9. 备货界面与回归检查 · 2.2.2-alpha.1 · 2026-12-16

- 窗口尺寸须除以实际 GUI 缩放倍数再计算布局。行区从逻辑坐标 83 开始，底部留 22，每行 15。可见行数按 (高度 - 105) / 15 向下取整，至少一行。渲染、滚轮、点击和分页都使用同一组尺寸。面板宽度达到 560 时显示侧栏，排除侧栏区域的树行点击。
- 摘要中的待备来自 Planner.Result.remaining。缺料种数取完整的 SHORTAGES 行数，同一材料只统计一次，不受收起分支影响。先备按缺料列表的首项提示，原料齐备后按步骤顺序找第一个需要生产的项目。共享行只展示本支数量，防止把整单批数当作额外加工需求。
- 保存订单后默认显示摘要。编辑模式保留原计划，修改后提示尚未保存，取消不会写档。改变窗口大小时保留备货单编辑内容。配方库和其他标签页的编辑内容仍需在切换前保存。
- tools/UiSmoke.java 仅用于隔离客户端。GUI 缩放 2 下从 854×480 调整到 1280×720 和 640×480，覆盖折叠、翻页、取消、改数量、缩放保留草稿、拒绝零数量、再制作完成与空档案。测试工程有单独入口，发布包不得包含 UiSmoke。

## 10. Networks 与无尽生物模拟 · 2.3.0-alpha.1 · 2026-12-16

- 核查隔离目录的 NetworksExpansion-2.1.123.jar。AbstractGrid 和 AbstractGridNewStyle 克隆展示物品，向说明尾部添加空行和 messages.normal-operation.grid.item_amount。中文资源为「数量: 数值」，MessageFormat 用 Locale.ROOT 格式化 Long。NetworksDrawer.getDisplayItem 用 icons.drawer.stored_item 显示「存储数量: 当前 / 上限」。DrawerManager 的总数来自 getTotalAmountLong，图标可替换，不能作为物品库存。
- NetworkStock 先看菜单和展示槽，再解析整数，拒绝错误分组、缩写、越界和大于容量的抽屉数量。对物品副本移除展示后缀再识别原版 ID、Slimefun PDC 或自定义标识，原始图标不改。普通箱子仍读取实际堆叠。
- 同一网格界面每次 F8 合并可见项，同 ID 后值替换。第一页时间作为 24 小时有效期起点。无法推断漏页、空槽代表的已移除物品或两个菜单的关系。更换筛选或物流变动请 Shift+F8 重扫。同一网络默认只保留一个 Networks 来源。未确认采集在本次连接内临时抵扣，有其他来源交集则暂停预览，保存要核对来源名。
- InfinityExpansion-UNOFFICIAL.jar 中 MobData 注册 MobDataCard.addDrop，MobSimulationChamber 调用 RandomizedSet.getRandom。tools/collect_simulation.py 从 javap 提取 22 种芯片、42 种物品、44 条关系，输出 simulation.json。Materials.ENDER_ESSENCE 实际 ID 为 END_ESSENCE。注册表包含模拟室和对应芯片时才显示，原有固定配方与采集途径保留，不把权重当固定概率或批次。
- 验证使用独立 Fabric 客户端构造带 Lore 和 PublicBukkitValues 的测试 ItemStack，覆盖 3,456,789,012、抽屉 63 / 10,000、跨页覆盖、来源冲突、临时抵扣和存档。模拟测试未连接 MFHA，未验证实服标题改写、非标准槽位或自定义物品元数据被移除的场景。

## 11. 单主网与库存总览 · 2.4.0-alpha.1 · 2026-12-16

- 用户确认只使用一个主网络。Networks 是固定的内部来源键，名称可以修改。取消面向玩家的编号引用。配方页从启用的目录、已知库存和原版注册表查找物品。同名项目可按 ID 选择。
- 沿用 schema 1，新 Stock 字段缺省为启用、独立、无自定义名称，旧 Networks 按主网展示。首次改写已存在的档案时保留同目录 .pre-2.4.bak。勿用旧版直接写入含来源归属的新版档案，旧版不识别停用、归属或分项时间。
- InventoryLedger 同时提供备货抵扣总计和逐来源明细。停用、归属主网、超过 24 小时的记录只供查看。归属主网的抽屉始终由网格提供计入总数的量，未采集到该物品时无法用抽屉推算全网。背包主栏与快捷栏在总览每秒重新读取。单独的物品时间戳防止只扫一页就把整张主网快照续期。
- 网格 F8 自动更新已读 ID，Shift+F8 重建主网，未出现的 ID 无法直接判断是否耗尽。普通箱子按 Fabric UseBlockCallback 记录的最近两秒点击、维度、方块坐标和界面行数关联，大箱子两半采用排序靠前的坐标。抽屉按说明中的容器 ID 识别，管理器排除。首次确认归属后按稳定键覆盖。缺少可靠标识时需人工确认，未知位置只按确认名称更新。背包和容器间转移后需要再次采集。
- 独立回归包括 64 背包、10,000 主网、8,000 联网抽屉、500 独立仓，合计 10,564。用原实例旧档案副本测试增量写入，原 109 项的数值和采集时间、标签、配方与订单一致，临时副本已移除。自动测试工程与发布入口分离。

## 12. 网络分析仪 · 2.5.0-alpha.1 · 2026-12-16

- [M0 / M1 记录](docs/NETWORK_ANALYZER_M1.md)含构建指纹、安装与回退。开工核实 2.4 客户端已在指定实例安装，2.1 为旧桥接工程版本。此次双端统一 2.5，保留旧 JAR 和实例。用户明确同意本次本机隔离测试使用 EULA 和临时离线账号。只使用新目录和新世界，未取得生产部署授权。
- Paper 1.21.11-133，Slimefun 实际 2f2a286-Beta，Networks 2.1.123。控制器的 Slimefun 数据和实际方块在主线程核对。普通玩家的有效右键在 MONITOR 阶段为 ALLOW，网格和电表已由 Slimefun 接管。桥接只观察，不取消交互。Slimefun.canUse、ProtectionManager 的 INTERACT_BLOCK 及相关菜单 canOpen 共同限制读取。保护系统未接入的领地需服主先核对。缺 Networks 或版本不符只保留导出。
- NetworkController 在异步 tick 内新建根并 put 到并发映射后发布 NetworkRootReadyEvent。观察到 ForkJoinPool 工作线程，默认约半秒换根，初期可能未发现所有节点。只对有订阅的控制器记录标量，主线程按世界、坐标、方块数据实例、根创建时间与实例标记复核。禁止从异步回调遍历玩家或世界。网格 View 可以缓存结果，桥接调用同源长整型汇总，包含可输出监控器仓储，禁止再逐抽屉相加。
- shared 目录是两端协议源，通道 slimeaddition2:analyzer，版本 1。客户端只发握手、心跳和关闭，后端决定坐标。每个观察对象每轮一次聚合，按人核权限。库存 32 行一页，完整同序列结束后才发布。InventoryLedger 在内存临时替换 Networks，原 Profile 和 F8 手动采集未变。真实空库存与不可用分开。PlannerCheck 通过 AnalyzerCheck 覆盖乱序、缺页、双网、4096 行、64 位、过期、去重和撤权恢复。
- 2.1.123 的 ItemFlowRecord 外层 ConcurrentHashMap 并不保护内部 ArrayList。存入变动为正，取出使用负的 getReceivedAmount。存储单元单槽取足 40 时可在更新请求计数前记录，实测原生两次存 50 后取 40 只记了两个 +50。桥接不遍历该列表，显示原因。CopyOnWriteArrayList 安全样本走同一协议，重复刷新显示 100 / 40 / +60。不得把样本当作原生通过或从差值补事件。
- ui、联机脚本和会写入测试世界的夹具分离在 tools。绝不能部署 M1Fixture。使用独立 loopback 世界、空授权表、测试专用玩家与独立客户端配置。控制台导出包含 Networks 时 2549 条，缺 Networks 时 2267 条。版本差异、实服权限和真实服持续负载仍待核实。
- 卸载试验不能只移除末端区块票，邻接票可能维持加载。移除夹具的全部票后收到 ChunkUnloadEvent，约 20 秒后仍未加载。已识别节点 135 → 85，边界邻区缺失，撤销可取库存并显示原因。桥接只用 isChunkLoaded 检查。

## 13. 产线内部流向 · 2.6.0-alpha.1 · 2026-12-17

- [交付记录](docs/NETWORK_ANALYZER_LINES.md)对应玩家确认的范围。按机器分别显示入料和出料方向，不做逐笔追踪。配置、进出记录、可取库存互相独立，模板数量不能用于备货。原生 A5 明细的历史结论保持不变。
- 本地核对 Networks 2.1.123 的 `AbstractNetworkPusher.tryPushItem`、`NetworkGrabber.tryGrabItem`。前者按 `getItemSlots()` 的模板向选定相邻菜单的 INSERT 槽供料，后者从 WITHDRAW 槽回收到网络。普通入口取自身 0–8 槽，普通出口模板在 20、输出在 24。接口类型相同不保证语义相同，尤其是原版容器、点对点和线性设备。
- `NetworkDirectional.setDirection` 写入方块的 `direction`，Slimefun 的 `ADataContainer` 底层为 ConcurrentHashMap。产线适配器读已加载的方块数据，避开可变的静态 HashMap，不调用机器 tick。智能推送和抓取的朝向指向网桥，另一侧才是容器，且两者继承 `SpecialSlimefunItem`。不能套用普通接口规则或假定都包含在根节点中。
- 服务端主线程采一次接口配置，再按玩家检查相邻机器的 `canUse`、保护管理器和菜单访问权。未解锁电炉研究的测试玩家能看网络库存，仍看不到机器名称和方向。测试夹具在隔离档案用 `setResearched` 设置电炉研究，账号仍为非 OP。桥接本身不变更研究。
- 协议 1 的 `READ=1` 保留。仅当双方协商 `LINES=2` 才发送第 8 类消息 `Routes`，与库存共用会话、序列和 End。空列表有显式空页。产线页缺失仅清除相关流向，撤权与过期清除全部。无桥接保留 F8，旧桥接显示功能不支持。

## 12. F8 工作台 · 2.8.0-alpha.1 · 2026-12-18

- Claude 压缩包里的 Markdown 和三张 SVG 提供视觉与交互参考。Fabric 1.21.11、当前订单档案和协议 1 由现有工程确定。桌面窗口宽度先换算到 Minecraft GUI 逻辑像素，宽度足够时用物品图标侧栏，小窗口仍保留五个导航入口。
- PlannerScreen 托管所有模块与组件输入。AnalyzerPanel 使用同一 Screen 的按钮、输入框和 ItemIcons。AnalyzerLink 管理网络绑定及心跳。用户确认空手右键只绑定，F8 打开界面。撤权、换世界或快照超时会清除实时库存，玩家的本地快照可继续用于计算。
- 全局搜索搜索已知配方、库存和本轮已授权设备。按具体结果进入原模块，坐标可精确查找设备。配方预览按总用量显示图标，内置目录只有聚合输入时无法还原合成台的真实槽位。
- 等距投影按 X/Z 和世界高度换算屏幕坐标，图标复用当前材质包及原版物品渲染。连线显示发现支路与未核实邻接，物流页按配置报告方向。拓扑和生产速率是不同数据，当前桥接提供储能与配置，但尚无连续能耗、实时吞吐或完整机器状态。
- 本机隔离测试使用原 2.7.1 桥接，非 OP 生存账号绑定后按实际 F8 键映射打开，共查看 16 台设备、49 种物品。两个工作台测试入口在 tools 下，发布 JAR 只包含正式入口。

## 13. 配方槽位 · 2.8.1-alpha.1 · 2026-12-18

- 桥接导出 schema 1 已包含零起始的 slot。用原始内置目录的同一份导出重新生成 mfha.json，保留槽位索引。RecipeCatalog 将展示布局与用于计算的合计用量分开存储。
- 支持已知 3×3 工作台、祭坛及 6×6 无尽工作台。古代祭坛注册使用索引 4 作为中心祭品，其余材料顺序沿九宫格外圈读取。熔炼等机器保留用料图标。外部导出若缺失槽位、重复、超界，或同一个配方有冲突摆放，仍可按总用量计算，提示中仅显示图标用料。手填配方优先，避免套用同名内置配方的旧位置。
- RecipeGrid 共用于宽屏预览与 Minecraft 提示框，保留空格、每格数量与产出。备货中的摆放按单批显示，制作批数仍由当前缺口决定。

## 14. 退出快捷键与备货悬停 · 2.8.2-alpha.1

- 工作台处理原工作台按键和原版背包键，同时支持默认 E。搜索框、数量和手填配方获得焦点时保留字符输入，默认 F8 仍可关页。点空白处清除输入焦点。
- 使用 Screen.close 返回游戏。Esc 在已有的搜索、选材和库存详情中仍可先返回上一级。选择的网络绑定沿用现有 AnalyzerLink 生命周期。
- 备货悬停默认显示整单缺口，按 64 个固定分组换算为 n × 64 + m。例如缺 150 个显示 2 × 64 + 22。这里只做算术换算，物品自身的堆叠上限不参与计算。按住 Shift 恢复详细数量、工作站和真实配方图。宽屏侧栏保留简要提示。

## 15. GitHub 仓库与 Modrinth 链接 · 2026-12-19

- 公开源码仓库为 JonathanSssst/SlimeAddition，默认分支为 main。Modrinth 的源码和问题反馈字段分别指向仓库首页及 Issues。Wiki page 使用仓库内的玩家指南，跟随源码版本更新。[链接设置](docs/GITHUB_SETUP.md)
- GitHub Actions 使用 Java 21 和完整的 Gradle 版本号 9.8.0 构建客户端。服务端桥接的编译另需对应插件依赖。
