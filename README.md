# 小企鹅输入法 · 浩科优化版

Fcitx5 Android Haoke Edition — an independently maintained Android input method based on [Fcitx5 Android](https://github.com/fcitx5-android/fcitx5-android). Original authors, history and component licenses are retained. This is not an official upstream release.

[软件介绍与安装包 / App and downloads](https://haoke.org/software/d000c19470bc74b6) · [对应源码 Release / Source release](https://github.com/zh1414319052-lgtm/fcitx5-android-haoke/releases/tag/haoke-v0.1.3.5) · [上游说明](README.upstream.md)

## 0.1.3-haoke.5

在五列离线九宫格、清空撤回与快捷短语面板（`0.1.3-haoke.4`）基础上，全面适配 Android 平板电脑并落地 5 项用户反馈功能：

- **Android 平板电脑与大屏全面适配**：新增平板布局模式（`自动` / `标准宽屏` / `分体拇指键盘` / `紧凑单手居中·靠左·靠右` / `关闭`）及工具栏一键切换；对称分体 26 键配备左右双空格支持滑动移光标；九键/数字键盘宽屏合理居中，展开候选网格 8–10 列、状态栏 4–6 列、设置页 720 dp 居中列，支持分屏与自由窗口。
- **顶部候选栏支持左右滑动与增量加载**：横向候选条支持流畅拖拽翻看候选词，接近末尾自动异步加载后续候选（每次 32 条），兼容展开按钮并可在候选词设置自由开关（默认开启）。
- **九宫格内置繁体 / 简体一键切换**：Rime 九键方案新增 `haoke-nine-key-trad` 状态开关（`states: [ 繁體, 简体 ]`），在状态栏一键切换并本地持久化。
- **五笔 / 码表新增「单字优先」开关**：为 `fcitx5-chinese-addons` 码表引擎新增 `SingleCharFirst` 配置项（默认关闭，中文显示「单字优先」），开启后优先排序单字候选并同步修正自动上屏索引。
- **自定义双拼（`sp.dat`）可视化管理器**：在双拼设置页内置 `sp.dat` 模板生成、编辑校验、SAF 导入/导出与即时重载生效。

主包继续内置 RIME、粤拼、新酷音注音、日语 Anthy、韩语 Hangul、越南语 Unikey、僧伽罗语 Sayura 与 ClearURLs 链接净化，可在“语言与扩展”独立开关，关闭保留配置和学习数据。全页面原生界面与“主题 → 配置 → 键盘配色模式”均保持完整；中英文随系统首选语言，其他语言回退英文。

正式包名 `org.fcitx.fcitx5.android.haoke`，与上游原版和 QA 包共存。词库迁移需从原版导出、在本版导入。签名版本通知仅在设置首页/关于页前台安全状态检查，编辑、离页或后台时取消；输入服务不创建更新客户端，不上传输入、词库或剪贴板，不自动下载安装。服务端仍会看到 IP 等通常的连接信息。没有新增遥测、旧远程公告或后台轮询。

| 正式产物 | 值 |
| --- | --- |
| 版本 | 0.1.3-haoke.5 / versionCode 11305 |
| 系统 / 架构 | Android 6.0+ / API23；armeabi-v7a、arm64-v8a、x86、x86_64 |
| 大小 | 115,518,210 字节（110.17 MiB） |
| APK SHA-256 | `4e346b1803e3648a5958592213f0291ad012db98f64420fa912021a9ce3870d9` |
| 签名证书 SHA-256 | `a455f0d17ec4f31972c9a1dc7d9e3c8f5a7c31dd1e101765d25827780a917bf3` |
| 上游基线 | 0.1.3 / `048f581c652367567b8ee5c28c5163b805288895` |

安装包由维护者通过上述浩科软件页面的既有入口分发，不附在源码 Release。后续正式升级需要相同包名、签名及更高 versionCode。

## 源码、构建与验证

整合发行采用 **GPL-3.0-only**，见 [COPYING.HAOKE](COPYING.HAOKE)。各文件、组件的原许可与作者声明保留，上游许可文本在 [LICENSE](LICENSE)。许可组合、重建步骤与签名边界见 [发行维护说明](docs/HAOKE_RELEASE.md)。

克隆时使用 `git clone --recurse-submodules` 并检出标签 `haoke-v0.1.3.5`；GitHub 自动生成的源码 ZIP 不包含子模块。12 个固定第三方源码/字典归档以同版本 Release 附件提供，下载与校验说明见 [对应源码目录](third-party/corresponding-source/README.md)，版本、原地址和 SHA-256 见 [manifest](third-party/corresponding-source/manifest.json)。包含完整 prebuilder 递归源树、配方和补丁，不使用无法取得内容的 LFS 指针。

需要 Git、Java 21、SDK 36、BuildTools 36.0.0、NDK 28/29+、CMake 3.22.1 及相应 ECM/gettext 主机工具。Windows 构建入口为 `Build-QA.ps1`、`Build-Formal.ps1`；`Build-Formal.ps1 -Unsigned` 用于未签名重建。私钥、密码、网站授权码和机器运行数据库均不随源码发布。第三方重建应采用自己的包名、签名和更新绑定。

本版 **49/49 项单元测试全部通过**，正式配置 `:app:lintRelease` 为 **0 错误、262 警告**（新增代码 0 错误）。设备验证边界与适用范围见 [本版发行记录](docs/RELEASE_0.1.3-haoke.5.md)。

四 ABI 各 33 个原生库、依赖、64 位 ELF 16 KB LOAD、16 KB ZIP 对齐、API 34 签名、四架构补丁符号探针及线上稳定通道只读 Ed25519 验签均已通过。使用固定预编译库完成构建，未宣称在本机重新编译每个第三方库。

图标透明 PNG 原件、资源生成脚本及可编辑 UI 设计在 `design`。字体为 Noto Sans SC / Noto Sans CJK SC / Noto Sans Sinhala，SIL OFL 1.1，允许商用。原栈为 Android Views / Fragment / Material。

## English

Version **0.1.3-haoke.5 (11305)** adds full Android tablet adaptation (`Auto` / `Standard` / `Split` thumb keyboard / `Compact` dock / `Off`, 8–10 column expanded candidate grids, 4–6 column status areas, centered 720 dp settings panes, and full multi-screen / resizable activity support), horizontally scrollable top candidate bar with incremental paging, one-tap Simplified/Traditional switching in offline 9-key Pinyin, a `SingleCharFirst` option for Wubi and all table IMEs, and an in-app custom Shuangpin (`sp.dat`) manager with SAF import/export.

Signed version checks run only on safe foreground settings pages. They are canceled when editing, navigating away or backgrounding. The IME does not create this client; input, dictionaries and clipboard content are not uploaded, and updates are never installed automatically. Normal network connection metadata remains visible to the server. Export/import is required to migrate dictionaries from the upstream app.

All 49 unit tests passed and release lint reported 0 errors and 262 warnings (0 errors in newly added files). The signed universal APK (`115,518,210` bytes, SHA-256 `4e346b1803e3648a5958592213f0291ad012db98f64420fa912021a9ce3870d9`) passed four-ABI native library, 16 KB ELF/ZIP alignment, API 34 signature, feature-symbol and zero-leak checks. Clone recursively, check out `haoke-v0.1.3.5`, and download all 12 pinned corresponding-source/data archives from the matching Release. See the [release record](docs/RELEASE_0.1.3-haoke.5.md) for verification boundaries and corresponding-source build details.
