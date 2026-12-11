# 小企鹅输入法 · 浩科优化版

Fcitx5 Android Haoke Edition — an independently maintained Android input method based on [Fcitx5 Android](https://github.com/fcitx5-android/fcitx5-android). Original authors, history and component licenses are retained. This is not an official upstream release.

[软件介绍与安装包 / App and downloads](https://www.haoke.org/software/d000c19470bc74b6) · [对应源码 Release / Source release](https://github.com/zh1414319052-lgtm/fcitx5-android-haoke/releases/tag/haoke-v0.1.3.6) · [上游说明](README.upstream.md)

## 0.1.3-haoke.6

在平板全面适配、候选栏滑页、九键繁简、五笔单字优先与自定义双拼（`0.1.3-haoke.5`）基础上，结合社区反馈落地 9 项深度体验升级：

- **离线九宫格拼音显示与纯净候选**：顶部编码栏将未锁定数字串实时转为可读分词拼音（如 `ni'hao`），横排与展开候选彻底去除单字多余拼音注音，完整保留左侧动态拼音筛选与音节锁定。
- **九键离线扩充大词库与离线词语联想**：基于内置 GPL 语料构建 26,113 条高频多字词库（`haoke_pinyin_t9.dict.yaml`）与简/繁 26,000 条离线续接联想索引（`haoke_t9_predict.tsv`），纯离线 C++ 引擎上屏自动联想并支持链式点选。
- **平板宽屏九键双区模式**：新增「左数字小键盘 + 右九键（默认）」「左九键 + 右数字小键盘」「单区居中九键」三种模式，数字区直出数字与运算符且不干扰 Rime 选词。
- **分体 26 键人体工学升级**：默认将 `,` `.` 移至底排空格外侧，新增中线双侧冗余键选项（关闭 / 右侧补 G / 右侧补 F+G[默认] / 右侧补 T+G+B）。
- **顶部候选栏自由定制**：支持单字槽宽（紧凑 / 标准 / 宽松）、字体大小（16–26 sp）与候选栏高度（36–56 dp）调节。
- **Rime 方案包 / 小鹤音形一键导入向导**：内置系统文件选择器（SAF）一键导入 `.zip` / `.yaml` 方案包（含 Zip Slip 防护与智能剥离顶层目录），绕过 Android 13/14+ `Android/data` 权限限制并自动部署。
- **最多 9 张背景图轮换皮肤与 26 键外观扩展**：单个自定义图片皮肤支持添加最多 9 张独立裁剪/亮度调节背景图与 4 种轮换模式（固定首图 / 每次弹出顺序 / 随机 / 每日），兼容旧主题 `.zip`；26 键新增顶部常驻独立数字行与 3 套底排功能键预设。
- **可视化键盘布局编辑器**：支持标准 26 键与分体 26 键图形化点选编辑主字符、上划/长按副符号、按键相对宽度（70%–140%，自动归一化）、JSON 导入导出与一键恢复默认。
- **平板手写笔调优**：针对 S-Pen / 主动电容笔优化触控容差防滑动误触，并新增 Air Hover 悬停按键高亮。

主包继续内置 RIME、粤拼、新酷音注音、日语 Anthy、韩语 Hangul、越南语 Unikey、僧伽罗语 Sayura 与 ClearURLs 链接净化，可在“语言与扩展”独立开关，关闭保留配置和学习数据。全页面原生界面与“主题 → 配置 → 键盘配色模式”均保持完整；中英文随系统首选语言，其他语言回退英文。

正式包名 `org.fcitx.fcitx5.android.haoke`，与上游原版和 QA 包共存。词库迁移需从原版导出、在本版导入。签名版本通知仅在设置首页/关于页前台安全状态检查，编辑、离页或后台时取消；输入服务不创建更新客户端，不上传输入、词库或剪贴板，不自动下载安装。服务端仍会看到 IP 等通常的连接信息。没有新增遥测、旧远程公告或后台轮询。

| 正式产物 | 值 |
| --- | --- |
| 版本 | 0.1.3-haoke.6 / versionCode 11306 |
| 系统 / 架构 | Android 6.0+ / API23；armeabi-v7a、arm64-v8a、x86、x86_64 |
| 大小 | 115,907,521 字节（110.54 MiB） |
| APK SHA-256 | `e02c6ca3941883b9a20b4008281c823ef74794ddb1b4c21f79561f235ab148ce` |
| 签名证书 SHA-256 | `a455f0d17ec4f31972c9a1dc7d9e3c8f5a7c31dd1e101765d25827780a917bf3` |
| 上游基线 | 0.1.3 / `048f581c652367567b8ee5c28c5163b805288895` |

安装包由维护者通过上述浩科软件页面的既有入口分发，不附在源码 Release。后续正式升级需要相同包名、签名及更高 versionCode。

## 源码、构建与验证

整合发行采用 **GPL-3.0-only**，见 [COPYING.HAOKE](COPYING.HAOKE)。各文件、组件的原许可与作者声明保留，上游许可文本在 [LICENSE](LICENSE)。许可组合、重建步骤与签名边界见 [发行维护说明](docs/HAOKE_RELEASE.md)。

克隆时使用 `git clone --recurse-submodules` 并检出标签 `haoke-v0.1.3.6`；GitHub 自动生成的源码 ZIP 不包含子模块。12 个固定第三方源码/字典归档以同版本 Release 附件提供，下载与校验说明见 [对应源码目录](third-party/corresponding-source/README.md)，版本、原地址和 SHA-256 见 [manifest](third-party/corresponding-source/manifest.json)。包含完整 prebuilder 递归源树、配方和补丁，不使用无法取得内容的 LFS 指针。九键扩充词库与离线联想索引的离线构建脚本位于 `tools/build_haoke_t9_dict.py`（完全基于内置 GPL 语料生成）。

需要 Git、Java 21、SDK 36、BuildTools 36.0.0、NDK 28/29+、CMake 3.22.1 及相应 ECM/gettext 主机工具。Windows 构建入口为 `Build-QA.ps1`、`Build-Formal.ps1`；`Build-Formal.ps1 -Unsigned` 用于未签名重建。私钥、密码、网站授权码和机器运行数据库均不随源码发布。第三方重建应采用自己的包名、签名和更新绑定。

本版 **56/56 项单元测试全部通过**，正式配置 `:app:lintRelease` 为 **0 错误**（新增代码 0 错误）；物理真机 `PKG110`（Android 17 / API 37）已完成安装冷启动、界面与九宫格实时拼音/离线联想链式上屏验收（0 崩溃）。设备验证边界与适用范围见 [本版发行记录](docs/RELEASE_0.1.3-haoke.6.md)。

四 ABI 各 33 个原生库、依赖、64 位 ELF 16 KB LOAD、16 KB ZIP 对齐、API 34 签名、四架构补丁符号与资产探针及线上稳定通道 Ed25519 验签均已通过。使用固定预编译库完成构建，未宣称在本机重新编译每个第三方库。

图标透明 PNG 原件、资源生成脚本及可编辑 UI 设计在 `design`。字体为 Noto Sans SC / Noto Sans CJK SC / Noto Sans Sinhala，SIL OFL 1.1，允许商用。原栈为 Android Views / Fragment / Material。

## English

Version **0.1.3-haoke.6 (11306)** delivers nine major usability upgrades on top of `0.1.3-haoke.5`: readable segmented Pinyin in the 9-key preedit bar and clean candidates without redundant per-character pinyin comments, a 26,113-entry expanded offline 9-key dictionary (`haoke_pinyin_t9.dict.yaml`) with 26,000-entry offline continuation prediction (`haoke_t9_predict.tsv`), dual-zone tablet 9-key layouts (left numpad + right 9-key / reversed / centered), ergonomic split 26-key bottom punctuation and midline F/G redundancy keys, customizable top candidate bar slot width / font size / height, one-tap SAF Rime scheme pack (e.g., Xiaohe YinXing) importer with Zip Slip protection, up to 9-image auto-rotating custom skins plus a persistent 26-key number row and bottom-row presets, a visual 26-key / split-26-key layout editor with JSON import/export, and tablet stylus (S-Pen / active stylus) anti-slip and Air Hover highlight tuning.

Signed version checks run only on safe foreground settings pages. They are canceled when editing, navigating away or backgrounding. The IME does not create this client; input, dictionaries and clipboard content are not uploaded, and updates are never installed automatically. Normal network connection metadata remains visible to the server. Export/import is required to migrate dictionaries from the upstream app.

All 56 unit tests passed and release lint reported 0 errors. The signed universal APK (`115,907,521` bytes, SHA-256 `e02c6ca3941883b9a20b4008281c823ef74794ddb1b4c21f79561f235ab148ce`) passed four-ABI native library, 16 KB ELF/ZIP alignment, API 34 signature, zero-leak checks, and physical phone verification on `PKG110` (Android 17 / API 37, 0 crashes; physical tablet / stylus hardware remains unverified locally). Clone recursively, check out `haoke-v0.1.3.6`, and download all 12 pinned corresponding-source/data archives from the matching Release. See the [release record](docs/RELEASE_0.1.3-haoke.6.md) for verification boundaries and corresponding-source build details.
