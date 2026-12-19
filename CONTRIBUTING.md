# 贡献 SlimeAddition 2

## 开发环境

- Minecraft Java 1.21.11
- Fabric Loader 0.19.3 或更新版本
- Fabric API 0.141.6+1.21.11
- Java 21
- Windows PowerShell

## 提交修改前

在项目根目录运行 Gradle build。请说明测试环境、修改的模块和仍未验证的行为。不要提交 run、.gradle、构建产物、服务器插件或玩家档案。

## 提交配方或界面修改

- 配方计算修改需要补充 PlannerCheck 或对应回归用例。
- GUI 修改需要检查 854×480 和 1280×720。
- 物品图标优先使用资源包贴图，缺失时使用原版底材。
- 网络分析修改需要同时检查客户端协议和 server-bridge。
