# ezBookkeeping Android

[![Android APK](https://github.com/JJJJCG/ezbookkeeping-android/actions/workflows/android.yml/badge.svg)](https://github.com/JJJJCG/ezbookkeeping-android/actions/workflows/android.yml)

[ezBookkeeping](https://github.com/mayswind/ezbookkeeping) 的非官方 Android WebView 客户端。直接打开自托管服务器提供的网页，使用原站登录，不需要生成 API 令牌。无需复制账本或部署中转服务。支持 Android 8.0 及以上，建议保持 Android System WebView 为最新可用版本。

## 安装

1. 登录 GitHub，进入 [Actions](https://github.com/JJJJCG/ezbookkeeping-android/actions/workflows/android.yml)，打开最近一次成功的主分支构建。
2. 下载 **ezBookkeeping-Android**，解压后安装 `ezBookkeeping.apk`。首次安装需要允许所用的文件管理器安装应用。更新时直接覆盖安装本仓库的同签名 APK。
3. 首次启动填写外网地址，例如 `https://books.example.com/`。若有反向代理子路径，请保留完整路径，例如 `https://example.com/books/`。请使用最终站点地址，避免经过其他域名重定向。

## 指定 Wi-Fi 使用内网

首次打开时会显示连接设置。此后直接进入网页，日常使用没有原生顶栏。需要改地址时，可长按桌面应用图标，选择「连接管理 → 修改连接设置」。

在首次设置页开启自动切换，填写内网地址，再点「使用当前 Wi-Fi」或手填一个准确的 Wi-Fi 名称。内外网地址应当指向同一套 ezBookkeeping 服务。

| 网络条件 | 启动时的连接选择 |
| --- | --- |
| 前台默认网络是指定 Wi-Fi，名称完全一致 | 优先内网 |
| 移动数据、其他 Wi-Fi、VPN、名称无法读取、未授权 | 外网 |
| 内网入口首次 GET 加载失败或超时 | 尝试一次外网，可在「重新连接」重试内网 |

- 系统通过精确位置权限和定位开关控制 Wi-Fi 名称的可见性。仅在开启切换时使用，应用不读取坐标，不扫描其他热点，不申请后台定位。拒绝后仍可使用外网。若系统不再弹出授权框，请在应用信息 → 权限中打开精确位置。
- 切换时会重新打开目标站点。处于编辑页或其他子页面时，只短暂提示，回到账本首页后自动切换。应用不会重放记账请求。已打开网页内部的 API 失败不触发自动换站。
- 两个地址若不同源，网站登录状态可能不同。请在两个站点分别登录，应用不会复制令牌。使用同一域名并由内外 DNS 分别解析时，通常只需要填写一个地址。
- Wi-Fi 名称不能证明网络可信。优先使用受信任的 HTTPS 地址。HTTP 仅供明确确认的部署使用，明文传输存在风险。应用不绕过 TLS 校验。跨域链接经确认交给浏览器打开，需要跨域跳转的单点登录可能不适用。

## 网页兼容

网页负责表单、路由和版本更新。外壳避开系统栏、键盘与手势区域，保留同站点导航和返回操作。若服务器升级后旧资源未更新，可长按桌面图标进入「连接管理」，在「连接详情」中查看 WebView 版本及本次最近的概要请求错误码，再清理网页缓存。请先保存正在编辑的内容。此操作不会主动删除 Cookie 和本地登录数据。

支持系统文件选择器上传与另存为。普通下载仅支持同源直连，网页生成的 Blob 导出上限 8 MiB。大文件、需要独立授权的下载或跨域登录可通过「在浏览器打开站点」处理。网站定位与原生扫码未集成。

## 构建与签名

项目使用 Java 17、Gradle 8.13、Android Gradle Plugin 8.11.1、compileSdk / targetSdk 36。主分支推送或手动运行 [Android APK](.github/workflows/android.yml) 只构建、签名并验签，不启动模拟器或运行测试。PR 只做构建，不使用签名密钥。构建版本为 `1.0.<run_number>`。

Fork 后自行签名需配置仓库 Secrets。使用 PKCS12 密钥库，别名 `ezandroid`，私钥口令与库口令相同。将文件的 Base64 放入 `ANDROID_KEYSTORE_B64`，口令放入 `ANDROID_KEYSTORE_PASSWORD`。备份密钥和口令，勿提交到仓库。应用不含实际服务器地址、Wi-Fi 名称或测试账号。

本仓库发布签名证书的 SHA-256 指纹为 `A9:BB:71:53:47:4D:25:19:DD:B9:65:92:01:72:77:5A:EA:92:3F:74:B4:5E:D6:58:59:BA:C8:65:2D:28:54:D0`。
