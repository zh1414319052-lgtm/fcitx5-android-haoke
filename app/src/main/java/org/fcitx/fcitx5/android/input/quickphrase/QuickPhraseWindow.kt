/* SPDX-License-Identifier: GPL-3.0-only */
package org.fcitx.fcitx5.android.input.quickphrase

import android.content.res.ColorStateList
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.graphics.drawable.StateListDrawable
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.fcitx.fcitx5.android.R
import org.fcitx.fcitx5.android.data.InputFeedbacks
import org.fcitx.fcitx5.android.data.quickphrase.CustomQuickPhrase
import org.fcitx.fcitx5.android.data.quickphrase.QuickPhraseEntry
import org.fcitx.fcitx5.android.data.quickphrase.QuickPhraseManager
import org.fcitx.fcitx5.android.data.theme.Theme
import org.fcitx.fcitx5.android.data.theme.ThemeManager
import org.fcitx.fcitx5.android.input.FcitxInputMethodService
import org.fcitx.fcitx5.android.input.ScriptTypeface
import org.fcitx.fcitx5.android.input.bar.ui.ToolButton
import org.fcitx.fcitx5.android.input.dependency.inputMethodService
import org.fcitx.fcitx5.android.input.dependency.theme
import org.fcitx.fcitx5.android.input.keyboard.CommonKeyActionListener
import org.fcitx.fcitx5.android.input.keyboard.KeyAction
import org.fcitx.fcitx5.android.input.keyboard.KeyboardWindow
import org.fcitx.fcitx5.android.input.wm.InputWindow
import org.fcitx.fcitx5.android.input.wm.InputWindowManager
import org.fcitx.fcitx5.android.utils.AppUtil
import org.mechdancer.dependency.manager.must
import splitties.dimensions.dp
import splitties.views.backgroundColor
import splitties.views.dsl.core.add
import splitties.views.dsl.core.frameLayout
import splitties.views.dsl.core.horizontalLayout
import splitties.views.dsl.core.lParams
import splitties.views.dsl.core.matchParent
import splitties.views.dsl.core.textView
import splitties.views.dsl.core.verticalLayout
import splitties.views.dsl.core.wrapContent
import splitties.views.dsl.recyclerview.recyclerView

/**
 * Visual quick-phrase / lazy-phrase picker panel.
 * Displays enabled custom and built-in quick phrases for one-tap insertion,
 * plus one-tap access to keyboard trigger-word input (v-key mode) and the manager UI.
 */
class QuickPhraseWindow : InputWindow.ExtendedInputWindow<QuickPhraseWindow>() {

    private val service: FcitxInputMethodService by manager.inputMethodService()
    private val theme: Theme by manager.theme()
    private val windowManager: InputWindowManager by manager.must()
    private val commonKeyActionListener: CommonKeyActionListener by manager.must()

    private val keyBorder by ThemeManager.prefs.keyBorder
    private val keyRipple by ThemeManager.prefs.keyRippleEffect
    private val entryRadius by ThemeManager.prefs.clipboardEntryRadius

    private var loadJob: Job? = null

    private data class PhraseItem(
        val groupName: String,
        val isCustom: Boolean,
        val entry: QuickPhraseEntry
    )

    private inner class PhraseViewHolder(
        val root: LinearLayout,
        val phraseText: TextView,
        val keywordText: TextView
    ) : RecyclerView.ViewHolder(root)

    private val adapter = object : RecyclerView.Adapter<PhraseViewHolder>() {
        private var items: List<PhraseItem> = emptyList()

        fun submitList(list: List<PhraseItem>) {
            items = list
            notifyDataSetChanged()
        }

        override fun getItemCount(): Int = items.size

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): PhraseViewHolder {
            val radiusPx = context.dp(entryRadius.toFloat().coerceAtLeast(6f))
            val phraseView = context.textView {
                setTextColor(theme.keyTextColor)
                setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15f)
                maxLines = 2
                ellipsize = TextUtils.TruncateAt.END
            }
            val keywordView = context.textView {
                setTextColor(theme.altKeyTextColor)
                setTextSize(TypedValue.COMPLEX_UNIT_DIP, 11f)
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
            }
            val card = context.verticalLayout {
                val hPad = dp(10)
                val vPad = dp(8)
                setPadding(hPad, vPad, hPad, vPad)
                minimumHeight = dp(52)
                gravity = Gravity.CENTER_VERTICAL
                val cardBg = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = radiusPx
                    setColor(theme.keyBackgroundColor)
                    if (keyBorder) {
                        setStroke(maxOf(1, dp(1)), theme.dividerColor)
                    }
                }
                background = if (keyRipple) {
                    RippleDrawable(ColorStateList.valueOf(theme.keyPressHighlightColor), cardBg, cardBg)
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
                        addState(intArrayOf(), cardBg)
                    }
                }
                add(phraseView, lParams(matchParent, wrapContent))
                add(keywordView, lParams(matchParent, wrapContent) {
                    topMargin = dp(2)
                })
                layoutParams = RecyclerView.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply {
                    val m = dp(4)
                    setMargins(m, m, m, m)
                }
            }
            return PhraseViewHolder(card, phraseView, keywordView)
        }

        override fun onBindViewHolder(holder: PhraseViewHolder, position: Int) {
            val item = items[position]
            holder.phraseText.text = item.entry.phrase
            ScriptTypeface.apply(holder.phraseText, item.entry.phrase)
            val meta = item.entry.keyword
            holder.keywordText.text = meta
            ScriptTypeface.apply(holder.keywordText, meta)
            holder.root.contentDescription = "${item.entry.phrase} (${item.entry.keyword})"
            holder.root.setOnClickListener {
                InputFeedbacks.hapticFeedback(it)
                InputFeedbacks.soundEffect(InputFeedbacks.SoundEffect.Standard)
                service.commitText(item.entry.phrase)
                windowManager.attachWindow(KeyboardWindow)
            }
        }
    }

    private lateinit var recycler: RecyclerView
    private lateinit var emptyView: LinearLayout

    private val triggerTypeButton by lazy {
        ToolButton(context, R.drawable.ic_baseline_keyboard_24, theme).apply {
            contentDescription = context.getString(R.string.quickphrase_type_trigger)
            setOnClickListener {
                val kw = windowManager.getEssentialWindow(KeyboardWindow) as KeyboardWindow
                kw.enterTemporaryLatinIfNineKey()
                windowManager.attachWindow(KeyboardWindow)
                commonKeyActionListener.onKeyAction(KeyAction.QuickPhraseAction)
            }
        }
    }

    private val manageButton by lazy {
        ToolButton(context, R.drawable.ic_baseline_settings_24, theme).apply {
            contentDescription = context.getString(R.string.quickphrase_manage)
            setOnClickListener {
                AppUtil.launchMainToQuickPhrase(context)
            }
        }
    }

    private val barExtension by lazy {
        context.horizontalLayout {
            add(triggerTypeButton, lParams(dp(40), dp(40)))
            add(manageButton, lParams(dp(40), dp(40)))
        }
    }

    override val title: String by lazy {
        context.getString(R.string.quickphrase_panel_title)
    }

    override fun onCreateBarExtension(): View = barExtension

    override fun onCreateView(): View {
        val spanCount = if (
            context.resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE ||
            context.resources.configuration.screenWidthDp >= 560
        ) 3 else 2

        recycler = context.recyclerView {
            val pad = dp(6)
            setPadding(pad, pad, pad, pad)
            clipToPadding = false
            layoutManager = GridLayoutManager(context, spanCount)
            adapter = this@QuickPhraseWindow.adapter
        }

        val emptyTitle = context.textView {
            text = context.getString(R.string.quickphrase_panel_empty)
            setTextColor(theme.altKeyTextColor)
            setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14f)
            gravity = Gravity.CENTER
            ScriptTypeface.apply(this, text)
        }
        val manageAction = context.textView {
            text = context.getString(R.string.quickphrase_manage)
            setTextColor(theme.accentKeyTextColor)
            setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14f)
            setTypeface(typeface, Typeface.BOLD)
            gravity = Gravity.CENTER
            setPadding(dp(16), dp(8), dp(16), dp(8))
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(18f)
                setColor(theme.accentKeyBackgroundColor)
            }
            ScriptTypeface.apply(this, text)
            setOnClickListener { AppUtil.launchMainToQuickPhrase(context) }
        }
        emptyView = context.verticalLayout {
            gravity = Gravity.CENTER
            visibility = View.GONE
            setPadding(dp(24), dp(16), dp(24), dp(16))
            add(emptyTitle, lParams(wrapContent, wrapContent))
            add(manageAction, lParams(wrapContent, wrapContent) {
                topMargin = dp(12)
            })
        }

        return context.frameLayout {
            if (!keyBorder) {
                backgroundColor = theme.barColor
            }
            add(recycler, lParams(matchParent, matchParent))
            add(emptyView, lParams(matchParent, matchParent))
        }
    }

    override fun onAttached() {
        loadJob?.cancel()
        loadJob = service.lifecycleScope.launch {
            val loaded = withContext(Dispatchers.IO) {
                val all = mutableListOf<PhraseItem>()
                val files = QuickPhraseManager.listQuickPhrase()
                    .filter { it.isEnabled }
                    .sortedByDescending { it is CustomQuickPhrase }
                for (qp in files) {
                    val isCustom = qp is CustomQuickPhrase
                    val data = runCatching { qp.loadData() }.getOrNull() ?: continue
                    for (entry in data) {
                        if (entry.phrase.isNotBlank()) {
                            all.add(PhraseItem(qp.name, isCustom, entry))
                        }
                    }
                }
                all
            }
            adapter.submitList(loaded)
            if (loaded.isEmpty()) {
                recycler.visibility = View.GONE
                emptyView.visibility = View.VISIBLE
            } else {
                recycler.visibility = View.VISIBLE
                emptyView.visibility = View.GONE
            }
        }
    }

    override fun onDetached() {
        loadJob?.cancel()
        loadJob = null
    }
}
