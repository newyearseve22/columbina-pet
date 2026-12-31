# Plus 1.18.16 · Android / Windows

[长期记忆、识图、提醒与使用说明](MEMORY.md)。本分支只含可公开的代码与原项目资源，不带本机人设、签名、聊天或运行配置。网页端不包含桌面专属功能。

# 哥伦比娅跨端客户端

Android、Windows 和浏览器共用版本号和长期记忆交换格式。三个客户端均支持离线互动、接入模型、图片聊天与本机记忆。Android 的系统悬浮窗和 Windows 的托盘、区域截图按各自系统实现。

[下载最新安装包和便携包](https://github.com/nameyygu/columbina-pet/releases/latest)

| 平台 | 运行条件 | 开始使用 |
| --- | --- | --- |
| Android | Android 9 或更高 | 安装签名 APK。已有同签名正式版可覆盖升级。 |
| Windows | Windows 10 / 11 x64 | 完整解压 Windows ZIP，双击「哥伦比娅.exe」。 |
| Web | Node.js 24 或更高，支持 IndexedDB 和 Web Crypto 的浏览器 | 解压 Web ZIP，运行 `node server.js`，打开 `http://127.0.0.1:8787/`。 |

### 在设备间迁移记忆

在旧设备的「长期记忆」页导出 JSON，在新设备的同一页导入。导入按文本合并，任意一端置顶的条目会继续置顶，重复导入不会重复添加。文件是明文，只携带记忆文本和置顶状态。聊天日志、称呼、截图、API 密钥及设备权限分别由所在设备管理。1.17 及更早版本需要先升级到带有导出入口的版本。

公开安装包使用月牙图案。代码沿用仓库 MIT 许可。外部美术和其他第三方素材的权利归各自权利人。接入 AI 后，所选服务商会收到生成回复所需的消息和上下文。

### 从源码构建

克隆整个仓库。以下命令从仓库根目录执行，三个项目均需要 Node.js 24。版本由 `clients/release.json` 管理。

| 目标 | 额外工具 | 命令 |
| --- | --- | --- |
| Android | JDK 21、Android SDK 36 | 在 `clients/android` 运行 `./gradlew :app:assembleDebug`，Windows 使用 `.\gradlew.bat :app:assembleDebug` |
| Windows | Windows x64、Python 3.11+、.NET Framework 4.x 的 csc | 在 `clients/windows` 运行 `py build.py --electron <官方压缩包路径>` |
| Web | 直接运行只需 Node.js；打 ZIP 需要 Python 3.11+ | 在 `clients/web` 运行 `npm start`，测试用 `npm test`，打包用 `python build.py` |

Windows 构建校验 Electron v43.3.0 的 win32-x64 官方 ZIP，支持使用已下载的 Electron 缓存。Windows 与 Web 便携包输出到各自的 `dist/`。Android 发布版用 `:app:assembleRelease`；签名读取当前进程的 `MOON_STORE` 和 `MOON_PASS`，别名为 `moon`。[Electron 官方归档](https://github.com/electron/electron/releases/tag/v43.3.0)

旧版桌面插件的安装方法见[仓库首页](../README.md)。
