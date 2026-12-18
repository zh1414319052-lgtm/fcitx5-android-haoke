/*
 * SPDX-License-Identifier: LGPL-2.1-or-later
 * SPDX-FileCopyrightText: Copyright 2021-2026 Fcitx5 for Android Contributors
 */
package org.fcitx.fcitx5.android.input.keyboard

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Typeface
import android.view.View
import androidx.annotation.Keep
import androidx.core.view.allViews
import org.fcitx.fcitx5.android.R
import org.fcitx.fcitx5.android.core.InputMethodEntry
import org.fcitx.fcitx5.android.core.KeyState
import org.fcitx.fcitx5.android.core.KeyStates
import org.fcitx.fcitx5.android.core.KeySym
import org.fcitx.fcitx5.android.data.keyboard.CustomKeyboardLayoutManager
import org.fcitx.fcitx5.android.data.prefs.AppPrefs
import org.fcitx.fcitx5.android.data.prefs.ManagedPreference
import org.fcitx.fcitx5.android.data.theme.Theme
import org.fcitx.fcitx5.android.input.popup.PopupAction
import org.fcitx.fcitx5.android.input.ScriptTypeface
import org.fcitx.fcitx5.android.input.picker.PickerWindow
import splitties.views.imageResource

@SuppressLint("ViewConstructor")
class TextKeyboard private constructor(
    context: Context,
    theme: Theme,
    val languageLayout: LanguageLayout,
    val layoutConfig: TextLayoutConfig,
    private val nineKeySidebar: NineKeySidebarView?
) : BaseKeyboard(
    context,
    theme,
    layoutFor(context, languageLayout, layoutConfig),
    leftSidebar = nineKeySidebar,
    leftSidebarWidthPercent = when {
        nineKeySidebar == null -> 0f
        layoutConfig.isNineKeyDual -> dualNineKeySidebarWidth(layoutConfig.splitWidthMode)
        else -> NINE_KEY_SIDEBAR_WIDTH
    },
    leftSidebarRowCount = if (nineKeySidebar != null) 3 else 0,
    leftSidebarOffsetPercent = when {
        nineKeySidebar == null -> 0f
        layoutConfig.nineKeyDualMode == TabletNineKeyMode.LeftNumberRightT9 ->
            layoutConfig.splitWidthMode.dualNumZonePercent() + layoutConfig.splitWidthMode.dualNineKeyGapPercent()
        else -> 0f
    },
    leftSidebarOverlay = nineKeySidebar != null && layoutConfig.isNineKeyDual
) {

    data class TextLayoutConfig(
        val splitLayout: Boolean = false,
        val nineKeyDualMode: TabletNineKeyMode = TabletNineKeyMode.Centered,
        val splitWidthMode: TabletSplitWidthMode = TabletSplitWidthMode.Compact,
        val splitCommaPeriodBottom: Boolean = true,
        val splitMiddleRedundant: SplitMiddleRedundantMode = SplitMiddleRedundantMode.FG,
        val showNumberRow: Boolean = false,
        val bottomRowPreset: BottomRowLayoutPreset = BottomRowLayoutPreset.Standard,
        val fixedSwitch: Boolean = false,
        val customLayoutRevision: Long = 0L
    ) {
        val isNineKeyDual: Boolean
            get() = nineKeyDualMode != TabletNineKeyMode.Centered
    }

    val splitLayout: Boolean
        get() = layoutConfig.splitLayout

    constructor(
        context: Context,
        theme: Theme,
        languageLayout: LanguageLayout = LanguageLayout.Latin,
        splitLayout: Boolean = false,
        layoutConfig: TextLayoutConfig = currentLayoutConfig(splitLayout, TabletNineKeyMode.Centered)
    ) : this(
        context,
        theme,
        languageLayout,
        layoutConfig.copy(
            splitLayout = layoutConfig.splitLayout && languageLayout != LanguageLayout.NineKeyPinyin,
            nineKeyDualMode = if (languageLayout == LanguageLayout.NineKeyPinyin) layoutConfig.nineKeyDualMode else TabletNineKeyMode.Centered
        ),
        if (languageLayout == LanguageLayout.NineKeyPinyin) NineKeySidebarView(context, theme) else null
    )

    enum class CapsState { None, Once, Lock }

    companion object {
        const val Name = "Text"
        private const val NINE_KEY_SIDEBAR_WIDTH = 0.16f
        private const val NINE_KEY_BODY_WIDTH = 1f - NINE_KEY_SIDEBAR_WIDTH
        private const val NINE_KEY_COL_WIDTH = 0.22f / NINE_KEY_BODY_WIDTH
        private const val NINE_KEY_ACTION_WIDTH = 0.18f / NINE_KEY_BODY_WIDTH

        // Tablet dual-zone 9-key dynamic geometry helpers (always sum to 1.00f)
        private fun dualNineKeyT9Zone(widthMode: TabletSplitWidthMode): Float =
            1f - widthMode.dualNumZonePercent() - widthMode.dualNineKeyGapPercent()

        private fun dualNineKeySidebarWidth(widthMode: TabletSplitWidthMode): Float =
            dualNineKeyT9Zone(widthMode) * 0.19f

        private const val SPLIT_GAP_WIDTH = 0.28f

        fun currentLayoutConfig(
            splitLayout: Boolean,
            nineKeyDualMode: TabletNineKeyMode,
            customLayoutRevision: Long = CustomKeyboardLayoutManager.getProfile().revision
        ): TextLayoutConfig {
            val prefs = AppPrefs.getInstance().keyboard
            return TextLayoutConfig(
                splitLayout = splitLayout,
                nineKeyDualMode = nineKeyDualMode,
                splitWidthMode = prefs.tabletSplitWidthMode.getValue(),
                splitCommaPeriodBottom = prefs.splitCommaPeriodBottom.getValue(),
                splitMiddleRedundant = prefs.splitMiddleRedundantKeys.getValue(),
                showNumberRow = prefs.showNumberRowOnTextKeyboard.getValue(),
                bottomRowPreset = prefs.bottomRowLayoutPreset.getValue(),
                fixedSwitch = prefs.fixedSwitch.getValue(),
                customLayoutRevision = customLayoutRevision
            )
        }

        private fun layoutFor(
            context: Context,
            profile: LanguageLayout,
            config: TextLayoutConfig
        ): List<List<KeyDef>> {
            if (profile == LanguageLayout.NineKeyPinyin) {
                return if (config.isNineKeyDual) {
                    nineKeyDualLayout(
                        context,
                        numberOnLeft = config.nineKeyDualMode == TabletNineKeyMode.LeftNumberRightT9,
                        widthMode = config.splitWidthMode
                    )
                } else {
                    nineKeyLayout(context, config.fixedSwitch)
                }
            }
            if (!profile.isScript || profile.rows.size == 3) {
                return if (config.splitLayout) {
                    buildSplitLayout(
                        commaPeriodBottom = config.splitCommaPeriodBottom,
                        redundantMode = config.splitMiddleRedundant,
                        showNumberRow = config.showNumberRow,
                        widthMode = config.splitWidthMode,
                        fixedSwitch = config.fixedSwitch
                    )
                } else {
                    buildStandardLayout(
                        showNumberRow = config.showNumberRow,
                        bottomRowPreset = config.bottomRowPreset,
                        fixedSwitch = config.fixedSwitch
                    )
                }
            }
            val split = config.splitLayout
            if (!split) {
                val rows = profile.rows.map { row ->
                    row.map { c ->
                        val raw = c.toString()
                        KeyDef(KeyDef.Appearance.AltText(raw, "", 21f, percentWidth = 1f / row.length),
                            setOf(KeyDef.Behavior.Press(KeyAction.FcitxKeyAction(raw))),
                            arrayOf(KeyDef.Popup.Preview(raw), KeyDef.Popup.Keyboard.Preset(raw)))
                    }
                }
                if (config.fixedSwitch) return rows + listOf(listOf(
                    LayoutSwitchKey("123", NumberKeyboard.Name, 0.15f), LanguageKey(0.10f),
                    LayoutSwitchKey("!?#", PickerWindow.Key.Symbol.name, 0.105f),
                    CapsKey(0.11f), SpaceKey(), BackspaceKey(0.12f), ReturnKey()))
                return rows + listOf(listOf(CapsKey(), LayoutSwitchKey("?123", percentWidth = 0.15f),
                    LanguageKey(), SpaceKey(), BackspaceKey(), ReturnKey()))
            }
            val splitGap = config.splitWidthMode.splitGapPercent()
            val halfWidth = (1f - splitGap) / 2f
            val splitRows = profile.rows.map { row ->
                val leftCount = (row.length + 1) / 2
                val rightCount = row.length - leftCount
                val leftKeyWidth = if (leftCount > 0) halfWidth / leftCount else 0f
                val rightKeyWidth = if (rightCount > 0) halfWidth / rightCount else 0f
                buildList {
                    for (i in 0 until leftCount) {
                        val raw = row[i].toString()
                        add(
                            KeyDef(
                                KeyDef.Appearance.AltText(raw, "", 20f, percentWidth = leftKeyWidth),
                                setOf(KeyDef.Behavior.Press(KeyAction.FcitxKeyAction(raw))),
                                arrayOf(KeyDef.Popup.Preview(raw), KeyDef.Popup.Keyboard.Preset(raw))
                            )
                        )
                    }
                    add(SpacerKey(splitGap))
                    for (i in leftCount until row.length) {
                        val raw = row[i].toString()
                        add(
                            KeyDef(
                                KeyDef.Appearance.AltText(raw, "", 20f, percentWidth = rightKeyWidth),
                                setOf(KeyDef.Behavior.Press(KeyAction.FcitxKeyAction(raw))),
                                arrayOf(KeyDef.Popup.Preview(raw), KeyDef.Popup.Keyboard.Preset(raw))
                            )
                        )
                    }
                }
            }
            if (config.fixedSwitch) return splitRows + listOf(listOf(
                LayoutSwitchKey("123", NumberKeyboard.Name, 0.15f), LanguageKey(0.10f),
                SpaceKey(percentWidth = halfWidth - 0.25f), SpacerKey(splitGap),
                SpaceKey(percentWidth = halfWidth * 0.20f, viewId = R.id.button_space_right),
                LayoutSwitchKey("!?#", PickerWindow.Key.Symbol.name, halfWidth * 0.19f),
                CapsKey(halfWidth * 0.19f), BackspaceKey(halfWidth * 0.19f), ReturnKey(halfWidth * 0.23f)
            ))
            return splitRows + listOf(
                listOf(
                    CapsKey(halfWidth * 0.225f),
                    LayoutSwitchKey("?123", percentWidth = halfWidth * 0.25f),
                    LanguageKey(halfWidth * 0.20f),
                    SpaceKey(percentWidth = halfWidth * 0.325f),
                    SpacerKey(splitGap),
                    SpaceKey(percentWidth = halfWidth * 0.40f, viewId = R.id.button_space_right),
                    BackspaceKey(halfWidth * 0.275f),
                    ReturnKey(halfWidth * 0.325f)
                )
            )
        }

        private fun directCommitNumKey(
            label: String,
            commitText: String = label,
            percentWidth: Float = 0.08f,
            variant: KeyDef.Appearance.Variant = KeyDef.Appearance.Variant.Normal
        ): KeyDef {
            return KeyDef(
                KeyDef.Appearance.Text(
                    displayText = label,
                    textSize = 19f,
                    textStyle = Typeface.NORMAL,
                    percentWidth = percentWidth,
                    variant = variant
                ),
                setOf(KeyDef.Behavior.Press(KeyAction.CommitAction(commitText))),
                arrayOf(KeyDef.Popup.Preview(label))
            )
        }

        private fun nineKey(
            digit: Char,
            letters: String,
            previewLabel: String = letters,
            percentWidth: Float = NINE_KEY_COL_WIDTH
        ): KeyDef {
            return KeyDef(
                KeyDef.Appearance.NineKey(
                    digitText = digit.toString(),
                    lettersText = letters,
                    percentWidth = percentWidth
                ),
                setOf(
                    KeyDef.Behavior.Press(KeyAction.FcitxKeyAction(
                        if (digit == '1') "'" else digit.toString()
                    )),
                    KeyDef.Behavior.LongPress(KeyAction.CommitAction(digit.toString()))
                ),
                arrayOf(KeyDef.Popup.Preview(previewLabel))
            )
        }

        private fun nineKeyClearDef(percentWidth: Float, clearLabel: String): KeyDef = KeyDef(
            KeyDef.Appearance.Text(
                displayText = clearLabel,
                textSize = 15f,
                textStyle = Typeface.BOLD,
                percentWidth = percentWidth,
                variant = KeyDef.Appearance.Variant.Alternative,
                viewId = R.id.button_nine_key_clear
            ),
            setOf(KeyDef.Behavior.Press(KeyAction.ClearInputFieldAction))
        )

        private fun nineKeyPhraseDef(percentWidth: Float, phraseLabel: String): KeyDef = KeyDef(
            KeyDef.Appearance.Text(
                displayText = phraseLabel,
                textSize = 15f,
                textStyle = Typeface.BOLD,
                percentWidth = percentWidth,
                variant = KeyDef.Appearance.Variant.Alternative,
                viewId = R.id.button_nine_key_phrase
            ),
            setOf(KeyDef.Behavior.Press(KeyAction.OpenQuickPhrasePanelAction)),
            arrayOf(
                KeyDef.Popup.Menu(
                    arrayOf(
                        KeyDef.Popup.Menu.Item(
                            "Handwriting",
                            R.drawable.ic_baseline_draw_24,
                            KeyAction.OpenHandwritingPanelAction
                        ),
                        KeyDef.Popup.Menu.Item(
                            "QuickPhrase",
                            R.drawable.ic_baseline_format_quote_24,
                            KeyAction.QuickPhraseAction
                        ),
                        KeyDef.Popup.Menu.Item(
                            "Emoji",
                            R.drawable.ic_baseline_tag_faces_24,
                            KeyAction.PickerSwitchAction()
                        ),
                        KeyDef.Popup.Menu.Item(
                            "Unicode",
                            R.drawable.ic_logo_unicode,
                            KeyAction.UnicodeAction
                        )
                    )
                )
            )
        )

        /**
         * Tablet dual-zone 9-key layout: independent direct-commit numeric keypad on one side
         * + complete 9-key pinyin keypad with dynamic syllable sidebar on the other side,
         * hugging the left/right edges with a generous thumb gap in the center.
         */
        fun nineKeyDualLayout(
            context: Context,
            numberOnLeft: Boolean,
            widthMode: TabletSplitWidthMode = TabletSplitWidthMode.Compact
        ): List<List<KeyDef>> {
            val splitLabel = context.getString(R.string.nine_key_split)
            val clearLabel = context.getString(R.string.nine_key_clear)
            val phraseLabel = context.getString(R.string.nine_key_phrase)

            val numZone = widthMode.dualNumZonePercent()
            val gapWidth = widthMode.dualNineKeyGapPercent()
            val t9Zone = dualNineKeyT9Zone(widthMode)
            val numColW = numZone / 4f
            val sidebarW = dualNineKeySidebarWidth(widthMode)
            val colW = t9Zone * 0.205f
            val actionW = t9Zone * 0.195f

            val numRows = listOf(
                listOf(
                    directCommitNumKey("1", percentWidth = numColW),
                    directCommitNumKey("2", percentWidth = numColW),
                    directCommitNumKey("3", percentWidth = numColW),
                    directCommitNumKey("+", percentWidth = numColW, variant = KeyDef.Appearance.Variant.Alternative)
                ),
                listOf(
                    directCommitNumKey("4", percentWidth = numColW),
                    directCommitNumKey("5", percentWidth = numColW),
                    directCommitNumKey("6", percentWidth = numColW),
                    directCommitNumKey("-", percentWidth = numColW, variant = KeyDef.Appearance.Variant.Alternative)
                ),
                listOf(
                    directCommitNumKey("7", percentWidth = numColW),
                    directCommitNumKey("8", percentWidth = numColW),
                    directCommitNumKey("9", percentWidth = numColW),
                    directCommitNumKey("×", "*", percentWidth = numColW, variant = KeyDef.Appearance.Variant.Alternative)
                ),
                listOf(
                    directCommitNumKey(".", percentWidth = numColW, variant = KeyDef.Appearance.Variant.Alternative),
                    directCommitNumKey("0", percentWidth = numColW),
                    directCommitNumKey("=", percentWidth = numColW, variant = KeyDef.Appearance.Variant.Alternative),
                    directCommitNumKey("/", percentWidth = numColW, variant = KeyDef.Appearance.Variant.Alternative)
                )
            )

            val t9Rows = listOf(
                listOf(
                    SpacerKey(sidebarW),
                    nineKey('1', splitLabel, "'", colW),
                    nineKey('2', "ABC", "ABC", colW),
                    nineKey('3', "DEF", "DEF", colW),
                    BackspaceKey(actionW)
                ),
                listOf(
                    SpacerKey(sidebarW),
                    nineKey('4', "GHI", "GHI", colW),
                    nineKey('5', "JKL", "JKL", colW),
                    nineKey('6', "MNO", "MNO", colW),
                    nineKeyClearDef(actionW, clearLabel)
                ),
                listOf(
                    SpacerKey(sidebarW),
                    nineKey('7', "PQRS", "PQRS", colW),
                    nineKey('8', "TUV", "TUV", colW),
                    nineKey('9', "WXYZ", "WXYZ", colW),
                    nineKeyPhraseDef(actionW, phraseLabel)
                ),
                listOf(
                    LayoutSwitchKey("!?#", PickerWindow.Key.Symbol.name, percentWidth = t9Zone * 0.19f),
                    LanguageKey(t9Zone * 0.145f),
                    SpaceKey(percentWidth = t9Zone * 0.445f),
                    ReturnKey(t9Zone * 0.22f)
                )
            )

            return (0..3).map { row ->
                if (numberOnLeft) {
                    numRows[row] + listOf(SpacerKey(gapWidth)) + t9Rows[row]
                } else {
                    t9Rows[row] + listOf(SpacerKey(gapWidth)) + numRows[row]
                }
            }
        }

        private fun nineKeyLayout(context: Context, fixedSwitch: Boolean): List<List<KeyDef>> {
            val splitLabel = context.getString(R.string.nine_key_split)
            val clearLabel = context.getString(R.string.nine_key_clear)
            val phraseLabel = context.getString(R.string.nine_key_phrase)
            val clearOrResetKey = nineKeyClearDef(NINE_KEY_ACTION_WIDTH, clearLabel)
            val phraseKey = nineKeyPhraseDef(NINE_KEY_ACTION_WIDTH, phraseLabel)
            return listOf(
                listOf(
                    nineKey('1', splitLabel, "'"),
                    nineKey('2', "ABC"),
                    nineKey('3', "DEF"),
                    BackspaceKey(NINE_KEY_ACTION_WIDTH)
                ),
                listOf(
                    nineKey('4', "GHI"),
                    nineKey('5', "JKL"),
                    nineKey('6', "MNO"),
                    clearOrResetKey
                ),
                listOf(
                    nineKey('7', "PQRS"),
                    nineKey('8', "TUV"),
                    nineKey('9', "WXYZ"),
                    phraseKey
                ),
                if (fixedSwitch) fixedRow() else listOf(
                    LayoutSwitchKey("!?#", PickerWindow.Key.Symbol.name, percentWidth = 0.16f),
                    LayoutSwitchKey("?123", NumberKeyboard.Name, percentWidth = 0.16f),
                    LanguageKey(),
                    SpaceKey(),
                    ReturnKey(0.18f)
                )
            )
        }

        private fun numberRowKeys(
            split: Boolean,
            widthMode: TabletSplitWidthMode = TabletSplitWidthMode.Compact
        ): List<KeyDef> {
            val digits = listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "0")
            if (!split) {
                return digits.map { d ->
                    KeyDef(
                        KeyDef.Appearance.Text(
                            displayText = d,
                            textSize = 18f,
                            percentWidth = 0.1f,
                            variant = KeyDef.Appearance.Variant.Normal
                        ),
                        setOf(KeyDef.Behavior.Press(KeyAction.FcitxKeyAction(d))),
                        arrayOf(KeyDef.Popup.Preview(d))
                    )
                }
            }
            val gap = widthMode.splitGapPercent()
            val half = (1f - gap) / 2f
            val digitW = half / 5f
            return digits.take(5).map { d ->
                KeyDef(
                    KeyDef.Appearance.Text(displayText = d, textSize = 17f, percentWidth = digitW),
                    setOf(KeyDef.Behavior.Press(KeyAction.FcitxKeyAction(d))),
                    arrayOf(KeyDef.Popup.Preview(d))
                )
            } + listOf(SpacerKey(gap)) + digits.drop(5).map { d ->
                KeyDef(
                    KeyDef.Appearance.Text(displayText = d, textSize = 17f, percentWidth = digitW),
                    setOf(KeyDef.Behavior.Press(KeyAction.FcitxKeyAction(d))),
                    arrayOf(KeyDef.Popup.Preview(d))
                )
            }
        }

        // Use the same 0..15% switch target as NumberKeyboard and PickerLayout.
        // Apply overrides to the original slots before moving punctuation.
        private fun fixedRow(punctuation: List<KeyDef> = emptyList()) = listOf(
            LayoutSwitchKey("123", NumberKeyboard.Name, 0.15f), LanguageKey(0.10f),
            LayoutSwitchKey("!?#", PickerWindow.Key.Symbol.name, 0.105f), SpaceKey()
        ) + punctuation + ReturnKey()

        fun buildStandardLayout(
            showNumberRow: Boolean = false,
            bottomRowPreset: BottomRowLayoutPreset = BottomRowLayoutPreset.Standard,
            applyCustom: Boolean = true,
            fixedSwitch: Boolean = false
        ): List<List<KeyDef>> {
            val bottomRow = when (bottomRowPreset) {
                BottomRowLayoutPreset.Standard -> listOf(
                    LayoutSwitchKey("?123", ""),
                    CommaKey(0.1f, KeyDef.Appearance.Variant.Alternative),
                    LanguageKey(),
                    SpaceKey(),
                    SymbolKey(".", 0.1f, KeyDef.Appearance.Variant.Alternative),
                    ReturnKey()
                )
                BottomRowLayoutPreset.PunctuationRight -> listOf(
                    LayoutSwitchKey("?123", ""),
                    LanguageKey(),
                    SpaceKey(),
                    CommaKey(0.1f, KeyDef.Appearance.Variant.Alternative),
                    SymbolKey(".", 0.1f, KeyDef.Appearance.Variant.Alternative),
                    ReturnKey()
                )
                BottomRowLayoutPreset.CompactSpace -> listOf(
                    LayoutSwitchKey("?123", "", percentWidth = 0.13f),
                    LanguageKey(0.09f),
                    SpaceKey(),
                    SymbolKey(".", 0.09f, KeyDef.Appearance.Variant.Alternative),
                    ReturnKey(0.14f)
                )
            }
            val core = Layout.dropLast(1) + listOf(bottomRow)
            val rows = if (showNumberRow) listOf(numberRowKeys(split = false)) + core else core
            val rendered = if (applyCustom) CustomKeyboardLayoutManager.applyOverrides(rows, isSplit = false) else rows
            return if (fixedSwitch) withStandardSwitches(rendered, bottomRowPreset) else rendered
        }

        internal fun withStandardSwitches(
            rendered: List<List<KeyDef>>, bottomRowPreset: BottomRowLayoutPreset
        ): List<List<KeyDef>> {
            val last = rendered.last()
            val punctuation = when (bottomRowPreset) {
                BottomRowLayoutPreset.Standard -> listOf(last[1], last[4])
                BottomRowLayoutPreset.PunctuationRight -> listOf(last[3], last[4])
                BottomRowLayoutPreset.CompactSpace -> listOf(last[3])
            }
            return rendered.dropLast(1) + listOf(fixedRow(punctuation))
        }

        fun buildSplitLayout(
            commaPeriodBottom: Boolean = true,
            redundantMode: SplitMiddleRedundantMode = SplitMiddleRedundantMode.FG,
            showNumberRow: Boolean = false,
            applyCustom: Boolean = true,
            widthMode: TabletSplitWidthMode = TabletSplitWidthMode.Compact,
            fixedSwitch: Boolean = false
        ): List<List<KeyDef>> {
            val gap = widthMode.splitGapPercent()
            val half = (1f - gap) / 2f
            val key5 = half / 5f
            val key6 = half / 6f
            val row1RightWidth = if (redundantMode == SplitMiddleRedundantMode.TGB) key6 else key5
            val row1 = buildList {
                add(AlphabetKey("Q", "1", percentWidth = key5))
                add(AlphabetKey("W", "2", percentWidth = key5))
                add(AlphabetKey("E", "3", percentWidth = key5))
                add(AlphabetKey("R", "4", percentWidth = key5))
                add(AlphabetKey("T", "5", percentWidth = key5))
                add(SpacerKey(gap))
                if (redundantMode == SplitMiddleRedundantMode.TGB) {
                    add(AlphabetKey("T", "5", percentWidth = row1RightWidth))
                }
                add(AlphabetKey("Y", "6", percentWidth = row1RightWidth))
                add(AlphabetKey("U", "7", percentWidth = row1RightWidth))
                add(AlphabetKey("I", "8", percentWidth = row1RightWidth))
                add(AlphabetKey("O", "9", percentWidth = row1RightWidth))
                add(AlphabetKey("P", "0", percentWidth = row1RightWidth))
            }

            val row2 = buildList {
                add(AlphabetKey("A", "@", percentWidth = key5))
                add(AlphabetKey("S", "*", percentWidth = key5))
                add(AlphabetKey("D", "+", percentWidth = key5))
                add(AlphabetKey("F", "-", percentWidth = key5))
                add(AlphabetKey("G", "=", percentWidth = key5))
                add(SpacerKey(gap))
                when (redundantMode) {
                    SplitMiddleRedundantMode.Off -> {
                        val w = half * 0.2125f
                        add(AlphabetKey("H", "/", percentWidth = w))
                        add(AlphabetKey("J", "#", percentWidth = w))
                        add(AlphabetKey("K", "(", percentWidth = w))
                        add(AlphabetKey("L", ")", percentWidth = w))
                        add(SpacerKey(half * 0.15f))
                    }
                    SplitMiddleRedundantMode.G, SplitMiddleRedundantMode.TGB -> {
                        add(AlphabetKey("G", "=", percentWidth = key5))
                        add(AlphabetKey("H", "/", percentWidth = key5))
                        add(AlphabetKey("J", "#", percentWidth = key5))
                        add(AlphabetKey("K", "(", percentWidth = key5))
                        add(AlphabetKey("L", ")", percentWidth = key5))
                    }
                    SplitMiddleRedundantMode.FG -> {
                        add(AlphabetKey("F", "-", percentWidth = key6))
                        add(AlphabetKey("G", "=", percentWidth = key6))
                        add(AlphabetKey("H", "/", percentWidth = key6))
                        add(AlphabetKey("J", "#", percentWidth = key6))
                        add(AlphabetKey("K", "(", percentWidth = key6))
                        add(AlphabetKey("L", ")", percentWidth = key6))
                    }
                }
            }

            val row3 = buildList {
                val leftLetterW = half * 0.155f
                add(CapsKey(half * 0.225f))
                add(AlphabetKey("Z", "'", percentWidth = leftLetterW))
                add(AlphabetKey("X", ":", percentWidth = leftLetterW))
                add(AlphabetKey("C", "\"", percentWidth = leftLetterW))
                add(AlphabetKey("V", "?", percentWidth = leftLetterW))
                add(AlphabetKey("B", "!", percentWidth = leftLetterW))
                add(SpacerKey(gap))
                if (commaPeriodBottom) {
                    if (redundantMode == SplitMiddleRedundantMode.TGB) {
                        val w = half * 0.2375f
                        add(AlphabetKey("B", "!", percentWidth = w))
                        add(AlphabetKey("N", "~", percentWidth = w))
                        add(AlphabetKey("M", "\\", percentWidth = w))
                        add(BackspaceKey(half * 0.2875f))
                    } else {
                        val w = half * 0.325f
                        add(AlphabetKey("N", "~", percentWidth = w))
                        add(AlphabetKey("M", "\\", percentWidth = w))
                        add(BackspaceKey(half * 0.35f))
                    }
                } else {
                    if (redundantMode == SplitMiddleRedundantMode.TGB) {
                        val w = half * 0.1625f
                        val pw = half * 0.1375f
                        add(AlphabetKey("B", "!", percentWidth = w))
                        add(AlphabetKey("N", "~", percentWidth = w))
                        add(AlphabetKey("M", "\\", percentWidth = w))
                        add(CommaKey(pw, KeyDef.Appearance.Variant.Alternative))
                        add(SymbolKey(".", pw, KeyDef.Appearance.Variant.Alternative))
                        add(BackspaceKey(half * 0.2375f))
                    } else {
                        val w = half * 0.20f
                        val pw = half * 0.175f
                        add(AlphabetKey("N", "~", percentWidth = w))
                        add(AlphabetKey("M", "\\", percentWidth = w))
                        add(CommaKey(pw, KeyDef.Appearance.Variant.Alternative))
                        add(SymbolKey(".", pw, KeyDef.Appearance.Variant.Alternative))
                        add(BackspaceKey(half * 0.25f))
                    }
                }
            }

            val row4 = if (commaPeriodBottom) {
                listOf(
                    LayoutSwitchKey("?123", "", percentWidth = half * 0.225f),
                    LanguageKey(half * 0.175f),
                    CommaKey(half * 0.175f, KeyDef.Appearance.Variant.Alternative),
                    SpaceKey(percentWidth = half * 0.425f),
                    SpacerKey(gap),
                    SpaceKey(percentWidth = half * 0.475f, viewId = R.id.button_space_right),
                    SymbolKey(".", half * 0.175f, KeyDef.Appearance.Variant.Alternative),
                    ReturnKey(half * 0.35f)
                )
            } else {
                listOf(
                    LayoutSwitchKey("?123", "", percentWidth = half * 0.275f),
                    LanguageKey(half * 0.20f),
                    SpaceKey(percentWidth = half * 0.525f),
                    SpacerKey(gap),
                    SpaceKey(percentWidth = half * 0.60f, viewId = R.id.button_space_right),
                    ReturnKey(half * 0.40f)
                )
            }

            val core = listOf(row1, row2, row3, row4)
            val rows = if (showNumberRow) listOf(numberRowKeys(split = true, widthMode = widthMode)) + core else core
            val rendered = if (applyCustom) CustomKeyboardLayoutManager.applyOverrides(rows, isSplit = true) else rows
            return if (fixedSwitch) withSplitSwitches(rendered, commaPeriodBottom, widthMode) else rendered
        }

        internal fun withSplitSwitches(
            rendered: List<List<KeyDef>>, commaPeriodBottom: Boolean, widthMode: TabletSplitWidthMode
        ): List<List<KeyDef>> {
            val gap = widthMode.splitGapPercent()
            val half = (1f - gap) / 2f
            val last = rendered.last()
            val rightPunctuation = if (commaPeriodBottom) listOf(last[2], last[6]) else emptyList()
            val fixed = listOf(
                LayoutSwitchKey("123", NumberKeyboard.Name, 0.15f), LanguageKey(0.10f),
                SpaceKey(percentWidth = half - 0.25f), SpacerKey(gap),
                SpaceKey(percentWidth = half * (if (commaPeriodBottom) 0.18f else 0.42f), viewId = R.id.button_space_right),
                LayoutSwitchKey("!?#", PickerWindow.Key.Symbol.name, half * 0.23f)
            ) + rightPunctuation + ReturnKey(half * (if (commaPeriodBottom) 0.24f else 0.35f))
            return rendered.dropLast(1) + listOf(fixed)
        }

        val Layout: List<List<KeyDef>> = listOf(
            listOf(
                AlphabetKey("Q", "1"),
                AlphabetKey("W", "2"),
                AlphabetKey("E", "3"),
                AlphabetKey("R", "4"),
                AlphabetKey("T", "5"),
                AlphabetKey("Y", "6"),
                AlphabetKey("U", "7"),
                AlphabetKey("I", "8"),
                AlphabetKey("O", "9"),
                AlphabetKey("P", "0")
            ),
            listOf(
                AlphabetKey("A", "@"),
                AlphabetKey("S", "*"),
                AlphabetKey("D", "+"),
                AlphabetKey("F", "-"),
                AlphabetKey("G", "="),
                AlphabetKey("H", "/"),
                AlphabetKey("J", "#"),
                AlphabetKey("K", "("),
                AlphabetKey("L", ")")
            ),
            listOf(
                CapsKey(),
                AlphabetKey("Z", "'"),
                AlphabetKey("X", ":"),
                AlphabetKey("C", "\""),
                AlphabetKey("V", "?"),
                AlphabetKey("B", "!"),
                AlphabetKey("N", "~"),
                AlphabetKey("M", "\\"),
                BackspaceKey()
            ),
            listOf(
                LayoutSwitchKey("?123", ""),
                CommaKey(0.1f, KeyDef.Appearance.Variant.Alternative),
                LanguageKey(),
                SpaceKey(),
                SymbolKey(".", 0.1f, KeyDef.Appearance.Variant.Alternative),
                ReturnKey()
            )
        )

        val SplitLayout: List<List<KeyDef>> = listOf(
            listOf(
                AlphabetKey("Q", "1", percentWidth = 0.08f),
                AlphabetKey("W", "2", percentWidth = 0.08f),
                AlphabetKey("E", "3", percentWidth = 0.08f),
                AlphabetKey("R", "4", percentWidth = 0.08f),
                AlphabetKey("T", "5", percentWidth = 0.08f),
                SpacerKey(SPLIT_GAP_WIDTH),
                AlphabetKey("Y", "6", percentWidth = 0.08f),
                AlphabetKey("U", "7", percentWidth = 0.08f),
                AlphabetKey("I", "8", percentWidth = 0.08f),
                AlphabetKey("O", "9", percentWidth = 0.08f),
                AlphabetKey("P", "0", percentWidth = 0.08f)
            ),
            listOf(
                AlphabetKey("A", "@", percentWidth = 0.08f),
                AlphabetKey("S", "*", percentWidth = 0.08f),
                AlphabetKey("D", "+", percentWidth = 0.08f),
                AlphabetKey("F", "-", percentWidth = 0.08f),
                AlphabetKey("G", "=", percentWidth = 0.08f),
                SpacerKey(SPLIT_GAP_WIDTH),
                AlphabetKey("H", "/", percentWidth = 0.085f),
                AlphabetKey("J", "#", percentWidth = 0.085f),
                AlphabetKey("K", "(", percentWidth = 0.085f),
                AlphabetKey("L", ")", percentWidth = 0.085f),
                SpacerKey(0.06f)
            ),
            listOf(
                CapsKey(0.09f),
                AlphabetKey("Z", "'", percentWidth = 0.062f),
                AlphabetKey("X", ":", percentWidth = 0.062f),
                AlphabetKey("C", "\"", percentWidth = 0.062f),
                AlphabetKey("V", "?", percentWidth = 0.062f),
                AlphabetKey("B", "!", percentWidth = 0.062f),
                SpacerKey(SPLIT_GAP_WIDTH),
                AlphabetKey("N", "~", percentWidth = 0.08f),
                AlphabetKey("M", "\\", percentWidth = 0.08f),
                CommaKey(0.07f, KeyDef.Appearance.Variant.Alternative),
                SymbolKey(".", 0.07f, KeyDef.Appearance.Variant.Alternative),
                BackspaceKey(0.10f)
            ),
            listOf(
                LayoutSwitchKey("?123", "", percentWidth = 0.11f),
                LanguageKey(0.08f),
                SpaceKey(percentWidth = 0.21f),
                SpacerKey(SPLIT_GAP_WIDTH),
                SpaceKey(percentWidth = 0.24f, viewId = R.id.button_space_right),
                ReturnKey(0.16f)
            )
        )
    }

    val caps: ImageKeyView? by lazy { findViewById(R.id.button_caps) }
    val backspace: ImageKeyView by lazy { findViewById(R.id.button_backspace) }
    val quickphrase: ImageKeyView by lazy { findViewById(R.id.button_quickphrase) }
    val lang: ImageKeyView by lazy { findViewById(R.id.button_lang) }
    val space: TextKeyView by lazy { findViewById(R.id.button_space) }
    val rightSpace: TextKeyView? by lazy { findViewById(R.id.button_space_right) }
    val `return`: ImageKeyView by lazy { findViewById(R.id.button_return) }
    private val nineKeyClearButton: TextKeyView? by lazy { findViewById(R.id.button_nine_key_clear) }
    private var nineKeyHasComposing = false

    private val showLangSwitchKey = AppPrefs.getInstance().keyboard.showLangSwitchKey

    @Keep
    private val showLangSwitchKeyListener = ManagedPreference.OnChangeListener<Boolean> { _, v ->
        updateLangSwitchKey(v)
    }

    private val keepLettersUppercase by AppPrefs.getInstance().keyboard.keepLettersUppercase

    init {
        lang.contentDescription = context.getString(R.string.keyboard_switch_title)
        updateLangSwitchKey(showLangSwitchKey.getValue())
        showLangSwitchKey.registerOnChangeListener(showLangSwitchKeyListener)
        nineKeySidebar?.apply {
            onPunctuationClick = { symbol -> onAction(KeyAction.CommitAction(symbol)) }
            onSyllableSelect = { syllable -> onAction(KeyAction.NineKeyLockSyllableAction(syllable)) }
            onUnlockLastSyllable = { onAction(KeyAction.NineKeyUnlockSyllableAction) }
            onEnglishWordSelect = { word -> onAction(KeyAction.NineKeyCommitEnglishAction(word)) }
        }
    }

    fun updateDoubleState(c: DoubleComposition?) {
        if (c == null) return updateNineKeyState("")
        nineKeySidebar?.renderDouble(c)
        nineKeyHasComposing = true
        nineKeyClearButton?.let {
            it.mainText.setText(R.string.nine_key_reset)
            it.contentDescription = context.getString(R.string.t9_double_clear)
        }
    }

    fun updateNineKeyState(preeditText: String) {
        if (languageLayout != LanguageLayout.NineKeyPinyin) return
        val state = T9PinyinCatalog.parseNineKeyPreedit(preeditText)
        nineKeySidebar?.renderState(state)
        if (nineKeyHasComposing != state.hasComposing) {
            nineKeyHasComposing = state.hasComposing
            nineKeyClearButton?.let { btn ->
                val label = context.getString(
                    if (state.hasComposing) R.string.nine_key_reset else R.string.nine_key_clear
                )
                btn.mainText.text = label
                btn.contentDescription = label
                ScriptTypeface.apply(btn.mainText, label)
            }
        }
    }

    private val textKeys: List<TextKeyView> by lazy {
        allViews.filterIsInstance(TextKeyView::class.java).toList()
    }

    private var capsState: CapsState = CapsState.None

    private fun transformAlphabet(c: String): String {
        return when (capsState) {
            CapsState.None -> c.lowercase()
            else -> c.uppercase()
        }
    }

    private var punctuationMapping: Map<String, String> = mapOf()
    private fun transformPunctuation(p: String) = punctuationMapping.getOrDefault(p, p)

    override fun onAction(action: KeyAction, source: KeyActionListener.Source) {
        if (languageLayout.isScript && action is KeyAction.FcitxKeyAction) {
            val shifted = capsState != CapsState.None
            val raw = if (source == KeyActionListener.Source.Keyboard)
                languageLayout.key(action.act, shifted) else action.act
            val needsShift = if (source == KeyActionListener.Source.Keyboard) shifted
                else raw.length == 1 && raw[0].isUpperCase()
            val mapped = action.copy(act = raw,
                states = if (needsShift) KeyStates(KeyState.Virtual, KeyState.Shift) else KeyStates.Virtual)
            if (capsState == CapsState.Once) switchCapsState()
            val symbol = languageLayout.symbols[raw]
            super.onAction(if (symbol != null) KeyAction.SymAction(KeySym(symbol), KeyStates.Virtual) else mapped, source)
            return
        }
        var transformed = action
        when (action) {
            is KeyAction.FcitxKeyAction -> when (source) {
                KeyActionListener.Source.Keyboard -> {
                    when (capsState) {
                        CapsState.None -> {
                            transformed = action.copy(act = action.act.lowercase())
                        }
                        CapsState.Once -> {
                            transformed = action.copy(
                                act = action.act.uppercase(),
                                states = KeyStates(KeyState.Virtual, KeyState.Shift)
                            )
                            switchCapsState()
                        }
                        CapsState.Lock -> {
                            transformed = action.copy(
                                act = action.act.uppercase(),
                                states = KeyStates(KeyState.Virtual, KeyState.CapsLock)
                            )
                        }
                    }
                }
                KeyActionListener.Source.Popup -> {
                    if (capsState == CapsState.Once) {
                        switchCapsState()
                    }
                }
            }
            is KeyAction.CapsAction -> switchCapsState(action.lock)
            is KeyAction.ClearInputFieldAction -> {
                if (languageLayout == LanguageLayout.NineKeyPinyin && nineKeyHasComposing) {
                    transformed = KeyAction.ClearComposingAction
                }
            }
            else -> {}
        }
        super.onAction(transformed, source)
    }

    private var nineKeyFontsReady = false

    override fun onDetach() {
        super.onDetach()
        // A detached nine-key layout may contain tentative syllables or user text.
        if (languageLayout == LanguageLayout.NineKeyPinyin) {
            updateNineKeyState("")
            nineKeySidebar?.scrollTo(0, 0)
        }
    }

    private var attachedWithUppercase: Boolean? = null

    override fun onAttach() {
        // A paired Latin layout keeps its key faces. Rebind when Shift, an
        // uppercase preference or a language-specific script requires it.
        val uppercase = keepLettersUppercase
        if (attachedWithUppercase != uppercase || capsState != CapsState.None || languageLayout.isScript) {
            capsState = CapsState.None
            updateCapsButtonIcon()
            updateAlphabetKeys()
            attachedWithUppercase = uppercase
        }
        if (languageLayout == LanguageLayout.NineKeyPinyin) {
            if (!nineKeyFontsReady) {
                textKeys.forEach { ScriptTypeface.apply(it.mainText, it.mainText.text) }
                nineKeyFontsReady = true
            }
            updateNineKeyState("")
        }
    }

    private var lastReturnDrawable = 0

    override fun onReturnDrawableUpdate(returnDrawable: Int) {
        if (lastReturnDrawable == returnDrawable) return
        `return`.img.imageResource = returnDrawable
        lastReturnDrawable = returnDrawable
    }

    override fun onPunctuationUpdate(mapping: Map<String, String>) {
        if (punctuationMapping == mapping) return
        punctuationMapping = mapping
        updatePunctuationKeys()
    }

    override fun onInputMethodUpdate(ime: InputMethodEntry) {
        val label = buildString {
            append(ime.displayName)
            ime.subMode.run { label.ifEmpty { name.ifEmpty { null } } }?.let { append(" ($it)") }
        }
        space.mainText.text = label
        rightSpace?.mainText?.text = " "
        if (capsState != CapsState.None) {
            switchCapsState()
        }
    }

    private fun transformPopupPreview(c: String): String {
        if (languageLayout.isScript) return languageLayout.label(c, capsState != CapsState.None)
        if (c.length != 1) return c
        if (c[0].isLetter()) return transformAlphabet(c)
        return transformPunctuation(c)
    }

    override fun onPopupAction(action: PopupAction) {
        val newAction = when (action) {
            is PopupAction.PreviewAction -> action.copy(content = transformPopupPreview(action.content))
            is PopupAction.PreviewUpdateAction -> action.copy(content = transformPopupPreview(action.content))
            is PopupAction.ShowKeyboardAction -> {
                when (action.keyboard) {
                    is KeyDef.Popup.Keyboard.Preset -> {
                        val label = action.keyboard.label
                        if (languageLayout.isScript && languageLayout.rows.any { label.lowercase() in it }) {
                            val keys = listOf(languageLayout.key(label, false), languageLayout.key(label, true)).distinct()
                            action.copy(keyboard = KeyDef.Popup.Keyboard.Labeled(keys.toTypedArray(),
                                keys.map { languageLayout.labels[it] ?: it }.toTypedArray()))
                        } else if (label.length == 1 && label[0].isLetter())
                            action.copy(
                                keyboard = action.keyboard.copy(label = transformAlphabet(label))
                            )
                        else action
                    }
                    is KeyDef.Popup.Keyboard.Explicit -> action
                    is KeyDef.Popup.Keyboard.Labeled -> action
                }
            }
            else -> action
        }
        super.onPopupAction(newAction)
    }

    private fun switchCapsState(lock: Boolean = false) {
        capsState =
            if (lock) {
                when (capsState) {
                    CapsState.Lock -> CapsState.None
                    else -> CapsState.Lock
                }
            } else {
                when (capsState) {
                    CapsState.None -> CapsState.Once
                    else -> CapsState.None
                }
            }
        updateCapsButtonIcon()
        updateAlphabetKeys()
    }

    private fun updateCapsButtonIcon() {
        caps?.img?.apply {
            imageResource = when (capsState) {
                CapsState.None -> R.drawable.ic_capslock_none
                CapsState.Once -> R.drawable.ic_capslock_once
                CapsState.Lock -> R.drawable.ic_capslock_lock
            }
        }
    }

    private fun updateLangSwitchKey(visible: Boolean) {
        lang.visibility = if (visible) View.VISIBLE else View.GONE
        val targetWidth = when {
            layoutConfig.isNineKeyDual -> {
                val t9Zone = dualNineKeyT9Zone(layoutConfig.splitWidthMode)
                if (visible) t9Zone * 0.445f else t9Zone * (0.445f + 0.145f)
            }
            splitLayout && layoutConfig.fixedSwitch -> {
                val half = (1f - layoutConfig.splitWidthMode.splitGapPercent()) / 2f
                half - if (visible) 0.25f else 0.15f
            }
            splitLayout -> {
                val half = (1f - layoutConfig.splitWidthMode.splitGapPercent()) / 2f
                val (baseSpace, langWidth) = when {
                    languageLayout.isScript && languageLayout.rows.size != 3 -> half * 0.325f to half * 0.20f
                    layoutConfig.splitCommaPeriodBottom -> half * 0.425f to half * 0.175f
                    else -> half * 0.525f to half * 0.20f
                }
                if (visible) baseSpace else baseSpace + langWidth
            }
            else -> null
        }
        if (targetWidth != null) {
            (space.layoutParams as? androidx.constraintlayout.widget.ConstraintLayout.LayoutParams)?.let { lp ->
                if (lp.matchConstraintPercentWidth != targetWidth) {
                    lp.matchConstraintPercentWidth = targetWidth
                    space.layoutParams = lp
                }
            }
        }
    }

    private fun updateAlphabetKeys() {
        textKeys.forEach {
            if (it.def !is KeyDef.Appearance.AltText) return@forEach
            if (languageLayout.isScript) {
                it.mainText.text = languageLayout.label(it.def.displayText, capsState != CapsState.None)
                ScriptTypeface.apply(it.mainText, it.mainText.text)
                it.contentDescription = it.mainText.text
                return@forEach
            }
            it.mainText.text = it.def.displayText.let { str ->
                if (str.length != 1 || !str[0].isLetter()) return@forEach
                if (keepLettersUppercase) str.uppercase() else transformAlphabet(str)
            }
        }
    }

    private fun updatePunctuationKeys() {
        if (languageLayout == LanguageLayout.NineKeyPinyin) return
        textKeys.forEach {
            if (it is NineKeyView ||
                it.id == R.id.button_nine_key_clear ||
                it.id == R.id.button_nine_key_phrase
            ) {
                return@forEach
            }
            if (it is AltTextKeyView) {
                it.def as KeyDef.Appearance.AltText
                it.altText.text = transformPunctuation(it.def.altText)
                if (it.def.bottomAltText.isNotEmpty()) {
                    it.bottomAltText.text = transformPunctuation(it.def.bottomAltText)
                }
            } else {
                it.def as KeyDef.Appearance.Text
                it.mainText.text = it.def.displayText.let { str ->
                    if (str.isEmpty() || str[0].run { isLetter() || isWhitespace() }) return@forEach
                    transformPunctuation(str)
                }
            }
        }
    }

}
