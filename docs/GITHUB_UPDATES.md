# 更新检查与发布

课岛的更新检查按 **GitCode 优先、GitHub 备用** 的顺序进行：先读取 GitCode 上的 `latest.json` 更新清单，只有 GitCode 不可用（网络失败、清单缺失或格式错误）时，才回退到 GitHub Releases API。应用每天首次打开时会自动检查一次更新；发现新版本后由用户确认并在应用内下载，再由系统安装器安装；不会自动下载或静默安装。

> 文档文件名沿用 `GITHUB_UPDATES.md`；当前主更新源已改为 GitCode 仓库 `baibaijun/kedao-timetable`，GitHub 仓库 `bilibilibbj/kedao-timetable` 作为备用源与源码镜像保留。

## 1. 更新源配置

应用按以下顺序读取仓库设置：

| 更新源 | 默认值（构建时） | 应用内覆盖 |
| --- | --- | --- |
| GitCode 主源（优先） | `gitcode.properties`：`owner=baibaijun`、`repo=kedao-timetable` | `设置 → 关于 → GitCode 更新源` |
| GitHub 备用源 | `github.properties`：`owner=bilibilibbj`、`repo=kedao-timetable` | `设置 → 关于 → GitHub 备用源` |

- 应用内填写只保存在当前设备；重新执行 `./gradlew :app:assembleRelease` 后，`gitcode.properties` 与 `github.properties` 的值会成为 APK 的默认值。
- `owner/repo`、`gitcode.com/owner/repo`（仅 GitCode 行）/`github.com/owner/repo`（仅 GitHub 行）以及完整仓库 URL 都可识别。
- 如果 GitCode 主源为空，应用直接使用 GitHub；如果两者都为空，点击「检查更新」会打开 GitCode 更新源编辑框。
- GitCode 主源使用固定 URL 读取更新清单：

```text
https://gitcode.com/<owner>/<repo>/releases/download/update-manifest/latest.json
```

## 2. 为什么 GitCode 使用 latest.json

GitCode OpenAPI 的匿名调用受平台共享额度限制，实测 `releases/latest` 会返回 HTTP 429；把 API 作为主源会让应用频繁回退到 GitHub。因此主源改为读取 **GitCode Release 附件中的静态 `latest.json`**：

- 豁免 API 限流，匿名即可读取；
- 附件的下载不受影响；
- 清单明确给出 APK 地址，避免依赖平台返回的字段差异。

GitHub 备用源仍调用 `GET https://api.github.com/repos/<owner>/<repo>/releases/latest`，未认证的额度为每小时 60 次（按出口 IP），手动检查足够使用。

## 3. GitCode 上的发布结构

```text
GitCode 仓库 baibaijun/kedao-timetable
├── main、历史标签
├── Release v1.8.3（正式版本）
│   ├── kedao-timetable-1.8.3-release.apk
│   └── SHA256SUMS-1.8.3.txt
└── Release update-manifest（预发布，固定标签）
    └── latest.json
```

`latest.json` 示例：

```json
{
  "version": "1.8.3",
  "tag": "v1.8.3",
  "name": "课岛 1.8.3",
  "notes": "更新说明……",
  "releaseUrl": "https://gitcode.com/baibaijun/kedao-timetable/releases/tag/v1.8.3",
  "apkUrl": "https://gitcode.com/baibaijun/kedao-timetable/releases/download/v1.8.3/kedao-timetable-1.8.3-release.apk",
  "publishedAt": "2026-12-17T20:30:37+08:00"
}
```

- `version` 用于与当前 `versionName` 比较；`tag` 省略时使用 `version`。
- `apkUrl` 必须是 HTTPS 且以 `.apk` 结尾；缺省时应用会打开 `releaseUrl` 或仓库的 Releases 页。
- 清单由 `tools/update_manifest.py` 生成：

```bash
python tools/update_manifest.py --version 1.8.3 \
  --notes "修复若干问题，建议更新。" --output latest.json
```

## 4. 发布新版本

### 4.1 提升版本号与构建

在 `app/build.gradle.kts` 中同时提升：

```kotlin
versionCode = 12          // 必须比上一版大
versionName = "1.8.3"     // 与 Release 标签版本一致
```

```bash
./gradlew :app:testDebugUnitTest
./gradlew :app:assembleRelease
```

APK 位于 `app/build/outputs/apk/release/app-release.apk`，重命名为 `kedao-timetable-<version>-release.apk` 并记录 SHA-256。

### 4.2 推送代码与标签

```bash
git add -A
git commit -m "release: 课岛 1.8.3"
git push origin main
git push gitcode main
git tag -a v1.8.3 -m "课岛 1.8.3"
git push origin v1.8.3
git push gitcode v1.8.3
```

`origin` 为 GitHub 备用仓库，`gitcode` 为 GitCode 主仓库。

### 4.3 发布 GitCode Release（主下载源）

在 GitCode 仓库的 Releases 中创建 `v1.8.3`（正式版本，不要勾选预发布），上传：

- `kedao-timetable-1.8.3-release.apk`
- `SHA256SUMS-1.8.3.txt`（文件名带版本号：GitHub 会对同名附件的下载 URL 做缓存，替换同名文件后可能仍下载到旧内容）

标题写 `课岛 1.8.3`，说明写本次更新；`latest.json` 中的 `releaseUrl` 和 `apkUrl` 必须与该 Release 的标签/附件完全一致。

### 4.4 发布 GitHub Release（备用源与镜像）

在 GitHub 仓库创建同名标签 `v1.8.3` 的正式 Release，上传同样的 APK 与 `SHA256SUMS-1.8.3.txt`。GitHub 备用源会读取该 Release 的 `tag_name`、`body`、`html_url` 和第一个 `.apk` 附件。

### 4.5 更新 update-manifest

1. 先用 `tools/update_manifest.py` 生成新的 `latest.json`，提交并推送到两个仓库。
2. 在 GitCode 的 `update-manifest` Release 中替换 `latest.json`：
   - 先删除旧的 `latest.json` 附件；
   - 再上传新的同名文件。GitCode 对同名附件可能保留旧字节，所以顺序很重要。
   - 该 Release 保持预发布（pre-release），标题明确写「更新清单」。GitCode 的 `/releases/latest` API 仍可能把它排在最前；课岛不调用这个 API，而是始终读取固定附件地址，因此不受影响。
3. 确认下面的地址返回新的 JSON（可用浏览器匿名访问）：

```text
https://gitcode.com/baibaijun/kedao-timetable/releases/download/update-manifest/latest.json
```

4. 发布顺序应为：**版本 APK → 版本 Release → latest.json**。这样用户看到新清单时，APK 已经可以下载。

## 5. 应用内检查与下载流程

### 5.1 每天首次打开自动检查

- 每次回到前台时（`MainActivity.onResume`）调用 `AppViewModel.maybeCheckDailyUpdate()`；按本地日历日判断，`AppSettings.lastUpdateCheckDay` 记录上次自动检查的 epoch day，每天最多自动发起一次。
- 自动检查使用与手动检查相同的 GitCode 主源、GitHub 备用源和版本比较规则。
- 只有确实发现**更新版本**时才弹出「发现新版本」提示；选择「去更新」会打开设置中的更新流程，选择「稍后」当天不再自动提醒。已是最新版本或检查失败时保持静默，不打断首次打开；可以在设置中随时手动「检查更新」。
- 自动检查当天已执行过（无论结果如何）不会因反复切到前台而重复请求；跨天后再次回到前台会重新检查。

### 5.2 手动检查与课岛内下载

打开 `设置 → 关于 → 检查更新`：

1. 读取 GitCode `update-manifest` 的 `latest.json`，校验字段并比较 `version` 与当前 `versionName`。
2. GitCode 成功时，结果对话框显示 `更新源：GitCode · baibaijun/kedao-timetable`；新版本按钮为「下载 APK」。
3. 只有 GitCode 失败（超时、HTTP 错误、清单无法解析等）时，才请求 GitHub `releases/latest`；GitHub 成功时显示 `更新源：GitHub · bilibilibbj/kedao-timetable`，并在说明中提示「GitCode 暂不可用，已使用 GitHub 备用源」。
4. 两者都失败时显示各自的原因，可点击「重试」；不会静默假装是最新版本。
5. GitCode 返回已是最新版本时不会再请求 GitHub。
6. 点击「下载 APK」后，应用使用自己的 HTTPS 下载器把 APK 流式保存到 `filesDir/updates/`，对话框显示已下载大小、总大小与百分比；下载期间可以点「取消下载」，取消或失败会清理 `.part` 文件。
7. 下载完成后点击「安装 APK」调用系统安装器。首次使用需在系统设置中允许课岛安装未知应用；授权后返回对话框再点一次「安装 APK」。应用不会自动安装，最终由 Android 系统校验签名并覆盖升级（新 APK 必须与已安装应用使用同一证书签名）。
8. 下载的 APK 保存在应用私有目录，只通过非导出的 `FileProvider` 临时授权给系统安装器；不会上传到网络。

## 6. 实现说明

| 位置 | 作用 |
| --- | --- |
| `update/UpdateChecker.kt` | 解析 GitCode/GitHub 仓库、读取 GitCode `latest.json`、GitHub Releases 备用请求、版本比较与回退 |
| `update/UpdateDownloader.kt` | 应用内 HTTPS APK 下载、进度回调、取消清理、安装权限检查与系统安装器调用 |
| `ui/screens/SettingsScreen.kt` | 「检查更新」「GitCode 更新源」「GitHub 备用源」、结果/下载进度/完成/失败对话框与安装按钮 |
| `AppViewModel.kt`、`MainActivity.kt`、`ui/components/AutoUpdateDialog.kt`、`ui/KedaoApp.kt` | 每天首次前台自动检查、`lastUpdateCheckDay` 去重、更新提示与跳转到设置更新流程 |
| `data/Models.kt`、`TimetableStore.kt`、`AppViewModel.kt` | 持久化 `gitcodeRepo`、`githubRepo` 与 `lastUpdateCheckDay` |
| `app/build.gradle.kts`、`gitcode.properties`、`github.properties` | 把默认仓库写入 `BuildConfig.GITCODE_*` / `GITHUB_*` |
| `tools/update_manifest.py`、`latest.json` | 生成并保存 GitCode 更新清单 |
| `app/src/test/.../UpdateCheckerTest.kt` | 两个更新源的仓库地址校验、错误主机拒绝与版本比较测试 |
| `AndroidManifest.xml`、`res/xml/update_file_paths.xml` | 声明 `REQUEST_INSTALL_PACKAGES`、非导出 `FileProvider` 与安装器 intent 查询 |

请求只使用公开地址，不携带 Token、账号、课表或设备标识；不读取 GitCode OpenAPI，也不会上传设备信息。

## 7. 签名与安全

- 每次发布都使用同一把 release keystore；`signing/kedao-release.jks` 和 `keystore.properties` 只保存在本机并做好备份，**绝不提交到 GitCode 或 GitHub**。
- 不要把 keystore 密码、Base64 keystore 写进源码、`gitcode.properties`、`github.properties`、Release 说明或公开的 Actions 配置。
- `.gitignore` 已排除签名与构建目录；推送前检查 `git status`。
- Release 附件由仓库所有者控制。下载后请确认 HTTPS 地址来自 `gitcode.com/baibaijun/kedao-timetable` 或 `github.com/bilibilibbj/kedao-timetable`；可用 `SHA256SUMS-1.8.3.txt` 手动核对。
- 应用内下载只接受 HTTPS 地址并保存到私有目录，取消或失败会清理未完成文件；下载完成后仍需用户确认「安装 APK」，不会静默安装。最终由 Android 系统安装器校验 APK 签名。
- 安装未知应用权限由用户在系统设置中授予；应用只打开课岛自己的授权页，不修改其他系统设置。

## 8. 常见问题

| 现象 | 处理 |
| --- | --- |
| 提示更新源格式不正确 | 在对应行填 `用户名/仓库名`，或检查 `gitcode.properties` / `github.properties` 后重新构建；不要在两行填错平台 |
| GitCode 更新清单 HTTP 404 | 仓库非公开、`update-manifest` Release 不存在，或其中缺少 `latest.json` |
| GitCode 清单无法解析 | 检查 `latest.json` 的 JSON 格式和 `tools/update_manifest.py` 生成结果 |
| GitCode 不可用，已使用 GitHub 备用源 | 这是预期的回退：检查 GitCode 清单地址是否可以匿名访问；GitHub 结果仍会显示更新 |
| HTTP 404（GitHub） | 仓库地址拼写错误、仓库不是公开的，或还没有正式发布 Release |
| HTTP 403（GitHub） | 网络拦截或 GitHub 未认证 API 限流；稍后再试 |
| HTTP 401（GitHub） | 通常是把私有仓库当成了公开源；当前不支持私有仓库 |
| 无法识别版本号 | `latest.json` 的 `version` 或 Git tag 改成 `1.8.3` / `v1.8.3` 这类数字版本格式 |
| 已发布新版但显示已是最新 | 确认清单中的 `version` 严格大于当前 `versionName`，并确认设备从正确的 GitCode 清单地址读取 |
| 当天首次打开没有自动提示 | 只有发现新版本才会弹窗；已是最新或检查失败保持静默，可到设置手动检查。每天只自动检查一次，跨天后再次打开才会重新检查 |
| 点「安装 APK」跳到了系统设置 | 首次安装需开启「允许来自此来源的应用」，授权后返回课岛对话框再点一次「安装 APK」 |
| 下载失败或停在某个百分比 | 检查网络后点「重试」；失败/取消会清理 `.part`，不会留下损坏的 APK |
| 课岛被系统杀掉后下载中断 | 重新打开课岛再检查更新并重新下载；下载期间请保持应用打开，残留的 `.part` 文件会在下次下载前清理 |
| 下载后无法覆盖安装 | 新旧 APK 的签名证书不同；需使用同一把 keystore，或卸载旧版（会丢失数据） |
| 点检查更新一直转圈 | 检查设备能否访问 `gitcode.com`；GitCode 失败后会继续尝试 `api.github.com`，超时后给出错误 |

## 9. 相关文件

- [README](../README.md)
- [签名说明](../signing/README.txt)（仅本机存在，不在源码包 / git 中）
- [Android Live Updates 说明](ANDROID_LIVE_UPDATES.md)
