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
    private val nineKeySidebar: NineKeySidebarView?
) : BaseKeyboard(
    context,
    theme,
    layoutFor(context, languageLayout),
    leftSidebar = nineKeySidebar,
    leftSidebarWidthPercent = if (nineKeySidebar != null) NINE_KEY_SIDEBAR_WIDTH else 0f,
    leftSidebarRowCount = if (nineKeySidebar != null) 3 else 0
) {

    constructor(
        context: Context,
        theme: Theme,
        languageLayout: LanguageLayout = LanguageLayout.Latin
    ) : this(
        context,
        theme,
        languageLayout,
        if (languageLayout == LanguageLayout.NineKeyPinyin) NineKeySidebarView(context, theme) else null
    )

    enum class CapsState { None, Once, Lock }

    companion object {
        const val Name = "Text"
        private const val NINE_KEY_SIDEBAR_WIDTH = 0.16f
        private const val NINE_KEY_BODY_WIDTH = 1f - NINE_KEY_SIDEBAR_WIDTH
        private const val NINE_KEY_COL_WIDTH = 0.22f / NINE_KEY_BODY_WIDTH
        private const val NINE_KEY_ACTION_WIDTH = 0.18f / NINE_KEY_BODY_WIDTH

        private fun layoutFor(context: Context, profile: LanguageLayout): List<List<KeyDef>> {
            if (profile == LanguageLayout.NineKeyPinyin) return nineKeyLayout(context)
            if (!profile.isScript || profile.rows.size == 3) return Layout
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

        private fun nineKey(digit: Char, letters: String, previewLabel: String = letters): KeyDef {
            return KeyDef(
                KeyDef.Appearance.NineKey(
                    digitText = digit.toString(),
                    lettersText = letters,
                    percentWidth = NINE_KEY_COL_WIDTH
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

        private fun nineKeyLayout(context: Context): List<List<KeyDef>> {
            val splitLabel = context.getString(R.string.nine_key_split)
            val clearLabel = context.getString(R.string.nine_key_clear)
            val phraseLabel = context.getString(R.string.nine_key_phrase)
            val clearOrResetKey = KeyDef(
                KeyDef.Appearance.Text(
                    displayText = clearLabel,
                    textSize = 15f,
                    textStyle = Typeface.BOLD,
                    percentWidth = NINE_KEY_ACTION_WIDTH,
                    variant = KeyDef.Appearance.Variant.Alternative,
                    viewId = R.id.button_nine_key_clear
                ),
                setOf(KeyDef.Behavior.Press(KeyAction.ClearInputFieldAction))
            )
            val phraseKey = KeyDef(
                KeyDef.Appearance.Text(
                    displayText = phraseLabel,
                    textSize = 15f,
                    textStyle = Typeface.BOLD,
                    percentWidth = NINE_KEY_ACTION_WIDTH,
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
    }

    val caps: ImageKeyView? by lazy { findViewById(R.id.button_caps) }
    val backspace: ImageKeyView by lazy { findViewById(R.id.button_backspace) }
    val quickphrase: ImageKeyView by lazy { findViewById(R.id.button_quickphrase) }
    val lang: ImageKeyView by lazy { findViewById(R.id.button_lang) }
    val space: TextKeyView by lazy { findViewById(R.id.button_space) }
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
        space.mainText.text = buildString {
            append(ime.displayName)
            ime.subMode.run { label.ifEmpty { name.ifEmpty { null } } }?.let { append(" ($it)") }
        }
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
