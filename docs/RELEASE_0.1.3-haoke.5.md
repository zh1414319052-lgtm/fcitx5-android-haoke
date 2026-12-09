# 0.1.3-haoke.5 — 平板电脑全面适配、顶部候选栏滑动翻页、九键简繁切换、五笔单字优先与自定义双拼管理

2026-12-09。正式版以 Fcitx5 Android 0.1.3 为基线，包名 `org.fcitx.fcitx5.android.haoke`，版本码 `11305`。本版针对 B 站视频（BV1qY4n6sE1W）全部 68 条评论反馈核实落地 5 类有效改进，并全面增强 Android 平板与大屏设备体验：

1. **Android 平板电脑与大屏全面适配**：
   - 新增「平板键盘布局模式」（`自动` / `标准宽屏` / `分体拇指键盘` / `紧凑单手居中·靠左·靠右` / `关闭`）及顶部工具栏一键切换按钮，支持大屏/横屏下对称分体 26 键（左右双空格支持滑动移光标，适配多语脚本）与舒适宽屏高度上限。
   - 九宫格与数字键盘在宽屏下自动限制合理宽度居中显示（默认约 460 dp），展开候选网格自适应 8–10 列，状态栏自适应 4–6 列，设置页与输入法管理列表在宽屏下居中 720 dp 阅读列，Manifest 补齐多屏密度与 `resizeableActivity="true"`（分屏/自由窗口流畅响应）。
2. **顶部候选栏支持左右滑动与增量加载**：
   - 顶部横向候选栏支持流畅手指左右拖拽浏览更多候选字，滑动接近末尾时自动异步增量加载后续候选（每次 32 条），兼容展开候选按钮且可在「候选词设置」自由开关（默认开启）。
3. **九宫格内置繁体 / 简体一键切换**：
   - 离线 Rime 九键引擎与 `haoke_pinyin_t9.schema.yaml` 新增 `haoke-nine-key-trad` 状态动作与 `zh_hans` 简繁开关（`states: [ 繁體, 简体 ]`），在键盘状态栏一键切换并持久化保存至 `PkgConfig/haoke_nine_key_trad`，切换后同步更新状态徽标与重进会话状态。
4. **五笔（及所有码表输入法）新增「单字优先」开关**：
   - 通过构建时补丁 `lib/fcitx5-chinese-addons/src/main/cpp/haoke-table-single-char-first.patch` 为码表引擎增加 `SingleCharFirst` 配置项（默认关闭，含简体中文翻译「单字优先」），开启后保持原有候选相对顺序的前提下将单字候选置顶，并同步修正自动上屏索引。
5. **自定义双拼方案（`sp.dat`）可视化管理与引导**：
   - 在双拼输入法配置页内置「自定义双拼方案（sp.dat）」入口与管理器（`CustomShuangpinFragment`），支持内置标准模板一键生成、可视化编辑校验、通过系统文件选择器（SAF）导入/导出 `sp.dat`，保存后立即重载生效并同步引导至双拼方案选择。

## 正式包

- Android 6.0+（API 23），targetSdk 36，覆盖 `arm64-v8a`、`armeabi-v7a`、`x86`、`x86_64`。
- 大小 `115,518,210` 字节（110.17 MiB），SHA-256 `4e346b1803e3648a5958592213f0291ad012db98f64420fa912021a9ce3870d9`。
- 沿用浩科正式签名，证书 SHA-256 `a455f0d17ec4f31972c9a1dc7d9e3c8f5a7c31dd1e101765d25827780a917bf3`。已有浩科正式版（如 `0.1.3-haoke.4`）可直接覆盖升级并保留用户词库与配置。
- [软件资料与安装包入口](https://haoke.org/software/d000c19470bc74b6)。正式 APK 由维护者通过既有下载入口分发。

## 验证与源码

- **自动化测试（AUTO TESTED）**：49/49 项单元测试全部通过（含既有 45 项与新增 `TabletAndShuangpinPolicyTest` 4 项，0 失败、0 错误、0 跳过）；正式配置 `:app:lintRelease` 为 0 错误、262 警告（新增 Kotlin/XML 代码 0 错误；新增英文字符串 `%d mappings` 触发 2 条 `PluralsCandidate` 建议级警告）。
- **包体与签名静态校验（PASS）**：通用正式 APK 通过 ZIP 完整性、四架构各 33 个原生库及依赖、64 位 ELF 16 KB LOAD 对齐、16 KB ZIP 对齐、v1/v2/v3 及 API 34 签名验签、中英文及多语言桌面标签、平板多屏与可调整大小清单声明、四架构 `librime.so`（九键简繁）与 `libtable.so`（五笔单字优先）、简体中文 `.mo` 与 Rime 方案资产完整性及零敏感文件泄漏检查。
- **线上更新源只读验证（PASS）**：`GET https://haoke.org/api/client-updates/v2/Android/org.fcitx.fcitx5.android.haoke/stable` 返回 HTTP 200 且 Ed25519 验签通过，线上保持 `0.1.3-haoke.4`（`revision=4`）原样未改动。
- **设备运行验收（NOT TESTED）**：复查 `adb devices -l` 时当前无已授权物理手机在线，按规则未擅自改用模拟器替代，真机运行、平板实机布局及旧版覆盖升级均标为 `NOT TESTED`。
- 整合发行采用 **GPL-3.0-only**，保留各组件原许可与作者信息。九键 Rime 补丁位于 `plugin/rime/src/main/cpp/haoke-rime-nine-key.patch`，码表单字优先补丁位于 `lib/fcitx5-chinese-addons/src/main/cpp/haoke-table-single-char-first.patch`，两者均在 CMake 构建副本上应用，上游两个子模块 checkout 保持 0 脏改。请递归检出 `haoke-v0.1.3.5`，按 [发行维护说明](HAOKE_RELEASE.md) 与 [第三方源码清单](../third-party/corresponding-source/README.md) 重建；该标签的源码 Release 附有 12 个固定依赖及校验文件。

## English

Version **0.1.3-haoke.5 (11305)** delivers full Android tablet adaptation and resolves five verified user feedback items on top of Fcitx5 Android 0.1.3:

1. **Android tablet & large-screen adaptation**: Adds configurable tablet keyboard layouts (`Auto`, `Standard`, `Split` thumb keyboard with dual spacebars supporting cursor swipe, `Compact` centered/left/right dock, and `Off`), a toolbar quick-switch button, comfortable tablet height caps, centered 9-key/numpad widths, wider 8–10 column expanded candidate grids, 4–6 column status areas, centered 720 dp settings panes, and full multi-screen / `resizeableActivity="true"` manifest declarations.
2. **Scrollable top candidate bar with incremental loading**: Supports smooth horizontal swiping across candidates with asynchronous incremental paging (`getCandidates(offset, 32)`) near the end of the strip (enabled by default, configurable in Candidate settings).
3. **One-tap Simplified / Traditional toggle in 9-key Pinyin**: Adds `haoke-nine-key-trad` action and persistent `zh_hans` state (`states: [ 繁體, 简体 ]`) to the bundled offline Rime 9-key schema and status bar.
4. **Single-character-first option for Wubi & all table IMEs**: Adds a build-time patch (`haoke-table-single-char-first.patch`) introducing `SingleCharFirst` (default `false`, localized as 「单字优先」) with stable ordering and updated auto-select index.
5. **Custom Shuangpin (`sp.dat`) manager & onboarding**: Adds an in-app `sp.dat` editor, template generator, validator and SAF import/export manager directly inside Shuangpin settings with immediate config reload.

All 49 unit tests passed and release lint reported 0 errors and 262 warnings (0 errors in newly added files). The signed universal APK (`115,518,210` bytes, SHA-256 `4e346b1803e3648a5958592213f0291ad012db98f64420fa912021a9ce3870d9`) passed four-ABI native library, 16 KB ELF/ZIP alignment, API 34 signature, feature-symbol, and zero-leak checks. No authorized physical Android device was online during final verification (`NOT TESTED`). Check out `haoke-v0.1.3.5` recursively and fetch the 12 pinned corresponding-source archives from the matching GitHub Release.
