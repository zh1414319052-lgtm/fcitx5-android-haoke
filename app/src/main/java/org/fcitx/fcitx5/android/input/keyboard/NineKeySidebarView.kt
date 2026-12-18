/* SPDX-License-Identifier: GPL-3.0-only */
package org.fcitx.fcitx5.android.input.keyboard

import android.annotation.SuppressLint
import android.content.Context
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.graphics.drawable.StateListDrawable
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import org.fcitx.fcitx5.android.R
import org.fcitx.fcitx5.android.data.InputFeedbacks
import org.fcitx.fcitx5.android.data.keyboard.NineKeyEnglishCatalog
import org.fcitx.fcitx5.android.data.prefs.AppPrefs
import org.fcitx.fcitx5.android.data.theme.Theme
import org.fcitx.fcitx5.android.data.theme.ThemeManager
import org.fcitx.fcitx5.android.input.ScriptTypeface
import splitties.dimensions.dp
import splitties.views.dsl.core.add
import splitties.views.dsl.core.lParams
import splitties.views.dsl.core.matchParent
import splitties.views.dsl.core.wrapContent

/**
 * Scrollable left sidebar for the 9-key Pinyin layout.
 * Shows common Chinese punctuation when idle, and dynamic pinyin syllable
 * disambiguation chips (plus the active locked-syllable unlock chip) while composing.
 */
@SuppressLint("ViewConstructor")
class NineKeySidebarView(
    context: Context,
    private val theme: Theme
) : ScrollView(context) {

    var onPunctuationClick: ((String) -> Unit)? = null
    var onSyllableSelect: ((String) -> Unit)? = null
    var onUnlockLastSyllable: (() -> Unit)? = null
    var onEnglishWordSelect: ((String) -> Unit)? = null

    private val bordered: Boolean
    private val borderStroke: Boolean
    private val rippled: Boolean
    private val radius: Float
    private val hMargin: Int
    private val vMargin: Int

    private val container = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        gravity = Gravity.CENTER_HORIZONTAL
    }

    private var lastState: NineKeyPreeditState? = null

    init {
        id = R.id.nine_key_sidebar
        isVerticalScrollBarEnabled = false
        overScrollMode = OVER_SCROLL_NEVER
        isFillViewport = true

        val prefs = ThemeManager.prefs
        bordered = prefs.keyBorder.getValue()
        borderStroke = prefs.keyBorderStroke.getValue()
        rippled = prefs.keyRippleEffect.getValue()
        radius = dp(prefs.keyRadius.getValue().toFloat())
        val landscape = resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
        val hMarginPref = if (landscape) prefs.keyHorizontalMarginLandscape else prefs.keyHorizontalMargin
        val vMarginPref = if (landscape) prefs.keyVerticalMarginLandscape else prefs.keyVerticalMargin
        hMargin = dp(hMarginPref.getValue())
        vMargin = dp(vMarginPref.getValue())

        background = if (bordered) {
            if (borderStroke) {
                borderedKeyBackgroundDrawable(
                    theme.altKeyBackgroundColor, theme.keyShadowColor,
                    radius, dp(1), hMargin, vMargin
                )
            } else {
                shadowedKeyBackgroundDrawable(
                    theme.altKeyBackgroundColor, theme.keyShadowColor,
                    radius, dp(1), hMargin, vMargin
                )
            }
        } else {
            ColorDrawable(theme.altKeyBackgroundColor)
        }
        setPadding(hMargin, vMargin, hMargin, vMargin)
        add(container, lParams(matchParent, wrapContent))
        renderState(NineKeyPreeditState())
    }

    fun renderDouble(c: DoubleComposition) {
        lastState = null
        container.removeAllViews()
        scrollTo(0, 0)
        if (c.locked.isNotEmpty()) {
            val latest = c.locked.values.last()
            container.addView(createItemView("↶ " + latest, true, context.getString(R.string.nine_key_unlock_syllable, latest)) {
                onUnlockLastSyllable?.invoke()
            })
        }
        val readings = c.readings()
        if (readings.isEmpty()) container.addView(createItemView(c.raw.takeLast(2), false, c.raw) {
            onUnlockLastSyllable?.invoke()
        })
        readings.forEach { syllable ->
            val label = T9PinyinCatalog.displayLabel(syllable)
            container.addView(createItemView(label, false, label) { onSyllableSelect?.invoke(syllable) })
        }
    }

    fun renderState(state: NineKeyPreeditState) {
        if (lastState == state) return
        lastState = state
        container.removeAllViews()
        scrollTo(0, 0)

        val locked = state.lockedSyllables
        val candidates = T9PinyinCatalog.matchingSyllables(state.unlockedDigits)
        val englishMatches = if (AppPrefs.getInstance().keyboard.nineKeyEnglishCandidates.getValue() &&
            locked.isEmpty() && state.unlockedDigits.length >= 2
        ) {
            NineKeyEnglishCatalog.matchDigits(state.unlockedDigits, limit = 3)
        } else {
            emptyList()
        }
        if (locked.isEmpty() && candidates.isEmpty() && englishMatches.isEmpty()) {
            renderPunctuationList()
            return
        }

        if (locked.isNotEmpty()) {
            val latestLocked = locked.last()
            val label = "${T9PinyinCatalog.displayLabel(latestLocked)} ×"
            container.addView(
                createItemView(
                    label = label,
                    highlighted = true,
                    desc = context.getString(R.string.nine_key_unlock_syllable, T9PinyinCatalog.displayLabel(latestLocked))
                ) {
                    InputFeedbacks.hapticFeedback(this)
                    InputFeedbacks.soundEffect(InputFeedbacks.SoundEffect.Standard)
                    onUnlockLastSyllable?.invoke()
                }
            )
            if (candidates.isNotEmpty() || englishMatches.isNotEmpty()) {
                container.addView(createDivider())
            }
        }

        englishMatches.forEachIndexed { idx, word ->
            container.addView(
                createItemView(
                    label = word,
                    highlighted = false,
                    desc = word,
                    textSizeDp = if (word.length > 6) 12f else 13.5f,
                    bold = true
                ) {
                    InputFeedbacks.hapticFeedback(this)
                    InputFeedbacks.soundEffect(InputFeedbacks.SoundEffect.Standard)
                    onEnglishWordSelect?.invoke(word)
                }
            )
            if (idx < englishMatches.lastIndex || candidates.isNotEmpty()) {
                container.addView(createDivider())
            }
        }

        candidates.forEachIndexed { idx, rawSyllable ->
            val display = T9PinyinCatalog.displayLabel(rawSyllable)
            container.addView(
                createItemView(
                    label = display,
                    highlighted = false,
                    desc = display
                ) {
                    InputFeedbacks.hapticFeedback(this)
                    InputFeedbacks.soundEffect(InputFeedbacks.SoundEffect.Standard)
                    onSyllableSelect?.invoke(rawSyllable)
                }
            )
            if (idx < candidates.lastIndex) {
                container.addView(createDivider())
            }
        }
    }

    private fun renderPunctuationList() {
        val items = T9PinyinCatalog.idlePunctuations
        items.forEachIndexed { idx, symbol ->
            container.addView(
                createItemView(
                    label = symbol,
                    highlighted = false,
                    desc = symbol,
                    textSizeDp = 17f
                ) {
                    InputFeedbacks.hapticFeedback(this)
                    InputFeedbacks.soundEffect(InputFeedbacks.SoundEffect.Standard)
                    onPunctuationClick?.invoke(symbol)
                }
            )
            if (idx < items.lastIndex) {
                container.addView(createDivider())
            }
        }
    }

    private fun createItemView(
        label: String,
        highlighted: Boolean,
        desc: String,
        textSizeDp: Float = 14f,
        bold: Boolean = highlighted,
        onClick: () -> Unit
    ): TextView {
        val itemHeight = dp(38)
        return TextView(context).apply {
            text = label
            contentDescription = desc
            gravity = Gravity.CENTER
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            setTextSize(TypedValue.COMPLEX_UNIT_DIP, textSizeDp)
            setTypeface(typeface, if (bold) Typeface.BOLD else Typeface.NORMAL)
            ScriptTypeface.apply(this, label)
            setTextColor(if (highlighted) theme.accentKeyTextColor else theme.altKeyTextColor)
            setPadding(dp(2), 0, dp(2), 0)
            background = if (highlighted) {
                val pill = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = dp(6f)
                    setColor(theme.accentKeyBackgroundColor)
                }
                if (rippled) {
                    RippleDrawable(ColorStateList.valueOf(theme.keyPressHighlightColor), pill, pill)
                } else pill
            } else {
                if (rippled) {
                    RippleDrawable(
                        ColorStateList.valueOf(theme.keyPressHighlightColor),
                        null,
                        ColorDrawable(Color.WHITE)
                    )
                } else {
                    StateListDrawable().apply {
                        addState(
                            intArrayOf(android.R.attr.state_pressed),
                            ColorDrawable(theme.keyPressHighlightColor)
                        )
                    }
                }
            }
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                itemHeight
            ).apply {
                if (highlighted) {
                    val inset = dp(3)
                    setMargins(inset, inset, inset, inset)
                }
            }
            setOnClickListener { onClick() }
        }
    }

    private fun createDivider(): View = View(context).apply {
        setBackgroundColor(theme.dividerColor)
        layoutParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            maxOf(1, dp(1))
        ).apply {
            val inset = dp(6)
            setMargins(inset, 0, inset, 0)
        }
    }
}
