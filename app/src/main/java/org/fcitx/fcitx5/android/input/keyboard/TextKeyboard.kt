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
        layoutConfig.isNineKeyDual -> NINE_KEY_DUAL_SIDEBAR_WIDTH
        else -> NINE_KEY_SIDEBAR_WIDTH
    },
    leftSidebarRowCount = if (nineKeySidebar != null) 3 else 0,
    leftSidebarOffsetPercent = when {
        nineKeySidebar == null -> 0f
        layoutConfig.nineKeyDualMode == TabletNineKeyMode.LeftNumberRightT9 -> NINE_KEY_DUAL_LEFT_NUM_WIDTH + NINE_KEY_DUAL_GAP_WIDTH
        else -> 0f
    },
    leftSidebarOverlay = nineKeySidebar != null && layoutConfig.isNineKeyDual
) {

    data class TextLayoutConfig(
        val splitLayout: Boolean = false,
        val nineKeyDualMode: TabletNineKeyMode = TabletNineKeyMode.Centered,
        val splitCommaPeriodBottom: Boolean = true,
        val splitMiddleRedundant: SplitMiddleRedundantMode = SplitMiddleRedundantMode.FG,
        val showNumberRow: Boolean = false,
        val bottomRowPreset: BottomRowLayoutPreset = BottomRowLayoutPreset.Standard,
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

        // Tablet dual-zone 9-key geometry (sums exactly to 1.00f)
        private const val NINE_KEY_DUAL_NUM_COL_WIDTH = 0.085f
        private const val NINE_KEY_DUAL_LEFT_NUM_WIDTH = NINE_KEY_DUAL_NUM_COL_WIDTH * 4f // 0.34f
        private const val NINE_KEY_DUAL_GAP_WIDTH = 0.02f
        private const val NINE_KEY_DUAL_SIDEBAR_WIDTH = 0.12f
        private const val NINE_KEY_DUAL_COL_WIDTH = 0.13f
        private const val NINE_KEY_DUAL_ACTION_WIDTH = 0.13f

        private const val SPLIT_GAP_WIDTH = 0.20f

        fun currentLayoutConfig(
            splitLayout: Boolean,
            nineKeyDualMode: TabletNineKeyMode,
            customLayoutRevision: Long = CustomKeyboardLayoutManager.getProfile().revision
        ): TextLayoutConfig {
            val prefs = AppPrefs.getInstance().keyboard
            return TextLayoutConfig(
                splitLayout = splitLayout,
                nineKeyDualMode = nineKeyDualMode,
                splitCommaPeriodBottom = prefs.splitCommaPeriodBottom.getValue(),
                splitMiddleRedundant = prefs.splitMiddleRedundantKeys.getValue(),
                showNumberRow = prefs.showNumberRowOnTextKeyboard.getValue(),
                bottomRowPreset = prefs.bottomRowLayoutPreset.getValue(),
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
                    nineKeyDualLayout(context, numberOnLeft = config.nineKeyDualMode == TabletNineKeyMode.LeftNumberRightT9)
                } else {
                    nineKeyLayout(context)
                }
            }
            if (!profile.isScript || profile.rows.size == 3) {
                return if (config.splitLayout) {
                    buildSplitLayout(
                        commaPeriodBottom = config.splitCommaPeriodBottom,
                        redundantMode = config.splitMiddleRedundant,
                        showNumberRow = config.showNumberRow
                    )
                } else {
                    buildStandardLayout(
                        showNumberRow = config.showNumberRow,
                        bottomRowPreset = config.bottomRowPreset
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
                return rows + listOf(listOf(CapsKey(), LayoutSwitchKey("?123", percentWidth = 0.15f),
                    LanguageKey(), SpaceKey(), BackspaceKey(), ReturnKey()))
            }
            val splitRows = profile.rows.map { row ->
                val leftCount = (row.length + 1) / 2
                val rightCount = row.length - leftCount
                val halfWidth = (1f - SPLIT_GAP_WIDTH) / 2f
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
                    add(SpacerKey(SPLIT_GAP_WIDTH))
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
            return splitRows + listOf(
                listOf(
                    CapsKey(0.09f),
                    LayoutSwitchKey("?123", percentWidth = 0.10f),
                    LanguageKey(0.08f),
                    SpaceKey(percentWidth = 0.13f),
                    SpacerKey(SPLIT_GAP_WIDTH),
                    SpaceKey(percentWidth = 0.16f, viewId = R.id.button_space_right),
                    BackspaceKey(0.11f),
                    ReturnKey(0.13f)
                )
            )
        }

        private fun directCommitNumKey(
            label: String,
            commitText: String = label,
            percentWidth: Float = NINE_KEY_DUAL_NUM_COL_WIDTH,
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
         * + complete 9-key pinyin keypad with dynamic syllable sidebar on the other side.
         */
        fun nineKeyDualLayout(context: Context, numberOnLeft: Boolean): List<List<KeyDef>> {
            val splitLabel = context.getString(R.string.nine_key_split)
            val clearLabel = context.getString(R.string.nine_key_clear)
            val phraseLabel = context.getString(R.string.nine_key_phrase)

            val numRows = listOf(
                listOf(
                    directCommitNumKey("1"),
                    directCommitNumKey("2"),
                    directCommitNumKey("3"),
                    directCommitNumKey("+", variant = KeyDef.Appearance.Variant.Alternative)
                ),
                listOf(
                    directCommitNumKey("4"),
                    directCommitNumKey("5"),
                    directCommitNumKey("6"),
                    directCommitNumKey("-", variant = KeyDef.Appearance.Variant.Alternative)
                ),
                listOf(
                    directCommitNumKey("7"),
                    directCommitNumKey("8"),
                    directCommitNumKey("9"),
                    directCommitNumKey("×", "*", variant = KeyDef.Appearance.Variant.Alternative)
                ),
                listOf(
                    directCommitNumKey(".", variant = KeyDef.Appearance.Variant.Alternative),
                    directCommitNumKey("0"),
                    directCommitNumKey("=", variant = KeyDef.Appearance.Variant.Alternative),
                    directCommitNumKey("/", variant = KeyDef.Appearance.Variant.Alternative)
                )
            )

            val t9Rows = listOf(
                listOf(
                    SpacerKey(NINE_KEY_DUAL_SIDEBAR_WIDTH),
                    nineKey('1', splitLabel, "'", NINE_KEY_DUAL_COL_WIDTH),
                    nineKey('2', "ABC", "ABC", NINE_KEY_DUAL_COL_WIDTH),
                    nineKey('3', "DEF", "DEF", NINE_KEY_DUAL_COL_WIDTH),
                    BackspaceKey(NINE_KEY_DUAL_ACTION_WIDTH)
                ),
                listOf(
                    SpacerKey(NINE_KEY_DUAL_SIDEBAR_WIDTH),
                    nineKey('4', "GHI", "GHI", NINE_KEY_DUAL_COL_WIDTH),
                    nineKey('5', "JKL", "JKL", NINE_KEY_DUAL_COL_WIDTH),
                    nineKey('6', "MNO", "MNO", NINE_KEY_DUAL_COL_WIDTH),
                    nineKeyClearDef(NINE_KEY_DUAL_ACTION_WIDTH, clearLabel)
                ),
                listOf(
                    SpacerKey(NINE_KEY_DUAL_SIDEBAR_WIDTH),
                    nineKey('7', "PQRS", "PQRS", NINE_KEY_DUAL_COL_WIDTH),
                    nineKey('8', "TUV", "TUV", NINE_KEY_DUAL_COL_WIDTH),
                    nineKey('9', "WXYZ", "WXYZ", NINE_KEY_DUAL_COL_WIDTH),
                    nineKeyPhraseDef(NINE_KEY_DUAL_ACTION_WIDTH, phraseLabel)
                ),
                listOf(
                    LayoutSwitchKey("!?#", PickerWindow.Key.Symbol.name, percentWidth = 0.12f),
                    LanguageKey(0.09f),
                    SpaceKey(percentWidth = 0.29f),
                    ReturnKey(0.14f)
                )
            )

            return (0..3).map { row ->
                if (numberOnLeft) {
                    numRows[row] + listOf(SpacerKey(NINE_KEY_DUAL_GAP_WIDTH)) + t9Rows[row]
                } else {
                    t9Rows[row] + listOf(SpacerKey(NINE_KEY_DUAL_GAP_WIDTH)) + numRows[row]
                }
            }
        }

        private fun nineKeyLayout(context: Context): List<List<KeyDef>> {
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
                listOf(
                    LayoutSwitchKey("!?#", PickerWindow.Key.Symbol.name, percentWidth = 0.16f),
                    LayoutSwitchKey("?123", NumberKeyboard.Name, percentWidth = 0.16f),
                    LanguageKey(),
                    SpaceKey(),
                    ReturnKey(0.18f)
                )
            )
        }

        private fun numberRowKeys(split: Boolean): List<KeyDef> {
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
            return digits.take(5).map { d ->
                KeyDef(
                    KeyDef.Appearance.Text(displayText = d, textSize = 17f, percentWidth = 0.08f),
                    setOf(KeyDef.Behavior.Press(KeyAction.FcitxKeyAction(d))),
                    arrayOf(KeyDef.Popup.Preview(d))
                )
            } + listOf(SpacerKey(SPLIT_GAP_WIDTH)) + digits.drop(5).map { d ->
                KeyDef(
                    KeyDef.Appearance.Text(displayText = d, textSize = 17f, percentWidth = 0.08f),
                    setOf(KeyDef.Behavior.Press(KeyAction.FcitxKeyAction(d))),
                    arrayOf(KeyDef.Popup.Preview(d))
                )
            }
        }

        fun buildStandardLayout(
            showNumberRow: Boolean = false,
            bottomRowPreset: BottomRowLayoutPreset = BottomRowLayoutPreset.Standard,
            applyCustom: Boolean = true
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
            return if (applyCustom) CustomKeyboardLayoutManager.applyOverrides(rows, isSplit = false) else rows
        }

        fun buildSplitLayout(
            commaPeriodBottom: Boolean = true,
            redundantMode: SplitMiddleRedundantMode = SplitMiddleRedundantMode.FG,
            showNumberRow: Boolean = false,
            applyCustom: Boolean = true
        ): List<List<KeyDef>> {
            val row1RightWidth = if (redundantMode == SplitMiddleRedundantMode.TGB) 0.40f / 6f else 0.08f
            val row1 = buildList {
                add(AlphabetKey("Q", "1", percentWidth = 0.08f))
                add(AlphabetKey("W", "2", percentWidth = 0.08f))
                add(AlphabetKey("E", "3", percentWidth = 0.08f))
                add(AlphabetKey("R", "4", percentWidth = 0.08f))
                add(AlphabetKey("T", "5", percentWidth = 0.08f))
                add(SpacerKey(SPLIT_GAP_WIDTH))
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
                add(AlphabetKey("A", "@", percentWidth = 0.08f))
                add(AlphabetKey("S", "*", percentWidth = 0.08f))
                add(AlphabetKey("D", "+", percentWidth = 0.08f))
                add(AlphabetKey("F", "-", percentWidth = 0.08f))
                add(AlphabetKey("G", "=", percentWidth = 0.08f))
                add(SpacerKey(SPLIT_GAP_WIDTH))
                when (redundantMode) {
                    SplitMiddleRedundantMode.Off -> {
                        add(AlphabetKey("H", "/", percentWidth = 0.085f))
                        add(AlphabetKey("J", "#", percentWidth = 0.085f))
                        add(AlphabetKey("K", "(", percentWidth = 0.085f))
                        add(AlphabetKey("L", ")", percentWidth = 0.085f))
                        add(SpacerKey(0.06f))
                    }
                    SplitMiddleRedundantMode.G, SplitMiddleRedundantMode.TGB -> {
                        add(AlphabetKey("G", "=", percentWidth = 0.08f))
                        add(AlphabetKey("H", "/", percentWidth = 0.08f))
                        add(AlphabetKey("J", "#", percentWidth = 0.08f))
                        add(AlphabetKey("K", "(", percentWidth = 0.08f))
                        add(AlphabetKey("L", ")", percentWidth = 0.08f))
                    }
                    SplitMiddleRedundantMode.FG -> {
                        val w = 0.40f / 6f
                        add(AlphabetKey("F", "-", percentWidth = w))
                        add(AlphabetKey("G", "=", percentWidth = w))
                        add(AlphabetKey("H", "/", percentWidth = w))
                        add(AlphabetKey("J", "#", percentWidth = w))
                        add(AlphabetKey("K", "(", percentWidth = w))
                        add(AlphabetKey("L", ")", percentWidth = w))
                    }
                }
            }

            val row3 = buildList {
                add(CapsKey(0.09f))
                add(AlphabetKey("Z", "'", percentWidth = 0.062f))
                add(AlphabetKey("X", ":", percentWidth = 0.062f))
                add(AlphabetKey("C", "\"", percentWidth = 0.062f))
                add(AlphabetKey("V", "?", percentWidth = 0.062f))
                add(AlphabetKey("B", "!", percentWidth = 0.062f))
                add(SpacerKey(SPLIT_GAP_WIDTH))
                if (commaPeriodBottom) {
                    if (redundantMode == SplitMiddleRedundantMode.TGB) {
                        add(AlphabetKey("B", "!", percentWidth = 0.095f))
                        add(AlphabetKey("N", "~", percentWidth = 0.095f))
                        add(AlphabetKey("M", "\\", percentWidth = 0.095f))
                        add(BackspaceKey(0.115f))
                    } else {
                        add(AlphabetKey("N", "~", percentWidth = 0.13f))
                        add(AlphabetKey("M", "\\", percentWidth = 0.13f))
                        add(BackspaceKey(0.14f))
                    }
                } else {
                    if (redundantMode == SplitMiddleRedundantMode.TGB) {
                        add(AlphabetKey("B", "!", percentWidth = 0.065f))
                        add(AlphabetKey("N", "~", percentWidth = 0.065f))
                        add(AlphabetKey("M", "\\", percentWidth = 0.065f))
                        add(CommaKey(0.055f, KeyDef.Appearance.Variant.Alternative))
                        add(SymbolKey(".", 0.055f, KeyDef.Appearance.Variant.Alternative))
                        add(BackspaceKey(0.095f))
                    } else {
                        add(AlphabetKey("N", "~", percentWidth = 0.08f))
                        add(AlphabetKey("M", "\\", percentWidth = 0.08f))
                        add(CommaKey(0.07f, KeyDef.Appearance.Variant.Alternative))
                        add(SymbolKey(".", 0.07f, KeyDef.Appearance.Variant.Alternative))
                        add(BackspaceKey(0.10f))
                    }
                }
            }

            val row4 = if (commaPeriodBottom) {
                listOf(
                    LayoutSwitchKey("?123", "", percentWidth = 0.09f),
                    LanguageKey(0.07f),
                    CommaKey(0.07f, KeyDef.Appearance.Variant.Alternative),
                    SpaceKey(percentWidth = 0.17f),
                    SpacerKey(SPLIT_GAP_WIDTH),
                    SpaceKey(percentWidth = 0.19f, viewId = R.id.button_space_right),
                    SymbolKey(".", 0.07f, KeyDef.Appearance.Variant.Alternative),
                    ReturnKey(0.14f)
                )
            } else {
                listOf(
                    LayoutSwitchKey("?123", "", percentWidth = 0.11f),
                    LanguageKey(0.08f),
                    SpaceKey(percentWidth = 0.21f),
                    SpacerKey(SPLIT_GAP_WIDTH),
                    SpaceKey(percentWidth = 0.24f, viewId = R.id.button_space_right),
                    ReturnKey(0.16f)
                )
            }

            val core = listOf(row1, row2, row3, row4)
            val rows = if (showNumberRow) listOf(numberRowKeys(split = true)) + core else core
            return if (applyCustom) CustomKeyboardLayoutManager.applyOverrides(rows, isSplit = true) else rows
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
        updateLangSwitchKey(showLangSwitchKey.getValue())
        showLangSwitchKey.registerOnChangeListener(showLangSwitchKeyListener)
        nineKeySidebar?.apply {
            onPunctuationClick = { symbol -> onAction(KeyAction.CommitAction(symbol)) }
            onSyllableSelect = { syllable -> onAction(KeyAction.NineKeyLockSyllableAction(syllable)) }
            onUnlockLastSyllable = { onAction(KeyAction.NineKeyUnlockSyllableAction) }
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

    override fun onAttach() {
        capsState = CapsState.None
        updateCapsButtonIcon()
        updateAlphabetKeys()
        if (languageLayout == LanguageLayout.NineKeyPinyin) {
            textKeys.forEach { ScriptTypeface.apply(it.mainText, it.mainText.text) }
            updateNineKeyState("")
        }
    }

    override fun onReturnDrawableUpdate(returnDrawable: Int) {
        `return`.img.imageResource = returnDrawable
    }

    override fun onPunctuationUpdate(mapping: Map<String, String>) {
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
            layoutConfig.isNineKeyDual -> if (visible) 0.29f else 0.38f
            splitLayout -> {
                val (baseSpace, langWidth) = when {
                    languageLayout.isScript && languageLayout.rows.size != 3 -> 0.13f to 0.08f
                    layoutConfig.splitCommaPeriodBottom -> 0.17f to 0.07f
                    else -> 0.21f to 0.08f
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
            if (it.def !is KeyDef.Appearance.AltText) return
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
