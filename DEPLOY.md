# 部署与发布

网页版是纯静态文件 + Cloudflare Pages Functions；推荐部署到 **Cloudflare Pages**（免费、带 HTTPS、国内一般可直连）。

> 站点带有 `/api/*` 函数和 D1 绑定，**必须用 wrangler 部署**；直接拖放文件夹或 zip 只会得到静态页面，`/api/*` 会 404。

## 一、网页版部署（Cloudflare Pages + Functions + D1）

前置：安装 Node.js 18+，在仓库根目录执行以下命令（`wrangler` 请用 Node 运行，不建议用 `bun x wrangler`，打包 Functions 时可能因 bunx 依赖不完整报错）。

1. 创建 D1 数据库并记下 `database_id`：

   ```bash
   npx wrangler d1 create pu-stats
   ```

2. 编辑 `wrangler.toml`：
   - `name` 改成你的 Pages 项目名（`pages.dev` 子域名全球唯一，被占用就换一个更独特的名字）
   - `database_id` 换成上一步输出的 id

3. 建表（表结构见 `stats-schema.sql`）：

   ```bash
   npx wrangler d1 execute pu-stats --remote --file=stats-schema.sql
   ```

4. 部署（`wrangler.toml` 已指定 `pages_build_output_dir = "./pu-tool"`，在仓库根目录执行即可）：

   ```bash
   npx wrangler pages deploy --project-name=<你的项目名> --branch=main
   ```

5. 设置管理后台密码（只存在 Cloudflare Secret，不要写进代码或仓库）：

   ```bash
   npx wrangler pages secret put ADMIN_PASSWORD --project-name=<你的项目名>
   ```

   后台地址：`https://<你的域名>/admin.html`（`noindex`，密码登录）。

6. 把仓库里的作者部署域名换成你自己的域名（全局搜索 `nuist-pu-2026-11.pages.dev`）：
   - `pu-tool/index.html`：页脚/使用指南的部署地址、下载弹窗默认地址、`TEAM_UPDATE_JSON` 等
   - `android/app/src/app/pufinder/tool/MainActivity.java` 的 `HOST`
   - `android/app/src/app/pufinder/tool/AppUpdater.java` 的 `MANIFEST` / `HOST`

> 注意：修改 `index.html` 后需要重新执行第 4 步部署；Cloudflare Pages 边缘缓存偶尔会滞后，重新部署一次或稍等即可生效。

## 二、本地调试 Functions

```bash
npx wrangler d1 execute pu-stats --local --persist-to .build/wrangler-state --file=stats-schema.sql
npx wrangler pages dev --port 8788 --ip 127.0.0.1 --persist-to .build/wrangler-state -b ADMIN_PASSWORD=local-test
```

- `pages secret put` 设置的 `ADMIN_PASSWORD` 只对生产部署生效，预览分支（非 main）后台接口会返回 `not_configured`。
- 本地 D1 在 `.build/wrangler-state`，与线上隔离；不要在线上库里留测试数据。

## 三、发布 Android 新版本

1. 改 `android/version.properties`：`VERSION_CODE` 必须 **+1**（只能增不能减），`VERSION_NAME` 改成新版本号
2. 改 `android/release-notes.txt`，每行会作为更新弹窗的一条说明
3. 在 `android/` 下运行 `.\build-apk.ps1`（产物在 `android/dist/`：`pufinder-v<版本>.apk` + `latest.json`）
4. 运行 `.\publish-app.ps1`：把 APK 和 `latest.json` 复制到 `pu-tool/app/`，并打包 `pu-tool-site.zip`
5. 重新执行上面的 Pages 部署命令
6. 用装了旧版的手机打开 App →「我」→「检查更新」，确认能下载、SHA-256 校验通过、系统安装器能覆盖安装，且本地筛选设置还在

说明：
- 不要把 APK 重命名成与 `latest.json` 中 `apkUrl` 不一致的名字；旧版本 APK 可以留在 `pu-tool/app/`，不影响更新。
- `pu-tool/app/` 与 `*.apk` 已被 `.gitignore` 忽略，发布产物不入库；也可以把 APK 放到 GitHub Releases 再更新 `latest.json` 的 `apkUrl`。
- **签名密钥：** `android/pufinder-release.jks` 和 `android/keystore.properties` 必须长期备份并保密；所有版本必须用同一把密钥签名，否则老用户无法覆盖安装。密钥丢失后只能换包名或让用户卸载重装。

### 团队版 Android（`android-team/`，当前 3.0.2 / 57）

1. 在 `android-team/VERSIONS.md` 占号，改 `build.py` 顶部 `VERSION_CODE` / `VERSION_NAME` / `NOTES`（`VERSION_NAME` 必须正好 5 个字符）
2. 配置环境变量 `PU_JDK`、`PU_KS`、`PU_KS_PASS`、`PU_KS_ALIAS`（可选 `PU_CERT_SHA256`），按 `android-team/README.md` 准备好 `android-team/tools/` 下的 SDK 工具
3. 在 `android-team/` 下运行 `.\build-team.ps1`（或 `python build.py`），产物在 `android-team/out/release/`：`PU++_v<版本>.apk`、`latest.json`、`index.html`
4. 把 APK 和 `latest.json` 上传到站点 `pu/` 目录，`index.html` 覆盖站点根页，再重新执行 Pages 部署
5. 真机确认顶部更新横幅 / 「我 → 检查更新」能下载、SHA-256 校验通过并覆盖安装

> `android-team/keystore/`、`android-team/tools/`、`android-team/build/`、`android-team/out/` 均被 `.gitignore` 忽略；不要提交签名库、口令或 SDK 二进制。

## 四、验收清单

- 登录卡片正常显示，没有白屏
- 学号/手机号密码登录、扫码登录正常，活动列表能拉出来
- 筛选、排序、导出 CSV 正常；筛选漏斗标签能跳转到对应筛选项
- 关闭浏览器再打开仍保持登录（token 在 localStorage）；退出登录后刷新回到登录页
- 页脚显示开源许可证信息；隐私政策页能正常打开
- `curl -I https://<你的域名>/` 包含 `content-security-policy: frame-ancestors 'none'` 与 `x-frame-options: DENY`
- Android：`/app/latest.json` 返回 JSON 且 `Cache-Control: no-cache`；APK 直链大小/SHA-256 与清单一致

## 五、安全注意

- 不要把带 `?token=` 的网址发给别人；页面已加 `noindex`，但网址本身不是密码。
- 不要把 Cloudflare 登录凭证、`wrangler` 凭证文件、`ADMIN_PASSWORD` 或 Android 签名密钥提交到仓库。
- 报名人数和名额以 PU 官方 App 内显示为准。
