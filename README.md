# PU++

> PU 口袋校园（第二课堂）活动筛选与报名助手：纯前端单文件网页 + Android 客户端（团队版原生模块 + 公开轻量版）。

**GitHub 仓库：<https://github.com/Eric13230011/pu-plus-plus>** · **下载安装包 / 更新说明：[Releases](https://github.com/Eric13230011/pu-plus-plus/releases)**

**本项目是非官方开源项目，与 PU 口袋校园官方（苏州天宫数字科技有限公司）无关。** 数据来自 PU 官方公开接口，仅供学习交流和个人使用；请遵守官方用户协议与当地法律法规。团队版 Android 包含定位签到、自动签到、模拟定位、短信等原生功能，相关代码仅供学习交流，请勿用于违反 PU 用户协议或学校规定的场景，使用风险由使用者自行承担。官方接口随时可能调整，项目可能随时停止维护或不可用。

## 功能

- 学校搜索切换（覆盖 PU 平台 600+ 所学校，默认南京信息工程大学）
- 登录：学号 + 密码、手机号 + 密码（需已绑定 PU）、扫码登录（官方二维码，用手机 PU App 扫码确认）、令牌登录；登录态保存在本机 `localStorage`，下次打开免密，退出即清除
- 自动拉取全部活动并核对报名中活动的详情；活动详情弹层（简介、时间、地点、联系人、报名/签到签退要求、活动成员）
- 筛选：报名状态、学时数量（≥1/≥2/≥3/≥5 快捷选项或自定义区间）、报名审核、签到方式、签退要求、名额、活动类别、可报名院系、名称关键词、排除关键词；筛选漏斗可点击跳转到对应筛选项；筛选条件记忆、筛选方案、导出 CSV
- 报名 / 取消报名（含取消审核原因）、我的报名、动态签到二维码（本地按原生 PU 规则生成）
- 个人统计：已获学时、学时构成、诚信值
- 首页概览条、卡片/时间轴视图、自动/浅色/深色主题、隐藏活动、新手引导、使用指南、诊断信息导出
- Android 客户端（团队版，v3.0.2，主推）：WebView 外壳 + 原生模块（定位签到、地图选点、自动签到、模拟定位、短信、开机自启、应用内检查更新与匿名客户端统计）；另有公开轻量版 1.0.9（`android/`，仅 WebView 外壳 + 应用内更新，两个权限）
- 可选的客户端统计后台（Cloudflare Pages Functions + D1）：`/api/track` 匿名统计上报与 `admin.html` 管理页（普通网页版与公开 Android 客户端不上报）

## 目录结构

| 路径 | 说明 |
|---|---|
| `pu-tool/index.html` | 网页版全部界面和逻辑（单文件，可直接静态部署） |
| `pu-tool/privacy.html` | 隐私政策页 |
| `pu-tool/admin.html` | 客户端统计管理后台（`noindex`，密码登录） |
| `pu-tool/_headers` | Cloudflare Pages 响应头（禁止 iframe 嵌入、`latest.json` 不缓存等） |
| `pu-tool/manifest.webmanifest`、`icon-*.png` | PWA 清单与图标 |
| `functions/` | Cloudflare Pages Functions：`/api/track`、`/api/admin/{login,logout,stats}` |
| `wrangler.toml` | Pages / D1 配置模板（部署前改成你自己的项目名和 `database_id`） |
| `stats-schema.sql` | D1 统计表结构 |
| `serve.js`、`start.bat` | 本地静态服务器（Bun，默认端口 8787） |
| `android-team/` | 团队版 Android 原生工程（注入脚本、原生模块 Java 源码、基准 APK、构建与校验脚本） |
| `android/` | 公开轻量 Android 客户端源码与构建脚本（1.0.9） |
| `DEPLOY.md` | 部署与发布步骤 |

## 本地运行

1. 安装 [Bun](https://bun.sh)
2. 在仓库根目录执行 `bun serve.js`（或双击 `start.bat`）
3. 浏览器打开 <http://localhost:8787/>

端口被占用时可以换一个：`PORT=8790 bun serve.js`（Windows PowerShell：`$env:PORT=8790; bun serve.js`）。

> `bun serve.js` 只是静态预览，没有 `/api/*`，统计上报会静默失败；要调试 Functions 请用 `wrangler pages dev`（见 `DEPLOY.md`）。

## 部署网页版

推荐 Cloudflare Pages（免费、带 HTTPS）。站点使用 Pages Functions + D1，需要用 wrangler 部署，详细步骤见 [DEPLOY.md](DEPLOY.md)。简要流程：

```bash
npm install -D wrangler
npx wrangler d1 create pu-stats          # 把输出的 database_id 填进 wrangler.toml
npx wrangler d1 execute pu-stats --remote --file=stats-schema.sql
npx wrangler pages deploy --project-name=<你的项目名> --branch=main
npx wrangler pages secret put ADMIN_PASSWORD --project-name=<你的项目名>
```

部署前请把仓库里的作者部署域名 `nuist-pu-2026-11.pages.dev` 替换成你自己的域名，涉及：
- `pu-tool/index.html`：页脚/使用指南中的部署地址、下载弹窗默认地址、`TEAM_UPDATE_JSON` 等
- `android/app/src/app/pufinder/tool/MainActivity.java` 的 `HOST`
- `android/app/src/app/pufinder/tool/AppUpdater.java` 的 `MANIFEST` / `HOST`
- `android-team/build.py` 的 `APK_BASE`（可用环境变量 `PU_APK_BASE` 覆盖）

## Android 客户端

包名 `app.pufinder.tool`，最低 Android 7.0（API 24）。仓库里包含两个版本：

### 团队版（主推，v3.0.2 / versionCode 57）

- 源码在 `android-team/`：在 WebView 外壳基础上带原生模块（定位签到、地图选点、自动签到、模拟定位、短信、开机自启、应用内检查更新与匿名客户端统计），共 13 项权限。
- 构建方法、签名配置和版本规则见 [android-team/README.md](android-team/README.md)。基准包 `android-team/base/PU++_v2.9.5.apk` 已做脱敏（旧 Mapbox token 已清空）；Android SDK 工具与签名库需自备，不入库。
- 公开发布包：`PU++_v3.0.2.apk`（见 [Releases](https://github.com/Eric13230011/pu-plus-plus/releases)）。

> 提醒：团队版包含自动签到、模拟定位、短信等原生功能，可能违反 PU 用户协议或学校规定；使用和二次分发前请自行评估风险，遵守当地法律与平台规则。

### 公开轻量版（1.0.9）

源码在 `android/`，只申请 `INTERNET` 和 `REQUEST_INSTALL_PACKAGES` 两个权限。

构建环境（Windows PowerShell）：
- JDK 17：放到 `.build/jdk-17.0.2`（或在 `build-apk.ps1` 顶部改路径）
- Android SDK：build-tools 34.0.0 与 platform android-34，放到 `.build/sdk`

签名（开源仓库不包含任何密钥）：
1. 生成你自己的签名密钥：
   ```powershell
   keytool -genkeypair -keystore android/pufinder-release.jks -alias pufinder -keyalg RSA -keysize 2048 -validity 10000
   ```
2. 新建 `android/keystore.properties`（已被 `.gitignore` 忽略，不要提交）：
   ```properties
   storeFile=pufinder-release.jks
   storePassword=<你的口令>
   keyAlias=pufinder
   keyPassword=<你的口令>
   ```
3. 在 `android/` 下运行 `.\build-apk.ps1`，产物在 `android/dist/`（`pufinder-v<版本>.apk` + `latest.json`）
4. 运行 `.\publish-app.ps1` 会把 APK 和 `latest.json` 复制到 `pu-tool/app/` 并打包 `pu-tool-site.zip`（发布产物不入库；也可以把 APK 放到 GitHub Releases 并修改 `latest.json` 的 `apkUrl`）

每次发版：`android/version.properties` 的 `VERSION_CODE` +1，修改 `VERSION_NAME` 和 `release-notes.txt`。请长期备份并保密你的 keystore；密钥丢失后老用户无法覆盖安装。

## 登录说明

官方没有面向第三方应用的授权登录（OAuth）开放接口，因此本项目**无法**「一键拉起 PU 官方 App 授权页并回传登录态」。可用的登录方式：
- 学号/手机号 + 密码：密码仅提交给官方接口 `apis.pocketuni.net`，页面不保存、不上传
- 扫码登录：调用官方二维码接口（`/uc/user/qrcode`、`/uc/user/qrnotify`），在手机 PU App 里扫码并确认，适合在电脑上使用
- 令牌登录：粘贴已有的 32 位 token

## 隐私

- 登录凭证（token）保存在本机 `localStorage`（键 `pu_finder_session`），关闭浏览器/App 后仍保持登录；退出登录即清除
- 密码不会写入本地存储；活动详情缓存与本机设置也只保存在本机
- 匿名统计只在使用带原生桥接的客户端时上报；普通网页版和公开 Android 客户端不上报
- 详见 `pu-tool/privacy.html`

## 第三方组件

- [qrcodejs](https://github.com/davidshimjs/qrcodejs)（MIT License，内嵌在 `pu-tool/index.html` 中）
- 团队版地图页可选加载 [Mapbox GL JS](https://www.mapbox.com/)（需自备 Mapbox token，默认关闭并使用高德公开瓦片底图；使用需遵守对应服务条款）
- 接口结构参考了 PU 官方网页端与社区公开资料，在此致谢

## 许可证

[Apache License 2.0](LICENSE)。欢迎 Issue / PR；转载请注明来源并保留许可证与版权声明。
