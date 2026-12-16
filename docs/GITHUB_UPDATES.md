# 上传 GitHub 与检查更新

自课岛 1.7.0 起，可以通过公开 GitHub 仓库的 **Releases** 检查新版本。应用只读取最新正式 Release 的版本号、更新说明和 APK 资产链接，发现新版本后由用户点击下载并手动安装；不会自动下载或静默安装。

## 1. 首次把源码上传到 GitHub

1. 在 GitHub 新建一个 **Public** 仓库，例如 `kedao-timetable`。私有仓库需要 Token，当前版本不支持。
2. 在本机项目根目录初始化并推送。仓库里的 `.gitignore` 已排除 `signing/`、`keystore.properties`、`*.jks`、`*.keystore`、`dist/`、构建目录和日志。

```bash
git init
git add .
# 推送前确认以下敏感文件没有被暂存（应无输出）：
git status --short | grep -E "keystore|signing|\.jks"
git commit -m "Initial commit: 课岛 1.7.0"
git branch -M main
git remote add origin https://github.com/<你的用户名>/<仓库名>.git
git push -u origin main
```

Windows 可以使用 Git Bash，或把命令中的 `grep` 换成 `Select-String`。不要把 `signing/`、`keystore.properties` 或 `.jks` 上传到仓库；`dist/` 里的 APK 用 GitHub Release 的附件发布，不提交到源码树。

## 2. 配置更新源

应用有两个更新源来源，优先级从高到低：

1. **应用内设置**：`设置 → 关于 → GitHub 更新源`，填写 `用户名/仓库名`、`github.com/用户名/仓库名` 或完整仓库 URL。它只保存在当前设备，适合先验证流程。
2. **构建时默认值**：在项目根目录的 `github.properties` 中填写：

```properties
owner=你的GitHub用户名
repo=kedao-timetable
```

重新执行 `./gradlew :app:assembleRelease` 后，该仓库会成为 APK 的默认更新源，所有安装用户无需手动填写。`github.properties` 只包含公开仓库名，可以提交到仓库。

当前仓库的 `github.properties` 已填入 `owner=bilibilibbj`、`repo=kedao-timetable`，所以直接构建的 1.7.0 APK 默认检查 `https://github.com/bilibilibbj/kedao-timetable`；应用内仍可覆盖。如果两处都为空，点击「检查更新」会先提示填写更新源。应用内填写并保存后，会立即用该仓库执行一次检查。

> `owner` 和 `repo` 对应仓库地址 `https://github.com/<owner>/<repo>`，也对应 API 地址 `https://api.github.com/repos/<owner>/<repo>/releases/latest`。

## 3. 每次发布新版本

### 3.1 提升版本号并构建

在 `app/build.gradle.kts` 中同时提升：

```kotlin
versionCode = 11          // 必须比上一版大
versionName = "1.7.1"     // 与 GitHub Release 的标签版本一致
```

继续使用项目本地的同一把 release keystore 构建：

```bash
./gradlew :app:testDebugUnitTest
./gradlew :app:assembleRelease
```

APK 位于 `app/build/outputs/apk/release/app-release.apk`。建议重命名为 `kedao-timetable-1.7.1-release.apk`，并记录 SHA-256。

### 3.2 创建 GitHub Release

在 GitHub 仓库的 Releases 页面新建 Release：

- **Tag**：`v1.7.1`（推荐 `v` + 数字版本；也支持 `1.7.1`、`release-v1.7.1`，但不要用日期等不含版本号的标签）。
- **Target**：`main` 或对应提交。
- **Title**：例如 `课岛 1.7.1`（可以留空）。
- **Notes**：更新说明；应用会显示 Release 的正文，写简短清晰的条目即可。
- **Assets**：上传 APK 文件。**只上传一个 APK 最稳妥**；应用选择该 Release 中第一个 `.apk` 附件。没有 APK 附件时，「检查更新」会改为打开发布页。
- 可同时上传 `SHA256SUMS.txt`，方便用户手动校验。
- 取消勾选 `Set as a pre-release`，确认不是草稿，然后点击 **Publish release**。

也可以用 GitHub CLI：

```bash
gh release create v1.7.1 dist/kedao-timetable-1.7.1-release.apk \
  --title "课岛 1.7.1" --notes "修复若干问题，建议更新。"
```

> `/releases/latest` 只返回最新发布的正式 Release；草稿和标记为 pre-release 的版本不会被视为最新版本。

### 3.3 在应用里检查

打开 `设置 → 关于 → 检查更新`：

1. 应用请求 `GET https://api.github.com/repos/<owner>/<repo>/releases/latest`。
2. 读取 `tag_name`、`name`、`body`、`html_url`、`published_at` 和 `assets[].browser_download_url`。
3. 将 `tag_name` 中的数字版本与当前安装包的 `versionName` 比较；最新版本更大时显示「发现新版本」。
4. 点击「下载 APK」使用浏览器打开 GitHub 的 APK 附件地址；没有 APK 时按钮为「打开发布页」。也可以点「在 GitHub 打开发布页」查看完整说明。
5. 下载完成后需要手动安装。Android 会校验签名：新 APK 必须由与已安装版本相同的证书签名才能覆盖升级；不同证书只能先卸载再安装（会清除应用数据）。

当前版本为 `1.7.0` 时，只有大于 `1.7.0` 的版本才会提示更新；相同或更旧的版本会显示「已是最新版本」。

## 4. 实现说明

| 位置 | 作用 |
| --- | --- |
| `update/UpdateChecker.kt` | 解析仓库地址、请求 GitHub API、选择 `.apk` 资产、比较版本号 |
| `ui/screens/SettingsScreen.kt` | 关于页的「检查更新 / GitHub 更新源」、结果对话框与下载按钮 |
| `data/Models.kt`、`TimetableStore.kt` | 持久化应用内更新的 `githubRepo` 覆盖值 |
| `app/build.gradle.kts`、`github.properties` | 把默认仓库写入 `BuildConfig.GITHUB_OWNER/GITHUB_REPO` |
| `app/src/test/.../UpdateCheckerTest.kt` | 仓库地址和版本比较的单元测试 |

请求使用 HTTPS 和 `Accept: application/vnd.github+json`，并设置 `User-Agent: Kedao-Timetable-Android/<当前版本>`；不携带 Token、账号、课表或设备标识。仅支持公开仓库，未认证 API 每小时 60 次（按出口 IP 计），手动检查足够使用；触发限流时返回 HTTP 403。

## 5. 签名与安全

- 每次发布都使用同一把 release keystore；`signing/kedao-release.jks` 和 `keystore.properties` 只保存在本机并做好备份，**绝不提交到 GitHub**。
- 不要把 keystore 密码、Base64 keystore 写进源码、`github.properties`、Release 说明或公开的 GitHub Actions 配置。
- `.gitignore` 已排除签名与构建目录；首次推送前仍建议检查 `git status`。
- GitHub Release 的附件由仓库所有者控制。下载后请确认 HTTPS 地址来自你的仓库；可把 APK 的 SHA-256 也发在 Release 说明里，供用户手动核对。
- 检查更新不下载校验签名、不自动安装；最终安装由 Android 系统校验 APK 签名。

如果以后改用 GitHub Actions 自动构建，需要把 keystore 与密码放进仓库的 **Actions Secrets**，在 workflow 中临时还原 `signing/kedao-release.jks` 和 `keystore.properties`；当前版本仍推荐在本地签名后上传 Release 附件。

## 6. 常见问题

| 现象 | 处理 |
| --- | --- |
| 提示未设置或格式不正确 | 在「GitHub 更新源」填 `用户名/仓库名`，或检查 `github.properties` 并重新构建 |
| HTTP 404 | 仓库地址拼写错误、仓库不是公开的，或还没有正式发布 Release |
| HTTP 403 | 网络拦截或 GitHub 未认证 API 限流；稍后再试 |
| HTTP 401 | 通常是把私有仓库当成了公开源；当前不支持私有仓库 |
| 无法识别 Release 版本号 | Tag 改成 `v1.7.1` / `1.7.1` 这类数字版本格式 |
| 已发布新版但显示已是最新 | 确认 Release 已 Publish、未标记 pre-release，tag 版本严格大于当前 `versionName`，且 `Check` 访问的是同一仓库 |
| 下载后无法覆盖安装 | 新旧 APK 的签名证书不同；需使用同一把 keystore，或卸载旧版（会丢失数据） |
| 点检查更新一直转圈 | 检查设备网络是否能访问 `api.github.com`；超时会返回错误提示 |

## 7. 相关文件

- [README](../README.md)
- [签名说明](../signing/README.txt)（仅本机存在，不在源码包 / git 中）
- [Android Live Updates 说明](ANDROID_LIVE_UPDATES.md)
