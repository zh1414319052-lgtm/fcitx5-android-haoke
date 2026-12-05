# 小企鹅输入法 · 浩科优化版

Fcitx5 Android Haoke Edition — an independently maintained Android input method based on [Fcitx5 Android](https://github.com/fcitx5-android/fcitx5-android). Original authors, history and component licenses are retained. This is not an official upstream release.

[软件介绍与安装包 / App and downloads](https://haoke.org/software/d000c19470bc74b6) · [对应源码 Release / Source release](https://github.com/zh1414319052-lgtm/fcitx5-android-haoke/releases/tag/haoke-v0.1.3.4) · [上游说明](README.upstream.md)

## 0.1.3-haoke.4

在离线九宫格拼音（`0.1.3-haoke.3`）基础上重点强化四项日常输入体验：

- **五列九宫格 + 左侧动态拼音筛选与音节锁定**：空闲时左侧竖栏提供高频中文标点，输入时实时显示匹配的全部 424 个有效拼音音节并支持一键锁定/胶囊点击解锁（保留已选汉字）；底层 Rime 九键方案升级至 `v2.0`（`haoke_pinyin_t9_v2` 新索引，沿用原用户词库 `haoke_pinyin_t9`），解决九键打人名、生僻词翻找困难的问题。
- **全局一键清空输入框 + 10 秒撤回恢复**：顶部工具栏新增「清空输入框」，九键右侧新增智能「重输 / 清空」键；清空后提供 10 秒撤回横幅且不污染剪贴板，密码框与无痕模式不缓存原文。
- **可视化快捷短语面板 + 九键临时 26 键快速输入**：顶部工具栏和九键右侧均可直达快捷短语卡片网格，一键点击上屏；九键下触发原生 `QuickPhrase` / `Unicode` 时自动临时切换 26 键，结束后自动回到九键。
- **折叠屏 / 大屏自动布局与入口引导**：「虚拟键盘设置」新增自动切换布局（默认关闭，支持按屏幕宽度阈值默认 `560 dp` 或按横竖屏在默认拼音与中文九宫格间切换），并优化输入法添加提示与中英文双语回退文案。

主包内置 RIME、粤拼、新酷音注音、日语 Anthy、韩语 Hangul、越南语 Unikey、僧伽罗语 Sayura 与 ClearURLs 链接净化，可在“语言与扩展”独立开关，关闭保留配置和学习数据。全页面原生界面涵盖 30 个功能页面与键盘面板/应用弹窗；“主题 → 配置 → 键盘配色模式”支持跟随系统、手动日间和手动深色。中英文随系统首选语言，其他语言回退英文。

正式包名 `org.fcitx.fcitx5.android.haoke`，与上游原版和 QA 包共存。词库迁移需从原版导出、在本版导入。签名版本通知仅在设置首页/关于页前台安全状态检查，编辑、离页或后台时取消；输入服务不创建更新客户端，不上传输入、词库或剪贴板，不自动下载安装。服务端仍会看到 IP 等通常的连接信息。没有新增遥测、旧远程公告或后台轮询。

| 正式产物 | 值 |
| --- | --- |
| 版本 | 0.1.3-haoke.4 / versionCode 11304 |
| 系统 / 架构 | Android 6.0+ / API23；armeabi-v7a、arm64-v8a、x86、x86_64 |
| 大小 | 115,366,602 字节（110.02 MiB） |
| APK SHA-256 | `a20d110918f63c0ea6d757ec6e487bed061205c2d94620f31c4bbab68ef714c5` |
| 签名证书 SHA-256 | `a455f0d17ec4f31972c9a1dc7d9e3c8f5a7c31dd1e101765d25827780a917bf3` |
| 上游基线 | 0.1.3 / `048f581c652367567b8ee5c28c5163b805288895` |

安装包由维护者通过上述浩科软件页面的既有入口分发，不附在源码 Release。后续正式升级需要相同包名、签名及更高 versionCode。

## 源码、构建与验证

整合发行采用 **GPL-3.0-only**，见 [COPYING.HAOKE](COPYING.HAOKE)。各文件、组件的原许可与作者声明保留，上游许可文本在 [LICENSE](LICENSE)。许可组合、重建步骤与签名边界见 [发行维护说明](docs/HAOKE_RELEASE.md)。

克隆时使用 `git clone --recurse-submodules` 并检出标签 `haoke-v0.1.3.4`；GitHub 自动生成的源码 ZIP 不包含子模块。12 个固定第三方源码/字典归档以同版本 Release 附件提供，下载与校验说明见 [对应源码目录](third-party/corresponding-source/README.md)，版本、原地址和 SHA-256 见 [manifest](third-party/corresponding-source/manifest.json)。包含完整 prebuilder 递归源树、配方和补丁，不使用无法取得内容的 LFS 指针。

需要 Git、Java 21、SDK 36、BuildTools 36.0.0、NDK 28/29+、CMake 3.22.1 及相应 ECM/gettext 主机工具。Windows 构建入口为 `Build-QA.ps1`、`Build-Formal.ps1`；`Build-Formal.ps1 -Unsigned` 用于未签名重建。私钥、密码、网站授权码和机器运行数据库均不随源码发布。第三方重建应采用自己的包名、签名和更新绑定。

本版 **45/45 项单元测试通过**，正式配置 `:app:lintRelease` 为 **0 错误、260 警告**（新增代码 0 警告）。设备验证边界与适用范围见 [本版发行记录](docs/RELEASE_0.1.3-haoke.4.md)。

四 ABI 各 33 个原生库、依赖、64 位 ELF 16 KB LOAD、16 KB ZIP 对齐、API 34 签名及线上稳定通道只读 Ed25519 验签均已通过。使用固定预编译库完成构建，未宣称在本机重新编译每个第三方库。

图标透明 PNG 原件、资源生成脚本及可编辑 UI 设计在 `design`。字体为 Noto Sans SC / Noto Sans CJK SC / Noto Sans Sinhala，SIL OFL 1.1，允许商用。原栈为 Android Views / Fragment / Material。

## English

Version **0.1.3-haoke.4 (11304)** upgrades offline 9-key Pinyin to a 5-column layout with a dynamic left punctuation/Pinyin sidebar and atomic Rime v2.0 syllable locking, adds one-tap input-field clearing with a 10-second non-clipboard undo banner, introduces a visual quick-phrase card panel with automatic temporary 26-key switching for QuickPhrase/Unicode, and adds optional foldable/large-screen auto-layout switching in Virtual Keyboard settings.

Signed version checks run only on safe foreground settings pages. They are canceled when editing, navigating away or backgrounding. The IME does not create this client; input, dictionaries and clipboard content are not uploaded, and updates are never installed automatically. Normal network connection metadata remains visible to the server. Export/import is required to migrate dictionaries from the upstream app.

Clone recursively and check out `haoke-v0.1.3.4`. Download all 12 pinned corresponding-source/data archives from the matching Release and verify them against the manifest linked above. The integrated distribution uses GPL-3.0-only, with original file/component notices retained. Source, build recipes, tests, design assets and font licenses are provided; signing keys and credentials are excluded. See the release-maintenance document for complete prerequisites and reconstruction limits.

All 45 unit tests passed and release lint reported 0 errors and 260 warnings (0 in newly added files). The signed universal APK passed four-ABI native library, 16 KB ELF/ZIP alignment and API 34 signature checks. See the [release record](docs/RELEASE_0.1.3-haoke.4.md) for verification boundaries and corresponding-source build details.
