# 0.1.3-haoke.4 — 九键智能拼音筛选、一键清空撤回、快捷短语面板与折叠屏自动布局

2026-12-05。正式版以 Fcitx5 Android 0.1.3 为基线，包名 `org.fcitx.fcitx5.android.haoke`，版本码 `11304`。本版针对 B 站视频（BV18EW764END）评论区反馈集中优化四项高频体验：

1. **五列中文九宫格 + 左侧动态拼音筛选与音节锁定**：左侧新增可滚动竖栏，空闲时显示高频中文标点，输入时实时显示匹配的全部有效拼音音节（内置 424 个有效音节并按真实词频及连贯切分优先排序）；Rime 九键方案升级至 `v2.0`（新索引 `prism: haoke_pinyin_t9_v2`，保留原 `user_dict: haoke_pinyin_t9` 不丢失老用户自造词），点击左侧拼音可原子锁定当前音节并在顶部胶囊显示、点击解锁，不破坏前面已选汉字，解决九键输入人名、生僻词选字困难问题。
2. **全局一键清空输入框 + 10 秒撤回恢复**：顶部工具栏新增「清空输入框」，九键右侧新增智能「重输 / 清空」键；清空后顶部弹出 10 秒撤回横幅可一键还原且不污染剪贴板，密码框与无痕模式不缓存原文。
3. **可视化快捷短语面板 + 九键临时 26 键快速输入**：顶部工具栏与九键右侧新增「短语」入口，卡片网格展示自定义与内置快捷短语并一键上屏；面板顶栏支持跳转短语管理或触发 `v` 快速输入（九键下进入原生 `QuickPhrase` / `Unicode` 时自动临时切换 26 键，结束后自动回九键）。
4. **折叠屏 / 大屏自动布局与九宫格入口引导**：「虚拟键盘设置」新增自动切换布局（默认关闭，支持按屏幕宽度阈值默认 `560 dp` 或按横竖屏在默认拼音与中文九宫格间自动切换，同区间尊重手动切换），并优化输入法列表添加提示与全语言双语回退文案。

## 正式包

- Android 6.0+（API 23），targetSdk 36，覆盖 `arm64-v8a`、`armeabi-v7a`、`x86`、`x86_64`。
- 大小 `115366602` 字节（110.02 MiB），SHA-256 `a20d110918f63c0ea6d757ec6e487bed061205c2d94620f31c4bbab68ef714c5`。
- 沿用浩科正式签名，证书 SHA-256 `a455f0d17ec4f31972c9a1dc7d9e3c8f5a7c31dd1e101765d25827780a917bf3`。已有浩科正式版（如 `0.1.3-haoke.3`）可直接覆盖升级并保留用户词库与配置。
- [软件资料与安装包入口](https://haoke.org/software/d000c19470bc74b6)。正式 APK 由维护者通过既有下载入口分发。

## 验证与源码

- **自动化测试（AUTO TESTED）**：45/45 项单元测试通过（含既有 42 项与新增 `NineKeyAndAutoLayoutTest` 3 项，0 失败、0 错误、0 跳过）；正式配置 `:app:lintRelease` 为 0 错误、260 警告（新增代码 0 警告）。
- **包体与签名静态校验（PASS）**：通用正式 APK 通过 ZIP 完整性、四架构各 33 个原生库及依赖、64 位 ELF 16 KB LOAD 对齐、16 KB ZIP 对齐、v1/v2/v3 及 API 34 签名验签、中英文及多语言桌面标签、Rime 九键 v2.0 资产完整性及零敏感文件泄漏检查。
- **设备运行验收（NOT TESTED）**：已连接物理真机 `PKG110`（Android 17）执行 `adb install` 时触发 ColorOS 未知来源安装安全确认页，按安全规范未绕过系统确认且未擅自改用模拟器替代，真机运行与覆盖升级实测尚未在设备上执行。
- 整合发行采用 **GPL-3.0-only**，保留各组件原许可与作者信息。Rime 九键原子音节锁定引擎以 `plugin/rime/src/main/cpp/haoke-rime-nine-key.patch` 纳入主仓库，CMake 将其应用到固定 Rime 子模块的构建副本。请递归检出 `haoke-v0.1.3.4`，按 [发行维护说明](HAOKE_RELEASE.md) 与 [第三方源码清单](../third-party/corresponding-source/README.md) 重建；该标签的源码 Release 附有 12 个固定依赖及校验文件。

## English

Version **0.1.3-haoke.4 (11304)** addresses four high-frequency user feedback items on top of Fcitx5 Android 0.1.3:

1. **5-column 9-key Pinyin with dynamic left syllable sidebar and atomic syllable locking**: Shows frequent punctuation when idle and live matching Pinyin syllables (all 424 valid syllables ranked by frequency and DP segmentation) while typing; upgrades the bundled Rime 9-key schema to `v2.0` (`prism: haoke_pinyin_t9_v2`, preserving `user_dict: haoke_pinyin_t9`).
2. **One-tap clear input field with 10-second undo**: Adds a toolbar clear button and a smart 9-key reset/clear key with a 10-second non-clipboard undo banner (passwords and incognito fields are never cached).
3. **Visual quick-phrase panel and temporary 26-key switching**: Adds quick-phrase card grids from the toolbar and 9-key sidebar, and automatically switches to 26-key layout when invoking QuickPhrase (`v`) or Unicode input from 9-key mode.
4. **Foldable / large-screen auto-layout and onboarding hint**: Optional layout switching in Virtual Keyboard settings (off by default; width-threshold or orientation-based) between full Pinyin and 9-key Pinyin, plus clearer input-method onboarding copy.

All 45 unit tests passed and release lint reported 0 errors and 260 warnings (0 warnings in newly added files). The signed universal APK (`115366602` bytes, SHA-256 `a20d110918f63c0ea6d757ec6e487bed061205c2d94620f31c4bbab68ef714c5`) passed four-ABI native library, 16 KB ELF/ZIP alignment, API 34 signature and zero-leak checks. Physical-device install on `PKG110` was halted at ColorOS's USB install confirmation prompt (not bypassed; runtime checks marked `NOT TESTED`). Check out `haoke-v0.1.3.4` recursively and fetch the 12 pinned corresponding-source archives from the matching GitHub Release.
