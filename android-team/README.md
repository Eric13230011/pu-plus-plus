# PU++ 团队版 Android 原生工程

在 WebView 外壳的基础上，通过 `window.PuLoc` JS 桥接和原生模块提供定位签到、地图选点、自动签到、模拟定位、短信、开机自启、应用内更新与匿名客户端统计等功能。

> 说明：本目录是团队版 Android（当前 3.0.2 / versionCode 57）的源码。自动签到、模拟定位、短信等原生功能可能违反 PU 用户协议或学校规定，仅供学习交流，请自行评估风险并遵守当地法律与平台规则。

## 目录

| 路径 | 说明 |
|---|---|
| `build.py` | 构建入口：校验注入脚本 → 编译 dex → 重打包基准 APK → 对齐签名 → 生成 `latest.json` |
| `guard.py` | 构建前守卫：注入脚本/页面锁定的功能片段不允许删除，脚本大小不得超过槽位 |
| `build-team.ps1` | Windows 构建包装（自动查找 JDK / Python） |
| `VERSIONS.md` | 版本号占号表与规则 |
| `src/js_loc.js` | 注入到页面里的原生桥接 UI 与逻辑（定位签到、自动签到等），大小上限 50311 字节 |
| `src/javasrc/` | 原生模块 Java 源码（`PuLocBridge`、`LocationPanel`、`MockLoc`、`AutoSign`、`TeamUpdater`、`SmsSender` 等） |
| `src/AndroidManifest_new.xml` | 二进制 AndroidManifest 模板 |
| `src/site_index_patched.html` | 随包页面补丁，与 `pu-tool/index.html` 保持同步（当前 v37） |
| `base/PU++_v2.9.5.apk` | 基准包（永不更换；已脱敏：原包内旧 Mapbox token 已清空） |

## 构建环境

1. JDK 17：安装后设置环境变量 `PU_JDK`（或放到仓库根目录 `.build/jdk-17.0.2`，`build-team.ps1` 会自动使用）。
2. Python 3.9+（只用标准库，不需要 pip 安装依赖）。
3. Android SDK 工具（**不入库**，请从 Android SDK 自备并放到 `android-team/tools/`）：
   - `tools/android.jar` ← `platforms/android-34/android.jar`
   - `tools/zipalign.exe` ← `build-tools/34.0.0/zipalign.exe`
   - `tools/lib/d8.jar` ← `build-tools/34.0.0/lib/d8.jar`
   - `tools/lib/apksigner.jar` ← `build-tools/34.0.0/lib/apksigner.jar`
4. 签名库（**不入库**）：生成你自己的 keystore，或使用团队约定的那把（同一条发布线的所有包必须用同一把 key 签名，否则老用户无法覆盖安装）。

## 签名配置（环境变量）

| 变量 | 说明 |
|---|---|
| `PU_KS` | keystore 路径，默认 `keystore/pu-team.ks` |
| `PU_KS_PASS` | keystore / key 口令（**必填**，代码里不再硬编码） |
| `PU_KS_ALIAS` | 密钥别名，默认 `pu-team` |
| `PU_CERT_SHA256` | 可选；填了会强制校验签名证书 SHA-256（64 位十六进制，可带冒号） |
| `PU_APK_BASE` | 可选；写进 `latest.json` 的 `apkUrl` 前缀，默认作者部署地址 `https://nuist-pu-2026-11.pages.dev/pu/` |

生成测试用签名库示例：

```powershell
keytool -genkeypair -keystore android-team\keystore\pu-team.ks -alias pu-team `
  -keyalg RSA -keysize 2048 -validity 10000
$env:PU_KS_PASS = '<你的口令>'
```

## 出包

1. 先在 `VERSIONS.md` 占号（`versionCode` 只能递增，不能和别人撞号）。
2. 改 `build.py` 顶部 `VERSION_CODE` / `VERSION_NAME` / `NOTES`（`VERSION_NAME` 必须正好 5 个字符，如 `3.0.2`、`3.1.0`；`2.10.0` 这类 6 个字符会被构建守卫拒绝）。
3. 运行：

   ```powershell
   cd android-team
   $env:PU_JDK = "..\.build\jdk-17.0.2"   # 如未设置
   $env:PU_KS_PASS = "<你的口令>"
   .\build-team.ps1
   ```

   或直接 `python build.py`。

产物在 `out/release/`：`PU++_v<版本>.apk`、`latest.json`、`index.html`。`build/`、`out/`、`keystore/`、`tools/` 都已在 `.gitignore` 中忽略。

## 发布流程

1. 上传 `out/release/` 的三个文件：`PU++_v<版本>.apk`、`latest.json` 到站点的 `pu/` 目录，`index.html` 覆盖站点根页。
2. 真机安装验证：打开页面顶部更新横幅 / 「我 → 检查更新」、SHA-256 校验、覆盖安装、本地设置保留。
3. 只传 APK 不换 `latest.json`，老用户收不到更新；只换 `latest.json` 不传 APK，点了更新会 404。

## 注意事项

- `guard.py` 会逐条检查注入脚本和页面里已验证过的功能片段（锁），缺少任一条会拒绝构建；`js_loc.js` 超过 50311 字节槽位也会拒绝构建。
- 基准包 `base/PU++_v2.9.5.apk` 只是模板，永远从它出包，不要拿上一次的产物当基准。
- 地图默认使用高德栅格底图；`src/js_loc.js` 里的 `MAPBOX_TOKEN` 默认为空，想启用 Mapbox 矢量底图可填入自己的 Mapbox 公开 token（`pk.` 开头）。
- `src/site_index_patched.html` 应与 `pu-tool/index.html` 保持一致（当前为 v37 开源版权版）。
- 页面与客户端内置的 `nuist-pu-2026-11.pages.dev` 是作者部署实例，自行部署请替换成自己的域名（见仓库根目录 `README.md`）。
