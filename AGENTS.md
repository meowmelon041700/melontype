# melontype（CyIME 自定义版）

## 回答语言

- 一律用中文回答用户，包括说明、总结和提问；代码、命令、文件名、提交信息照原样。

## 这个仓库

- fork 自 Cyletix/CyIME（Android 输入法，Rime + Kotlin + Jetpack Compose）。`main` 只跟原仓库同步（GitHub 上点 Sync fork），自定义改动放在单独分支上，原仓库更新后把这些提交接到新的 `main` 后面。
- 手机上装的是 `melon` 构建类型：包名 `com.cyletix.cyime.melon`，名字 CyIME Melon，和原版 CyIME 并存。
- 打包：往 `claude/` 开头的分支推送后，`.github/workflows/build-apk.yml` 自动打 arm64 正式包并发 Release（`melon-<编号>`，只留最近 5 个）。签名用仓库密钥 `MELON_SIGNING_KEY`、`MELON_KEY_PASSWORD`，同一把密钥新包才能直接覆盖安装；密钥不能写进仓库。
- 用户的手机是 vivo（OriginOS），安装包必须带 v1 签名，打包流程里有检查。
- 改动没在真机上试过就说明“未验收”。
