/* SPDX-License-Identifier: GPL-3.0-only */
package org.fcitx.fcitx5.android.input.handwriting

import android.content.res.ColorStateList
import android.graphics.PointF
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.graphics.drawable.StateListDrawable
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.fcitx.fcitx5.android.R
import org.fcitx.fcitx5.android.core.FcitxKeyMapping
import org.fcitx.fcitx5.android.core.KeyStates
import org.fcitx.fcitx5.android.core.KeySym
import org.fcitx.fcitx5.android.data.InputFeedbacks
import org.fcitx.fcitx5.android.data.prefs.AppPrefs
import org.fcitx.fcitx5.android.data.theme.Theme
import org.fcitx.fcitx5.android.data.theme.ThemeManager
import org.fcitx.fcitx5.android.input.AutoScaleTextView
import org.fcitx.fcitx5.android.input.FcitxInputMethodService
import org.fcitx.fcitx5.android.input.ScriptTypeface
import org.fcitx.fcitx5.android.input.bar.ui.ToolButton
import org.fcitx.fcitx5.android.input.dependency.inputMethodService
import org.fcitx.fcitx5.android.input.dependency.theme
import org.fcitx.fcitx5.android.input.keyboard.CommonKeyActionListener
import org.fcitx.fcitx5.android.input.keyboard.KeyAction
import org.fcitx.fcitx5.android.input.keyboard.KeyboardWindow
import org.fcitx.fcitx5.android.input.keyboard.T9PinyinCatalog
import org.fcitx.fcitx5.android.input.wm.InputWindow
import org.fcitx.fcitx5.android.input.wm.InputWindowManager
import org.mechdancer.dependency.manager.must
import splitties.dimensions.dp
import splitties.views.backgroundColor
import splitties.views.dsl.core.add
import splitties.views.dsl.core.horizontalLayout
import splitties.views.dsl.core.lParams
import splitties.views.dsl.core.matchParent
import splitties.views.dsl.core.verticalLayout
import splitties.views.dsl.core.wrapContent

/**
 * Lightweight offline single-character Chinese handwriting panel powered by HanziHandwritingEngine
 * (HanziLookupJS / Make Me a Hanzi). Provides instant stroke recognition, scrollable candidate strip,
 * idle punctuation shortcuts, undo/clear, backspace, space, and return.
 */
class HandwritingWindow : InputWindow.ExtendedInputWindow<HandwritingWindow>() {

    private val service: FcitxInputMethodService by manager.inputMethodService()
    private val theme: Theme by manager.theme()
    private val windowManager: InputWindowManager by manager.must()
    private val commonKeyActionListener: CommonKeyActionListener by manager.must()

    private val keyBorder by ThemeManager.prefs.keyBorder
    private val keyRipple by ThemeManager.prefs.keyRippleEffect
    private val keyRadius by ThemeManager.prefs.keyRadius

    private lateinit var canvasView: HandwritingCanvasView
    private lateinit var candidateContainer: LinearLayout
    private lateinit var candidateScroll: HorizontalScrollView

    private var preloadJob: Job? = null
    private var recognizeJob: Job? = null
    private var recognizeGen = 0L

    private val undoButton by lazy {
        ToolButton(context, R.drawable.ic_baseline_undo_24, theme).apply {
            contentDescription = context.getString(R.string.handwriting_undo_stroke)
            setOnClickListener {
                InputFeedbacks.hapticFeedback(it)
                InputFeedbacks.soundEffect(InputFeedbacks.SoundEffect.Standard)
                if (::canvasView.isInitialized) canvasView.undoLastStroke()
            }
        }
    }

    private val backToKeyboardButton by lazy {
        ToolButton(context, R.drawable.ic_baseline_keyboard_24, theme).apply {
            contentDescription = context.getString(R.string.handwriting_back_keyboard)
            setOnClickListener {
                windowManager.attachWindow(KeyboardWindow)
            }
        }
    }

    private val barExtension by lazy {
        context.horizontalLayout {
            add(undoButton, lParams(dp(40), dp(40)))
            add(backToKeyboardButton, lParams(dp(40), dp(40)))
        }
    }

    override val title: String by lazy {
        context.getString(R.string.handwriting_panel_title)
    }

    override fun onCreateBarExtension(): View = barExtension

    override fun onCreateView(): View {
        candidateContainer = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            val padH = dp(6)
            setPadding(padH, 0, padH, 0)
        }
        candidateScroll = HorizontalScrollView(context).apply {
            isHorizontalScrollBarEnabled = false
            isFillViewport = true
            overScrollMode = View.OVER_SCROLL_NEVER
            addView(candidateContainer, ViewGroup.LayoutParams(wrapContent, matchParent))
        }

        val divider = View(context).apply {
            setBackgroundColor(theme.dividerColor)
        }

        canvasView = HandwritingCanvasView(context, theme).apply {
            onStrokesChanged = { strokes, w, h ->
                triggerRecognition(strokes, w, h)
            }
        }

        val sideActions = context.verticalLayout {
            val pad = dp(4)
            setPadding(pad, 0, pad, 0)
            add(
                createActionKey(
                    label = context.getString(R.string.handwriting_clear),
                    accent = false,
                    sound = InputFeedbacks.SoundEffect.Standard
                ) {
                    canvasView.clear()
                },
                LinearLayout.LayoutParams(matchParent, 0, 1f).apply { bottomMargin = dp(4) }
            )
            add(
                createActionKey(
                    label = context.getString(R.string.handwriting_backspace),
                    accent = false,
                    sound = InputFeedbacks.SoundEffect.Delete
                ) {
                    if (canvasView.hasStrokes) {
                        canvasView.undoLastStroke()
                    } else {
                        commonKeyActionListener.onKeyAction(
                            KeyAction.SymAction(KeySym(FcitxKeyMapping.FcitxKey_BackSpace))
                        )
                    }
                },
                LinearLayout.LayoutParams(matchParent, 0, 1f).apply { bottomMargin = dp(4) }
            )
            add(
                createActionKey(
                    label = context.getString(R.string.handwriting_space),
                    accent = false,
                    sound = InputFeedbacks.SoundEffect.SpaceBar
                ) {
                    commonKeyActionListener.onKeyAction(KeyAction.CommitAction(" "))
                },
                LinearLayout.LayoutParams(matchParent, 0, 1f).apply { bottomMargin = dp(4) }
            )
            add(
                createActionKey(
                    label = context.getString(R.string.handwriting_enter),
                    accent = true,
                    sound = InputFeedbacks.SoundEffect.Return
                ) {
                    commonKeyActionListener.onKeyAction(
                        KeyAction.SymAction(KeySym(FcitxKeyMapping.FcitxKey_Return), KeyStates.Virtual)
                    )
                },
                LinearLayout.LayoutParams(matchParent, 0, 1f)
            )
        }

        val bodyRow = context.horizontalLayout {
            val pad = dp(6)
            setPadding(pad, dp(4), pad, dp(6))
            add(canvasView, LinearLayout.LayoutParams(0, matchParent, 0.80f))
            add(sideActions, LinearLayout.LayoutParams(0, matchParent, 0.20f))
        }

        return context.verticalLayout {
            if (!keyBorder) {
                backgroundColor = theme.barColor
            }
            add(candidateScroll, lParams(matchParent, dp(52)))
            add(divider, lParams(matchParent, maxOf(1, dp(1))))
            add(bodyRow, LinearLayout.LayoutParams(matchParent, 0, 1f))
        }
    }

    private fun createActionKey(
        label: String,
        accent: Boolean,
        sound: InputFeedbacks.SoundEffect,
        onClick: () -> Unit
    ): TextView {
        val radiusPx = context.dp(keyRadius.toFloat().coerceAtLeast(6f))
        val bgColor = if (accent) theme.accentKeyBackgroundColor else theme.altKeyBackgroundColor
        val txtColor = if (accent) theme.accentKeyTextColor else theme.altKeyTextColor
        val normalBg = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = radiusPx
            setColor(bgColor)
            if (keyBorder && !accent) {
                setStroke(maxOf(1, context.dp(1)), theme.dividerColor)
            }
        }
        return TextView(context).apply {
            text = label
            contentDescription = label
            gravity = Gravity.CENTER
            includeFontPadding = false
            maxLines = 1
            setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14f)
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(txtColor)
            ScriptTypeface.apply(this, label)
            background = if (keyRipple) {
                RippleDrawable(ColorStateList.valueOf(theme.keyPressHighlightColor), normalBg, normalBg)
            } else {
                StateListDrawable().apply {
                    addState(
                        intArrayOf(android.R.attr.state_pressed),
                        GradientDrawable().apply {
                            shape = GradientDrawable.RECTANGLE
                            cornerRadius = radiusPx
                            setColor(theme.keyPressHighlightColor)
                        }
                    )
                    addState(intArrayOf(), normalBg)
                }
            }
            setOnClickListener {
                InputFeedbacks.hapticFeedback(it)
                InputFeedbacks.soundEffect(sound)
                onClick()
            }
        }
    }

    private fun triggerRecognition(strokes: List<List<PointF>>, width: Float, height: Float) {
        val gen = ++recognizeGen
        recognizeJob?.cancel()
        if (strokes.isEmpty()) {
            renderIdlePunctuations()
            return
        }
        recognizeJob = service.lifecycleScope.launch {
            val ready = withContext(Dispatchers.Default) {
                HanziHandwritingEngine.ensureLoaded(context)
            }
            if (gen != recognizeGen) return@launch
            if (!ready) {
                renderMessage(context.getString(R.string.handwriting_load_failed))
                return@launch
            }
            val matches = withContext(Dispatchers.Default) {
                HanziHandwritingEngine.recognize(strokes, width, height, limit = 16)
            }
            if (gen != recognizeGen) return@launch
            if (matches.isEmpty()) {
                renderMessage(context.getString(R.string.handwriting_no_match))
            } else {
                renderCandidates(matches)
            }
        }
    }

    private fun renderCandidates(chars: List<String>) {
        candidateContainer.removeAllViews()
        candidateScroll.scrollTo(0, 0)
        val fontSizeSp = AppPrefs.getInstance().keyboard.candidateBarFontSize.getValue().coerceIn(18, 26).toFloat()
        val radiusPx = context.dp(8f)
        chars.forEachIndexed { idx, ch ->
            val primary = idx == 0
            val bg = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = radiusPx
                setColor(if (primary) theme.accentKeyBackgroundColor else theme.keyBackgroundColor)
                if (keyBorder && !primary) {
                    setStroke(maxOf(1, context.dp(1)), theme.dividerColor)
                }
            }
            val chip = AutoScaleTextView(context).apply {
                scaleMode = AutoScaleTextView.Mode.Proportional
                text = ch
                contentDescription = ch
                gravity = Gravity.CENTER
                includeFontPadding = false
                isSingleLine = true
                minWidth = dp(46)
                setPadding(dp(10), dp(4), dp(10), dp(4))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, fontSizeSp)
                setTypeface(typeface, if (primary) Typeface.BOLD else Typeface.NORMAL)
                setTextColor(if (primary) theme.accentKeyTextColor else theme.candidateTextColor)
                ScriptTypeface.apply(this, ch)
                background = if (keyRipple) {
                    RippleDrawable(ColorStateList.valueOf(theme.keyPressHighlightColor), bg, bg)
                } else {
                    StateListDrawable().apply {
                        addState(
                            intArrayOf(android.R.attr.state_pressed),
                            GradientDrawable().apply {
                                shape = GradientDrawable.RECTANGLE
                                cornerRadius = radiusPx
                                setColor(theme.keyPressHighlightColor)
                            }
                        )
                        addState(intArrayOf(), bg)
                    }
                }
                setOnClickListener {
                    InputFeedbacks.hapticFeedback(it)
                    InputFeedbacks.soundEffect(InputFeedbacks.SoundEffect.Standard)
                    commonKeyActionListener.onKeyAction(KeyAction.CommitAction(ch))
                    canvasView.clear()
                }
            }
            candidateContainer.addView(
                chip,
                LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, context.dp(40)).apply {
                    marginEnd = context.dp(6)
                }
            )
        }
    }

    private fun renderIdlePunctuations() {
        candidateContainer.removeAllViews()
        candidateScroll.scrollTo(0, 0)
        val radiusPx = context.dp(8f)
        T9PinyinCatalog.idlePunctuations.forEach { sym ->
            val bg = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = radiusPx
                setColor(theme.altKeyBackgroundColor)
                if (keyBorder) {
                    setStroke(maxOf(1, context.dp(1)), theme.dividerColor)
                }
            }
            val chip = AutoScaleTextView(context).apply {
                scaleMode = AutoScaleTextView.Mode.Proportional
                text = sym
                contentDescription = sym
                gravity = Gravity.CENTER
                includeFontPadding = false
                isSingleLine = true
                minWidth = dp(42)
                setPadding(dp(10), dp(4), dp(10), dp(4))
                setTextSize(TypedValue.COMPLEX_UNIT_DIP, 18f)
                setTextColor(theme.altKeyTextColor)
                ScriptTypeface.apply(this, sym)
                background = if (keyRipple) {
                    RippleDrawable(ColorStateList.valueOf(theme.keyPressHighlightColor), bg, bg)
                } else {
                    bg
                }
                setOnClickListener {
                    InputFeedbacks.hapticFeedback(it)
                    InputFeedbacks.soundEffect(InputFeedbacks.SoundEffect.Standard)
                    commonKeyActionListener.onKeyAction(KeyAction.CommitAction(sym))
                }
            }
            candidateContainer.addView(
                chip,
                LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, context.dp(38)).apply {
                    marginEnd = context.dp(6)
                }
            )
        }
    }

    private fun renderMessage(msg: String) {
        candidateContainer.removeAllViews()
        candidateContainer.addView(
            TextView(context).apply {
                text = msg
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(10), 0, dp(10), 0)
                setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14f)
                setTextColor(theme.altKeyTextColor)
                ScriptTypeface.apply(this, msg)
            },
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.MATCH_PARENT)
        )
    }

    override fun onAttached() {
        if (!HanziHandwritingEngine.isReady) {
            renderMessage(context.getString(R.string.handwriting_loading))
            preloadJob?.cancel()
            preloadJob = service.lifecycleScope.launch {
                val ok = withContext(Dispatchers.Default) {
                    HanziHandwritingEngine.ensureLoaded(context)
                }
                if (!canvasView.hasStrokes) {
                    if (ok) renderIdlePunctuations()
                    else renderMessage(context.getString(R.string.handwriting_load_failed))
                }
            }
        } else {
            renderIdlePunctuations()
        }
    }

    override fun onDetached() {
        preloadJob?.cancel()
        preloadJob = null
        recognizeJob?.cancel()
        recognizeJob = null
    }
}
