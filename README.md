# 小企鹅输入法 · 浩科优化版

Fcitx5 Android Haoke Edition — an independently maintained Android input method based on [Fcitx5 Android](https://github.com/fcitx5-android/fcitx5-android). Original authors, history and component licenses are retained. This is not an official upstream release.

[浩科软件页面 / Product page](https://www.haoke.org/software/d000c19470bc74b6) · [当前版本源码 / Source](https://github.com/zh1414319052-lgtm/fcitx5-android-haoke/tree/haoke-v0.1.3.9) · [构建说明](docs/HAOKE_RELEASE.md) · [上游说明](README.upstream.md)

## 0.1.3-haoke.9 · Android 11309

- **收起键盘**　修复部分手机上左下角向下箭头点了无响应的问题。底排按键避开系统按钮，工具栏最右边也能轻点或向下滑动收起。选词时仍可单独展开候选列表。
- **切换方案**　轻点地球键切换英文和最近使用的中文方案。长按可选 26 键、九宫格、双拼和英文，也能打开系统输入法列表。空格横滑继续移动光标。
- **延续使用**　保留离线输入、手写、Rime 方案导入、悬浮与平板布局、键帽副符号开关。同签名的浩科正式版可直接覆盖升级。旧版逐个轮换改为默认中英切换，需要原有行为时可在「语言切换键行为」选「轮换输入法」。
- **验证**　82 项单元测试通过。Release Lint 为 0 错误、296 条警告。在一台 OPPO PKG110（Android 17）上从 .8 保留数据升级。反复间隔切换时仍观察到超时帧。详见[使用方法与实测范围](docs/RELEASE_0.1.3-haoke.9.md)。

| 正式构建 | 值 |
| --- | --- |
| 应用 ID | `org.fcitx.fcitx5.android.haoke` |
| 系统与架构 | Android 6.0+ · arm64-v8a、armeabi-v7a、x86、x86_64 |
| 大小 | 117,919,256 字节（112.46 MiB） |
| APK SHA-256 | `67147e9b94cae192791860199f14cde7501a4d7c426e84eeee6e0547e6d0b16c` |
| 证书 SHA-256 | `a455f0d17ec4f31972c9a1dc7d9e3c8f5a7c31dd1e101765d25827780a917bf3` |

本次仅更新源代码。GitHub 页面不提供本版 APK，安装包和更新通知暂未发布。用 `git clone --recurse-submodules --branch haoke-v0.1.3.9 https://github.com/zh1414319052-lgtm/fcitx5-android-haoke.git` 获取完整工程，再按[依赖说明](third-party/corresponding-source/README.md)还原沿用的 12 个固定归档。

## 历史版本 0.1.3-haoke.8 · Android 11308

- 打开 **设置 → 切换键盘**，即可试打九键、26 键、双拼或手写。可单独开关副符号、固定切换键位与离线拼写纠错。
- 展开键盘工具栏，在右侧 **…** 中点 **隐藏副符号** 或 **显示副符号**。字母与副符号分开排版，隐藏保留长按和滑动。
- 增加可拖动和缩放的悬浮键盘、语音输入服务检测、导入预检与逐项结果、剪贴板本地搜索、九宫格自定义双拼。
- 浩科正式版同签升级请直接安装，保留应用数据。此版本为本地正式构建，详细用法、构建及验证范围见 [本版记录](docs/RELEASE_0.1.3-haoke.8.md)。

## 历史版本 0.1.3-haoke.7

在九键显拼音、离线大词库与续接联想、平板九键双区、Rime 一键导入、9 图轮换皮肤与可视化布局编辑器（`0.1.3-haoke.6`）基础上，结合社区反馈落地 **8 项修复与核心升级**：

- **纯离线中文单字手写输入（新增）**：纯 Kotlin 移植开源 `HanziLookupJS`（GNU GPL v3）几何子笔画匹配算法，融合双开源字库 `mmah.json`（Make Me a Hanzi，Arphic Public License，9,507 字带空间位置）与 `orig.json`（15,652 条多笔顺样本 / 10,657 字），首次打开后台懒加载、零闭源 SDK、零联网。配备米字格平滑压感画板、`AutoScaleTextView` 居中大字号候选条、无字态常用中文标点一键上屏，以及顶部展开工具栏、26 键长按 `,`、九宫格长按「短语」三处直达入口。
- **根治类原生平板输入过程闪退（P0 修复）**：调整 `InputView` 初始化时序并补齐 `isKeyboardViewReady` 与 `layoutParams != null` 双重空安全保护，消除平板同步回调导致的 `NullPointerException`。
- **修复软键盘候选词大小不可调 / 无效状态（P1 修复）**：修复 `AutoScaleTextView.setTextSize` 缓存失效与 `CandidateItemUi` 精确 sp 刷新，字号扩展至 `12–30 sp`、高度 `32–64 dp` 即时生效，并在「候选窗口」顶部新增「软键盘顶部候选栏（手机 / 平板）」直达分组。
- **新增「键盘贴合屏幕底部」开关（P1 修复）**：优化 Android 15+ Edge-to-Edge 底部导航栏 inset 计算，并在「虚拟键盘」新增一键贴底开关移除多余手势条垫高。
- **平板分体 26 键与九键调窄靠边 + 自主调左/右（P1 优化）**：分体 26 键与双区九键取消 1040 dp 居中收缩限制、默认「紧凑靠边」并支持「紧凑靠边 / 标准 / 宽大」三档键区宽度。单区九键新增「靠左 / 居中 / 靠右」停靠位置与 `260–500 dp` 自由调宽。
- **一键隐藏 26 键字母下方副符号提示（P2 优化）**：「虚拟键盘」新增开关，关闭后字母居中极简显示且不影响长按/滑动输入符号。
- **单键上划 / 下滑双符号自定义（P2 优化）**：可视化键盘布局编辑器新增「下滑符号」配置及 JSON 导入导出，支持单键上划/下滑独立输出两个不同符号。
- **九宫格内置与自定义英文词库（P2 新增）**：离线内置 261 个常用技术/日常英文词（`fcitx`、`linux`、`android`、`github` 等）并提供「九宫格自定义英文词库」配置页（保留大小写），九键输数字自动出现在候选栏与左侧栏一键上屏。

主包继续内置 RIME、粤拼、新酷音注音、日语 Anthy、韩语 Hangul、越南语 Unikey、僧伽罗语 Sayura 与 ClearURLs 链接净化，可在“语言与扩展”独立开关，关闭保留配置和学习数据。全页面原生界面与“主题 → 配置 → 键盘配色模式”均保持完整。中英文随系统首选语言，其他语言回退英文。

正式包名 `org.fcitx.fcitx5.android.haoke`，与上游原版和 QA 包共存。词库迁移需从原版导出、在本版导入。签名版本通知仅在设置首页/关于页前台安全状态检查，编辑、离页或后台时取消。输入服务与手写引擎不创建更新客户端，不上传输入、词库或剪贴板，不自动下载安装。服务端仍会看到 IP 等通常的连接信息。没有新增遥测、旧远程公告或后台轮询。

| .7 历史构建 | 值 |
| --- | --- |
| 版本 | 0.1.3-haoke.7 / versionCode 11307 |
| 系统 / 架构 | Android 6.0+ / API23。armeabi-v7a、arm64-v8a、x86、x86_64 |
| 大小 | 116,985,183 字节（111.57 MiB） |
| APK SHA-256 | `cb5fd24a9b1933f18e9fa92a00f3792d63d6c987b8885fd2de477c05f56638a9` |
| 签名证书 SHA-256 | `a455f0d17ec4f31972c9a1dc7d9e3c8f5a7c31dd1e101765d25827780a917bf3` |
| 上游基线 | 0.1.3 / `048f581c652367567b8ee5c28c5163b805288895` |

安装包由维护者通过上述浩科软件页面的既有入口分发，不附在源码 Release。后续正式升级需要相同包名、签名及更高 versionCode。

## 源码、构建与历史验证

整合发行采用 **GPL-3.0-only**，见 [COPYING.HAOKE](COPYING.HAOKE)。各文件、组件的原许可与作者声明保留，上游许可文本在 [LICENSE](LICENSE)，手写识别模块开源许可归档于 [third-party/handwriting](third-party/handwriting)（`HanziLookupJS` GNU GPL v3 与 `Make Me a Hanzi` Arphic Public License）。许可组合、重建步骤与签名边界见 [发行维护说明](docs/HAOKE_RELEASE.md)。

重建历史版本 .7 时使用 `git clone --recurse-submodules` 并检出标签 `haoke-v0.1.3.7`。GitHub 自动生成的源码 ZIP 不包含子模块。12 个固定第三方源码/字典归档以同版本 Release 附件提供，下载与校验说明见 [对应源码目录](third-party/corresponding-source/README.md)，版本、原地址和 SHA-256 见 [manifest](third-party/corresponding-source/manifest.json)。包含完整 prebuilder 递归源树、配方和补丁，不使用无法取得内容的 LFS 指针。九键扩充词库与离线联想索引的离线构建脚本位于 `tools/build_haoke_t9_dict.py`（完全基于内置 GPL 语料生成）。

需要 Git、Java 21、SDK 36、BuildTools 36.0.0、NDK 28/29+、CMake 3.22.1 及相应 ECM/gettext 主机工具。Windows 构建入口为 `Build-QA.ps1`、`Build-Formal.ps1`。`Build-Formal.ps1 -Unsigned` 用于未签名重建。私钥、密码、网站授权码和机器运行数据库均不随源码发布。第三方重建应采用自己的包名、签名和更新绑定。

历史版本 .7 的 **61/61 项单元测试全部通过**（含新增 5 项覆盖平板几何、单键上下双滑、九键英文词与真实双字库离线手写汉字识别），正式配置 `:app:lintRelease` 为 **0 错误**。物理真机 `PKG110`（Android 17 / API 37）已完成从 `0.1.3-haoke.6` 同签覆盖升级、首页/九键英文词库/候选窗口/虚拟键盘/关于页截图验收，以及离线手写面板实写「十」「大」并居中显示候选与上屏 `十大` 验收（0 崩溃）。设备验证边界与适用范围见 [本版发行记录](docs/RELEASE_0.1.3-haoke.7.md)。

四 ABI 各 33 个原生库、依赖、64 位 ELF 16 KB LOAD、16 KB ZIP 对齐、API 34 签名、手写双字库与九键资产核验均已通过。使用固定预编译库完成构建，未宣称在本机重新编译每个第三方库。

图标透明 PNG 原件、资源生成脚本及可编辑 UI 设计在 `design`。字体为 Noto Sans SC / Noto Sans CJK SC / Noto Sans Sinhala，SIL OFL 1.1，允许商用。原栈为 Android Views / Fragment / Material。

## English

**0.1.3-haoke.9 (11309)** restores the Android keyboard dismissal button, keeps the bottom keys clear of system controls and adds a dedicated toolbar dismissal button. Tap the globe for English or the last active Chinese layout. Hold it for the full picker. Earlier features such as offline handwriting, nine-key prediction, Rime import, split layouts and optional key legends remain available.

The universal build targets API 36 and supports API 23 and later on all four ABIs shown above. Its size is 117,919,256 bytes. The table lists the APK and signing certificate digests. This is a source-only update. Clone the tag recursively, obtain the 12 pinned source/data archives from the [dependency guide](third-party/corresponding-source/README.md) and follow the [build notes](docs/HAOKE_RELEASE.md).

All 82 unit tests passed. Release lint found zero errors and 296 warnings. An in-place upgrade on one Android 17 OPPO device preserved the tested settings. Some frames missed deadlines during repeated, spaced-out language switches. Other devices and landscape mode have not been verified for this version.

### Earlier changes

**0.1.3-haoke.8 (11308)** added independent key legends, an instant visibility switch, keyboard trials, a floating mode, local clipboard search, import results and optional nine-key double pinyin. Install directly over a matching, previously signed Haoke package. See the [local release notes](docs/RELEASE_0.1.3-haoke.8.md).

### Earlier release 0.1.3-haoke.7

Version **0.1.3-haoke.7 (11307)** delivers eight major fixes and upgrades on top of `0.1.3-haoke.6`: a pure-Kotlin offline single-character Chinese handwriting module combining `HanziLookupJS` (GNU GPL v3) and `Make Me a Hanzi` (Arphic Public License) with a smooth Mi-zi-ge stylus-pressure canvas and centered `AutoScaleTextView` candidate bar; a P0 fix for AOSP tablet initialization crashes; reliable soft-keyboard candidate bar sizing (`12–30 sp` / `32–64 dp`) surfaced at the top of Candidates settings; a one-tap flush-to-bottom toggle for Android 15+ edge-to-edge gesture bars; narrower edge-hugging tablet split/dual-zone width modes and Left/Center/Right dockable single-zone 9-key (`260–500 dp`); a toggle to hide secondary key hints on 26-key; dual swipe-up / swipe-down symbols per key in the Visual Layout Editor; and offline 9-key built-in (261 words) plus custom English words.

Signed version checks run only on safe foreground settings pages. They are canceled when editing, navigating away or backgrounding. The IME and handwriting engine do not create this client; input, dictionaries and clipboard content are not uploaded, and updates are never installed automatically. Normal network connection metadata remains visible to the server. Export/import is required to migrate dictionaries from the upstream app.

All 61 unit tests passed and release lint reported 0 errors. The signed universal APK (`116,985,183` bytes, SHA-256 `cb5fd24a9b1933f18e9fa92a00f3792d63d6c987b8885fd2de477c05f56638a9`) passed four-ABI native library, 16 KB ELF/ZIP alignment, API 34 signature, asset integrity, zero-leak checks, and physical phone verification on `PKG110` (Android 17 / API 37, 0 crashes; physical tablet / stylus hardware remains unverified locally). Clone recursively, check out `haoke-v0.1.3.7`, and download all 12 pinned corresponding-source/data archives from the matching Release. See the [release record](docs/RELEASE_0.1.3-haoke.7.md) for verification boundaries and corresponding-source build details.
