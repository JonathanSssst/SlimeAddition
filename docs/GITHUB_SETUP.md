# GitHub 仓库设置

## Modrinth Links 页面

在 Modrinth 的 Links 设置填入对应地址。

- Source code: https://github.com/JonathanSssst/SlimeAddition
- Issue tracker: https://github.com/JonathanSssst/SlimeAddition/issues
- Wiki page 显示玩家指南，地址为 https://github.com/JonathanSssst/SlimeAddition/blob/main/docs/USER_GUIDE.md

项目使用 GitHub Issues 管理 Bug 和功能建议。玩家指南和源码随同一个分支更新。

## 创建仓库并推送

在 GitHub 创建空仓库，名称建议使用 SlimeAddition。不要勾选自动创建 README、License 或 gitignore，避免和本地文件冲突。

在本地项目根目录运行:

git remote add origin https://github.com/JonathanSssst/SlimeAddition.git
git branch -M main
git push -u origin main

如果启用了双因素认证，使用 GitHub Desktop 或 Personal Access Token 登录。不要把 Token 写进命令、脚本或仓库文件。

## 公开前检查

- 选择并提交一个许可证文件
- 确认 README.md 不含私人服务器地址、玩家 UUID 或库存档案
- 确认 .gitignore 排除了 run、.gradle、构建产物和第三方插件
- 在 Actions 中运行构建工作流

