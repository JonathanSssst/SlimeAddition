# SlimeAddition 2 使用指南

## 安装

使用 Minecraft Java 1.21.11、Java 21、Fabric Loader 0.19.3 或更新版本，以及适配 1.21.11 的 Fabric API。将下载的客户端 JAR 放进实例的 `mods` 文件夹。启动游戏后按 F8 打开工作台。[Modrinth 下载页](https://modrinth.com/mod/slime-addition)

## 从配方到备货

1. 在「配方库」搜索物品，可以输入中文、拼音或物品 ID。
2. 悬停查看单批配方摆放和产量。选定物品后点击建单，填写计划数量并保存。
3. 在「备货计划」展开材料树，切换「只看缺料」或「全部工序」。悬停查看缺口和按 64 个换算的数量，按住 Shift 查看详细配方。

![配方摆放预览](screenshots/workbench/recipe-placement-preview.png)

## 库存

在主网络网格或已确认的容器内按 F8 采集库存。网格需要逐页采集，Shift+F8 可从当前页重新建立快照。「库存总览」按物品汇总背包和仓库，点击物品可查看来源。首次采集的普通箱子和抽屉可能需要确认来源与归属。

## 网络分析

服主安装兼容的 SlimeAdditionBridge 后，靠近有权访问的控制器，空手右键绑定，再按 F8 打开「网络分析」。可查看节点、等距拓扑、产线配置方向和可取库存。「用于备货」会在绑定有效时采用实时库存。纯客户端也能使用备货、配方和本地库存采集。

## 反馈

请附上模组版本、Minecraft 版本和复现步骤。分享日志前请删掉服务器地址、账号凭据和玩家数据。[提交问题](https://github.com/JonathanSssst/SlimeAddition/issues/new/choose)
