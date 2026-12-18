/* SPDX-License-Identifier: GPL-3.0-only */
package org.fcitx.fcitx5.android.input.keyboard

import org.fcitx.fcitx5.android.input.bar.ui.ToolButton
import android.view.Gravity
import android.view.View
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.*
import org.fcitx.fcitx5.android.R
import org.fcitx.fcitx5.android.core.CapabilityFlag
import org.fcitx.fcitx5.android.core.CapabilityFlags
import org.fcitx.fcitx5.android.core.FcitxKeyMapping
import org.fcitx.fcitx5.android.core.RawConfig
import org.fcitx.fcitx5.android.data.keyboard.NineKeyEnglishCatalog
import org.fcitx.fcitx5.android.data.prefs.AppPrefs
import org.fcitx.fcitx5.android.input.InputView
import splitties.dimensions.dp

/** The only shared data is the public dictionary. Input, choices and jobs belong to a single editor. */
internal class OfflineTyping(
    private val host: InputView,
    private val updateSidebar: (DoubleComposition?) -> Unit,
    private val updateExtras: (List<String>) -> Unit
) {
    private companion object {
        private val worker = Dispatchers.Default.limitedParallelism(1)
        private var lexicon: LocalLexicon? = null
        private val technical = NineKeyEnglishCatalog.builtInWords.map { it.lowercase() }.toSet() +
            setOf("http", "https", "java", "kotlin", "node", "json", "git", "sql", "xml", "pdf")
    }
    private val prefs = AppPrefs.getInstance()
    private val ctx = host.context
    private val service = host.service
    private var allow = false
    private var method = ""
    private var group: DoubleComposition? = null
    private var choices = emptyList<LocalLexicon.Choice>()
    private var visibleChoices = 0
    private var typed = ""
    private var pending: Job? = null
    private var profile: String? = null
    private var profileJob: Job? = null
    private var generation = 0
    private var submitWhenReady = false
    private var native = emptyList<String>()
    val composing get() = group?.active == true

    private val code = TextView(ctx).apply {
        textSize = 14f
        gravity = Gravity.CENTER
        maxLines = 1
        ellipsize = android.text.TextUtils.TruncateAt.START
        setTextColor(host.theme.accentKeyTextColor)
        setBackgroundColor(host.theme.accentKeyBackgroundColor)
        setPadding(ctx.dp(8), 0, ctx.dp(8), 0)
        setOnClickListener { group?.back(); render() }
        setOnLongClickListener { reset(); true }
    }
    private val row = LinearLayout(ctx)
    private val scroller = HorizontalScrollView(ctx).apply {
        addView(row, android.widget.FrameLayout.LayoutParams(-2, -1))
        isHorizontalScrollBarEnabled = false
        setOnScrollChangeListener { _, x, _, _, _ ->
            if (x + width * 2 >= row.width) appendChoices(generation)
        }
    }
    val strip = LinearLayout(ctx).apply {
        visibility = View.GONE
        isClickable = true
        setBackgroundColor(host.theme.barColor)
        addView(code, LinearLayout.LayoutParams(-2, -1))
        addView(scroller, LinearLayout.LayoutParams(0, -1, 1f))
        addView(ToolButton(ctx, R.drawable.ic_keyboard_hide, host.theme).apply {
            contentDescription = ctx.getString(R.string.hide_keyboard)
            setOnClickListener { service.hideKeyboard() }
            swipeEnabled = true
            swipeThresholdY = ctx.dp(40).toFloat()
            onGestureListener = CustomGestureView.OnGestureListener { _, event ->
                if (event.type == CustomGestureView.GestureType.Up &&
                    event.totalY > kotlin.math.abs(event.totalX)) {
                    service.hideKeyboard()
                    true
                } else false
            }
        }, LinearLayout.LayoutParams(ctx.dp(40), -1))
    }

    private fun dictionary(): LocalLexicon {
        return lexicon ?: ctx.applicationContext.assets.open("keyboard/phrases.tsv")
            .bufferedReader().use { LocalLexicon.load(it) }.also { lexicon = it }
    }

    fun start(flags: CapabilityFlags, ime: String) {
        reset()
        allow = listOf(CapabilityFlag.Password, CapabilityFlag.Email, CapabilityFlag.Url, CapabilityFlag.Number,
            CapabilityFlag.Dialable, CapabilityFlag.Digit).none { flags.has(it) }
        method = ""
        methodChanged(ime)
    }

    fun methodChanged(next: String) {
        if (next == method) return
        reset()
        profileJob?.cancel()
        method = next
        group = null
        profile = null
        if (!allow) return
        if (next == AutoLayoutPolicy.IME_NINE_KEY_PINYIN && prefs.internal.t9Double.getValue()) {
            val codec = DoublePinyin(prefs.internal.t9DoublePreset.getValue(),
                DoublePinyin.parse(prefs.internal.t9DoubleMap.getValue()).orEmpty())
            group = DoubleComposition(codec)
            profileJob = service.lifecycleScope.launch(worker) { runCatching { dictionary().prepare(codec) } }
        } else if ((next == "pinyin" || next == "shuangpin") && prefs.keyboard.localCorrections.getValue()) {
            profileJob = service.lifecycleScope.launch {
                if (next == "shuangpin") {
                    val config = host.fcitx.runOnReady { getAddonConfig("pinyin") }
                    fun lookup(node: RawConfig): String? {
                        if (node.name == "ShuangpinProfile" && node.value.isNotBlank()) return node.value
                        return node.subItems?.firstNotNullOfOrNull { if (it.name != "desc") lookup(it) else null }
                    }
                    profile = (lookup(config) ?: "Ziranma").lowercase()
                }
                withContext(worker) { runCatching { dictionary() } }
            }
        }
    }

    fun finish() {
        allow = false
        method = ""
        reset()
        group = null
        profileJob?.cancel()
    }

    fun reset() {
        generation++
        pending?.cancel()
        pending = null
        native = emptyList()
        submitWhenReady = false
        typed = ""
        updateExtras(emptyList())
        if (composing || strip.visibility == View.VISIBLE) {
            group?.clear()
            choices = emptyList()
            strip.visibility = View.GONE
            row.removeAllViews()
            updateSidebar(null)
        }
    }

    fun nativeCandidates(words: List<String>) {
        native = words
        if (typed.isNotEmpty()) suggest()
    }

    fun nativeCleared() {
        if (typed.isNotEmpty()) {
            typed = ""
            pending?.cancel()
            updateExtras(emptyList())
        }
    }

    private fun suggest() {
        pending?.cancel()
        val value = typed
        val dictionaryProfile = if (method == "shuangpin") profile ?: return else null
        if (value.length < 2) return
        val current = native
        val token = ++generation
        pending = service.lifecycleScope.launch {
            delay(32)
            val found = withContext(worker) {
                runCatching { dictionary().supplemental(value, dictionaryProfile, technical, current) }.getOrDefault(emptyList())
            }
            if (token == generation && value == typed && allow && host.isAttachedToWindow) updateExtras(found)
        }
    }

    private fun choose(choice: LocalLexicon.Choice) {
        val c = group ?: return
        if (choice !in choices || !allow || !host.isShown) return
        c.consume(choice.size)
        service.commitText(choice.word)
        render()
    }

    private fun item(value: String, hint: String = value, callback: (() -> Unit)? = null) {
        row.addView(TextView(ctx).apply {
            gravity = Gravity.CENTER
            textSize = if (callback == null) 13f else 20f
            setTextColor(host.theme.candidateTextColor)
            text = value
            contentDescription = hint
            minWidth = ctx.dp(48)
            maxLines = 1
            setPadding(ctx.dp(12), 0, ctx.dp(12), 0)
            if (callback != null) setOnClickListener { callback() }
        }, LinearLayout.LayoutParams(-2, -1))
    }

    private fun appendChoices(token: Int) {
        if (token != generation || visibleChoices >= choices.size || !composing) return
        // Keep the initial cost bounded even for codes with many homophones.
        val count = maxOf(10, scroller.width / ctx.dp(48) + 3)
        val end = minOf(visibleChoices + count, choices.size)
        while (visibleChoices < end) {
            val word = choices[visibleChoices++]
            item(word.word, word.word + " · " + word.reading) {
                if (token == generation) choose(word)
            }
        }
    }

    private fun render() {
        val c = group ?: return
        if (!c.active) return reset()
        val token = ++generation
        submitWhenReady = false
        pending?.cancel()
        strip.visibility = View.VISIBLE
        code.maxWidth = maxOf(ctx.dp(68), host.keyboardView.width / 3)
        code.text = c.display()
        updateSidebar(c)
        choices = emptyList()
        visibleChoices = 0
        row.removeAllViews()
        scroller.scrollTo(0, 0)
        if (c.pairs == 0) {
            item(ctx.getString(R.string.t9_double_wait))
            return
        }
        val digits = c.raw
        val pinned = c.locked
        pending = service.lifecycleScope.launch {
            val result = withContext(worker) {
                runCatching { dictionary().matches(c.codec, digits, pinned) }.getOrDefault(emptyList())
            }
            if (token != generation || !host.isAttachedToWindow || !allow) return@launch
            choices = result
            if (result.isEmpty()) item(ctx.getString(R.string.t9_double_no_match))
            else if (submitWhenReady) {
                choose(result.first())
                return@launch
            } else appendChoices(token)
        }
    }

    /** Return true only when the local mode consumed the key. */
    fun key(action: KeyAction, ime: String): Boolean {
        if (!allow || ime != method) return false
        val sym = (action as? KeyAction.SymAction)?.sym?.sym
        val back = sym == FcitxKeyMapping.FcitxKey_BackSpace
        val letter = (action as? KeyAction.FcitxKeyAction)?.act?.singleOrNull()
        val c = group
        if (c == null) {
            if ((method == "pinyin" || method == "shuangpin") && prefs.keyboard.localCorrections.getValue()) {
                updateExtras(emptyList())
                typed = when {
                    letter != null && letter in 'a'..'z' && typed.length < 32 -> typed + letter
                    back -> typed.dropLast(1)
                    else -> ""
                }
                suggest()
            }
            return false
        }
        when {
            letter != null && letter in '2'..'9' -> {
                if (!c.digit(letter)) Toast.makeText(ctx, R.string.t9_double_too_long, Toast.LENGTH_SHORT).show()
            }
            action is KeyAction.NineKeyLockSyllableAction -> c.pin(action.syllable)
            !c.active -> return letter == '\''
            action == KeyAction.NineKeyUnlockSyllableAction || back -> c.back()
            action == KeyAction.ClearComposingAction || action == KeyAction.ClearInputFieldAction -> c.clear()
            letter == '\'' -> {
                // Boundaries are implicit after each pair. A tap locks the first matching reading.
                c.readings().firstOrNull()?.let { c.pin(it) }
            }
            sym == FcitxKeyMapping.FcitxKey_space || sym == FcitxKeyMapping.FcitxKey_Return -> {
                if (choices.isNotEmpty()) choose(choices.first()) else submitWhenReady = true
                return true
            }
            else -> { reset(); return false }
        }
        render()
        return true
    }
}
