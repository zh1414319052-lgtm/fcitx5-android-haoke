# 0.1.3-haoke.6 — 九键拼音显示与离线词库联想、平板九键双区、Rime 一键导入、9 图轮换皮肤与可视化布局编辑器

2026-12-11。正式版以 Fcitx5 Android 0.1.3 为基线，包名 `org.fcitx.fcitx5.android.haoke`，版本码 `11306`。本版汇总并核实社区反馈（B 站 `BV1i5CLzcE6D` 全部 24 条评论），落地 9 项体验升级：

1. **九键顶部显拼音 + 候选去单字拼音注音**：
   - `haoke_pinyin_t9.schema.yaml` 关闭 `spelling_hints` 并升至 `prism: haoke_pinyin_t9_v3`；`PreeditComponent` 与 `T9PinyinCatalog.formatNineKeyDisplayPreedit` 实时将未锁定数字串转为可读带分词符拼音展示，同时保留原始数字流驱动左侧动态拼音筛选；横排与展开候选双保险去除九键纯拼音注释。
2. **九键离线扩充大词库与离线词语联想**：
   - 基于内置 GPL 语料构建 `plugin/rime/src/main/cpp/haoke_pinyin_t9.dict.yaml`（26,113 条现代及高频多字词）与 `plugin/rime/src/main/cpp/haoke_t9_predict.tsv`（简体 16,000 + 繁体 10,000 条离线续接联想索引），构建脚本为 `tools/build_haoke_t9_dict.py`；在 `haoke-rime-nine-key.patch` 中实现纯离线 C++ 联想候选引擎，上屏自动联想最多 12 词并支持链式点选。
3. **平板宽屏九键双区模式**：
   - 新增「左数字小键盘 + 右九键（默认）」「左九键 + 右数字小键盘」「单区居中九键」三种模式；数字区直出数字与运算符不干扰 Rime 选词，保留动态拼音筛选侧栏。
4. **分体 26 键人体工学升级**：
   - 默认将 `,` `.` 移至最底排左右空格外侧，释放第 3 行右侧按键宽度；新增中线双侧冗余键选项（关闭 / 右侧补 G / 右侧补 F+G[默认] / 右侧补 T+G+B）。
5. **顶部候选栏自由定制**：
   - 支持单字槽宽（紧凑 / 标准 / 宽松）、字体大小（16–26 sp）与候选栏高度（36–56 dp）调节。
6. **Rime 方案包 / 小鹤音形一键 SAF 导入向导**：
   - 新增 `RimeImportFragment` 与 `RimeDataImportManager`，通过系统文件选择器直接导入 `.zip` / `.yaml` 等 Rime 方案文件，内置 Zip Slip 防护、顶层冗余目录智能剥离、双路径说明与一键重新部署，绕过 Android 13/14+ `Android/data` 权限限制。
7. **最多 9 张背景图轮换皮肤与 26 键外观扩展**：
   - 单个自定义皮肤支持添加最多 9 张独立裁剪/亮度调节的背景图与 4 种自动轮换模式（固定首图 / 每次弹出顺序轮换 / 每次弹出随机 / 每日轮换），完整兼容旧主题与 `.zip` 导入导出；26 键新增顶部常驻独立数字行与 3 套底排功能键预设。
8. **可视化键盘布局编辑器与 JSON 分享**：
   - 新增 `KeyboardLayoutEditorFragment`、`CustomKeyboardLayout` 与 `CustomKeyboardLayoutManager`，支持标准 26 键与分体 26 键点选编辑主字符、上划/长按副符号、按键相对宽度（70%–140%，自动行宽归一化）、JSON 导入导出与一键恢复默认。
9. **平板手写笔防误触调优与悬停高亮**：
   - 针对 S-Pen / 主动电容笔在光滑屏幕上的误滑动调优触控容差，并支持 Air Hover 悬停按键高亮；同步补齐 75 条双语及 180+ 语言回退文案。

## 正式包

- Android 6.0+（API 23），targetSdk 36，覆盖 `arm64-v8a`、`armeabi-v7a`、`x86`、`x86_64`。
- 大小 `115,907,521` 字节（110.54 MiB），SHA-256 `e02c6ca3941883b9a20b4008281c823ef74794ddb1b4c21f79561f235ab148ce`。
- 沿用浩科正式签名，证书 SHA-256 `a455f0d17ec4f31972c9a1dc7d9e3c8f5a7c31dd1e101765d25827780a917bf3`。已有浩科正式版（如 `0.1.3-haoke.5`）可直接覆盖升级并保留用户词库与配置。
- [软件资料与安装包入口](https://www.haoke.org/software/d000c19470bc74b6)。正式 APK 由维护者通过既有下载入口分发。

## 验证与源码

- **自动化测试（AUTO TESTED）**：`56/56` 项单元测试全部通过（含 49 项既有单测 + 新增 7 项 `HaokeV6EnhancementsTest`，0 失败、0 错误、0 跳过）；正式配置 `:app:lintRelease` 为 **0 错误**（新增 Kotlin/XML 代码 0 错误）。
- **包体与签名静态校验（PASS）**：通用正式 APK 通过 `tools/verify_release_apk.py` 全部核验：ZIP 完整性、四架构各 33 个原生库及依赖、64 位 ELF 16 KB LOAD 对齐、16 KB ZIP 对齐、v1/v2/v3 及 Android 14（API 34）签名验签、正式证书 SHA-256 精确匹配、非 debuggable、Rime 九键方案/扩充词库/离线联想索引资产完整性及零敏感文件泄漏检查。
- **物理真机验收（DEVICE TESTED）**：在已连接物理真机 `PKG110`（Android 17 / API 37，1080×2376 @ 480 dpi）上完成安装冷启动、设置首页 / Rime 一键导入 / 可视化键盘布局编辑器 / 虚拟键盘选项 / 关于页实机截图验收，并在九宫格拼音真实输入 `6-4-4-2-6` 核验顶部显示 `ni'hao`、候选无单字拼音注音、点击「你好」后自动弹出离线续接联想并链式上屏「你好呀」，全程 `adb logcat` 0 崩溃。
- **未验证边界**：物理大屏平板实机九键双区比例、分体 26 键双手握持手感、实体手写笔（S-Pen 等）悬停压感，以及真机实选第三方 Rime `.zip` 方案包和多张背景图连续弹窗轮换尚未在实体平板上实测（核心逻辑均已由单元测试覆盖）。
- **开源许可与对应源码**：整合发行采用 **GPL-3.0-only**，保留各组件原许可与作者信息。所有上游 C++ 子模块 checkout 保持 0 脏改。请递归检出 `haoke-v0.1.3.6`，按 [发行维护说明](HAOKE_RELEASE.md) 与 [第三方源码清单](../third-party/corresponding-source/README.md) 重建；该标签的源码 Release 附有 12 个固定依赖及校验文件。

## English

Version **0.1.3-haoke.6 (11306)** builds on `0.1.3-haoke.5` with nine community-driven upgrades on top of Fcitx5 Android 0.1.3:

1. **Readable 9-key Pinyin preedit & clean candidates**: Formats unlocked 9-key digits into segmented Pinyin in the preedit bar while keeping the left dynamic Pinyin sidebar intact, and removes redundant per-character pinyin comments from horizontal and expanded candidate strips.
2. **Expanded offline 9-key dictionary & continuation prediction**: Adds `haoke_pinyin_t9.dict.yaml` (26,113 high-frequency phrases) and `haoke_t9_predict.tsv` (16,000 Simplified + 10,000 Traditional continuation entries), generated from bundled GPL corpora via `tools/build_haoke_t9_dict.py` and powered by an offline C++ prediction hook inside `haoke-rime-nine-key.patch`.
3. **Tablet dual-zone 9-key layouts**: Adds Left Numpad + Right 9-Key (default), Left 9-Key + Right Numpad, and Centered Single 9-Key modes on wide screens.
4. **Split 26-key ergonomics**: Moves `,` and `.` to the bottom row outside the split spacebars and adds configurable midline redundancy keys (Off / Right G / Right F+G [default] / Right T+G+B).
5. **Customizable top candidate bar**: Configurable candidate slot width (Compact / Standard / Wide), font size (16–26 sp), and bar height (36–56 dp).
6. **One-tap Rime scheme pack SAF importer**: Imports `.zip` / `.yaml` Rime packs (such as Xiaohe YinXing) through Android SAF with Zip Slip protection, automatic top-folder stripping, and one-tap redeployment without needing manual access to `Android/data`.
7. **9-image auto-rotating custom skins & 26-key options**: Supports up to 9 individually cropped/brightness-adjusted background images per custom theme with 4 rotation modes (Fixed / Sequential / Random / Daily), plus a persistent 26-key number row and 3 bottom-row presets.
8. **Visual keyboard layout editor**: Tap-to-edit primary labels, swipe/long-press symbols, and relative key widths (70%–140% with automatic row normalization) for standard and split 26-key layouts, with JSON import/export and one-tap reset.
9. **Tablet stylus tuning & hover highlight**: Anti-slip touch tolerance tuning and Air Hover key highlights for S-Pen and active styluses, plus 75 bilingual strings synced across 180+ fallback locales.

All 56 unit tests passed and `:app:lintRelease` reported 0 errors. The signed universal APK (`115,907,521` bytes, SHA-256 `e02c6ca3941883b9a20b4008281c823ef74794ddb1b4c21f79561f235ab148ce`) passed four-ABI native library, 16 KB ELF/ZIP alignment, API 34 signature, asset integrity, zero-leak checks, and physical phone verification on `PKG110` (Android 17 / API 37, 0 crashes; physical tablet and stylus hardware remain unverified locally). Check out `haoke-v0.1.3.6` recursively and fetch the 12 pinned corresponding-source archives from the matching GitHub Release.
