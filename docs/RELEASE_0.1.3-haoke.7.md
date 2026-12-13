# 0.1.3-haoke.7 — 纯离线手写输入、类原生平板闪退修复、候选栏真生效、贴底开关、分体靠边与九键英文词

2026-12-14。正式版以 Fcitx5 Android 0.1.3 为基线，包名 `org.fcitx.fcitx5.android.haoke`，版本码 `11307`。本版汇总核查 B 站视频 `BV1R7C4zoEYk` 全部 23 条最新用户评论及 5 张反馈配图，落地 **3 项 Bug 修复 + 5 项体验优化与功能新增**（含纯离线单字手写输入）：

1. **纯离线单字手写输入（新增，纯 Kotlin 零闭源 SDK）**：
   - 移植开源 `HanziLookupJS`（GNU GPL v3）几何子笔画匹配算法，融合双开源字库 `mmah.json`（Make Me a Hanzi，Arphic Public License，9,507 字带笔画空间位置）与 `orig.json`（HanziLookup，GNU GPL v3，15,652 条多笔顺样本 / 10,657 字），双库共同命中字额外加权；首次打开手写面板时后台懒加载，平时零内存开销；
   - 提供米字格压感画板（二次贝塞尔曲线平滑笔迹、高刷采样、S-Pen 压感微调粗细、单点「丶」兼容）与独立 `HandwritingWindow` 手写面板：每落一笔即时刷新顶部 `AutoScaleTextView` 居中大字号候选栏，点击即自动清屏上屏；无字态展示常用中文标点一键上屏；内置撤销一笔、清空、智能退格（有笔迹先撤一笔，无笔迹删前字）、空格、回车与返回键盘；
   - 三处直达入口：顶部展开工具栏画笔按钮、26 键长按 `,` 弹出菜单、九宫格长按「短语」弹出菜单。
2. **根治类原生平板输入过程闪退（P0 修复）**：
   - 修复 `InputView.<init>` 在子 View 构建完成前同步回调 `updateKeyboardSize()` 导致 `updateLayoutParams` 抛出 `NullPointerException` 的问题，调整绑定时序并在 `updateKeyboardSize()` / `onApplyWindowInsets()` 增加 `isKeyboardViewReady` 与 `layoutParams != null` 双重空安全保护。
3. **修复软键盘候选词大小不可调 / 看似无效（P1 修复）**：
   - 修复 `AutoScaleTextView.setTextSize` 缓存失效与 `CandidateItemUi` 精确 sp 刷新，扩展字号至 `12–30 sp`、高度至 `32–64 dp` 并即时生效；在「候选窗口」顶部新增「**软键盘顶部候选栏（手机 / 平板）**」直达分组，与下方「外接物理键盘浮动候选窗」清晰区分。
4. **新增「键盘贴合屏幕底部」开关（P1 修复）**：
   - 优化 Android 15+ Edge-to-Edge 底部导航栏 inset 计算，并在「虚拟键盘」设置紧邻底部边距新增一键开关「键盘贴合屏幕底部」，移除底部手势条额外垫高。
5. **平板分体 26 键与九键调窄靠边 + 自主调左/右（P1 优化）**：
   - 分体 26 键与双区九键默认采用「紧凑靠边」并取消 1040 dp 居中收缩限制让两翼紧贴屏幕边缘，支持「紧凑靠边 / 标准 / 宽大」三档键区宽度；平板单区九键新增「靠左 / 居中 / 靠右」停靠位置与 `260–500 dp`（默认 `360 dp`）自定义宽度，支持长按平板布局键快速切换靠边方向。
6. **一键隐藏字母下方副符号提示（P2 优化）**：
   - 「虚拟键盘」新增「显示按键副符号提示（字母下方数字与符号）」开关，关闭后 26 键字母居中极简显示（保留长按/滑动输入符号能力）。
7. **单键上划 / 下滑输入两个不同符号（P2 优化）**：
   - 打通 `SwipeUp` / `SwipeDown` 行为、`AltTextKeyView` 上下双符号提示与可视化键盘布局编辑器「下滑符号」配置及 JSON 导入导出；留空则沿用全局滑动方向设置。
8. **九宫格输入常用及自定义英文词（P2 新增）**：
   - 新增纯离线 `NineKeyEnglishCatalog`（内置 261 个常用技术/日常英文词）与设置页「九宫格自定义英文词库」（每行一词、保留大小写）；在九宫格输入对应数字串（如 `32489`→`fcitx`、`54689`→`linux`）自动出现在顶部候选栏与左侧栏，点选一键上屏；
   - 同步补齐全部新增中英文双语文案并生成至 180+ 语言回退目录。

## 正式包

- Android 6.0+（API 23），targetSdk 36，覆盖 `arm64-v8a`、`armeabi-v7a`、`x86`、`x86_64`。
- 大小 `116,985,183` 字节（111.57 MiB），SHA-256 `cb5fd24a9b1933f18e9fa92a00f3792d63d6c987b8885fd2de477c05f56638a9`。
- 沿用浩科正式签名，证书 SHA-256 `a455f0d17ec4f31972c9a1dc7d9e3c8f5a7c31dd1e101765d25827780a917bf3`。已有浩科正式版（如 `0.1.3-haoke.6`）可直接覆盖升级并保留用户词库与配置。
- [软件资料与安装包入口](https://www.haoke.org/software/d000c19470bc74b6)。正式 APK 由维护者通过既有下载入口分发。

## 验证与源码

- **自动化测试（AUTO TESTED）**：`61/61` 项单元测试全部通过（含 56 项既有单测 + 新增 5 项 `HaokeV7EnhancementsTest`，涵盖分体三档行宽、单区九键靠边与宽度钳位、单键上下双滑符号、九宫格英文词匹配，以及真实加载 `mmah.json` + `orig.json` 双字库识别「一/二/十/人/口/大/中」等汉字，0 失败、0 错误、0 跳过）；正式配置 `:app:lintRelease` 为 **0 错误**。
- **包体与签名静态校验（PASS）**：通用正式 APK 通过 `tools/verify_release_apk.py` 全部核验：ZIP 完整性、四架构各 33 个原生库及依赖、64 位 ELF 16 KB LOAD 对齐、16 KB ZIP 对齐、v1/v2/v3 及 Android 14（API 34）签名验签、正式证书 SHA-256 精确匹配、非 debuggable、手写双字库及许可证与九键资产完整性、零敏感文件泄漏检查。
- **物理真机验收（DEVICE TESTED）**：在已连接物理真机 `PKG110`（Android 17 / API 37，1080×2376 @ 480 dpi）上完成从 `0.1.3-haoke.6` 同签覆盖升级至 `0.1.3-haoke.7`（`11307`）、首页 / 九宫格自定义英文词库 / 候选窗口软键盘候选栏分组 / 虚拟键盘贴底开关 / 关于页（`0.1.3-haoke.7-release`、浩科工具站与检查浩科版更新）实机截图验收，并在软键盘展开工具栏进入离线手写面板实写「十」「大」验证 `AutoScaleTextView` 居中候选条无裁切、首位精准命中并上屏 `十大` 且自动清屏，全程 `adb logcat` 0 崩溃，测试结束已安全恢复原默认输入法。
- **未验证边界**：物理大屏平板实机上的分体 26 键/单区九键靠边手感、实体手写笔压感实测与真机单键上下双滑交互在单台手机上未全覆盖（核心布局、双滑与几何逻辑均已由 61 项单元测试覆盖）。
- **开源许可与对应源码**：整合发行采用 **GPL-3.0-only**，手写模块归档并保留 `HanziLookupJS`（GNU GPL v3）与 `Make Me a Hanzi`（Arphic Public License）完整许可文件（`assets/bundled/handwriting/` 与 `third-party/handwriting/`）。所有上游 C++ 子模块 checkout 保持 0 脏改。

## English

Version **0.1.3-haoke.7 (11307)** builds on `0.1.3-haoke.6` with eight community-driven fixes and features on top of Fcitx5 Android 0.1.3:

1. **Offline single-character Chinese handwriting input**: Pure Kotlin port of HanziLookupJS (GNU GPL v3) combining `mmah.json` (Make Me a Hanzi, Arphic Public License, 9,507 chars) and `orig.json` (15,652 multi-stroke-order entries / 10,657 chars), lazy-loaded on first use with a Mi-zi-ge smooth-Bezier canvas, stylus pressure tuning, instant candidate bar, idle punctuation shortcuts, undo/clear/backspace/space/enter controls, and three quick entry points (toolbar, 26-key `,` long-press, 9-key Phrases long-press).
2. **Tablet crash fix (P0)**: Fixes a `NullPointerException` during synchronous layout updates in `InputView` initialization on AOSP-based tablets.
3. **Reliable soft-keyboard candidate bar sizing**: Fixes `AutoScaleTextView` text-size cache invalidation and sp scaling (12–30 sp / 32–64 dp) and surfaces a dedicated soft-keyboard candidate bar section at the top of Candidates settings.
4. **Flush keyboard to screen bottom**: Improves Android 15+ edge-to-edge bottom inset handling and adds a one-tap toggle in Virtual Keyboard settings.
5. **Narrower edge-hugging tablet split & 9-key layouts**: Removes the 1040 dp centering cap on split 26-key and dual-zone 9-key layouts with three width modes (Compact / Standard / Wide), and adds Left/Center/Right docking plus adjustable width (260–500 dp) for single-zone tablet 9-key.
6. **Hide secondary key hints**: One-tap toggle to hide sub-labels under 26-key letters without disabling swipe/long-press symbol entry.
7. **Dual swipe-up / swipe-down symbols per key**: Adds optional swipe-down symbol overrides in the Visual Keyboard Layout Editor and JSON import/export.
8. **9-key built-in & custom English words**: Offline T9 English vocabulary (261 built-in words plus user-defined case-preserved words) appearing directly in the candidate bar and sidebar.

All 61 unit tests passed and `:app:lintRelease` reported 0 errors. The signed universal APK (`116,985,183` bytes, SHA-256 `cb5fd24a9b1933f18e9fa92a00f3792d63d6c987b8885fd2de477c05f56638a9`) passed four-ABI native library, 16 KB ELF/ZIP alignment, API 34 signature, asset integrity, zero-leak checks, and physical phone verification on `PKG110` (Android 17 / API 37, 0 crashes).
