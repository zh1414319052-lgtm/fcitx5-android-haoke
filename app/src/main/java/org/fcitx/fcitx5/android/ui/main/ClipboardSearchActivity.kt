/* SPDX-License-Identifier: GPL-3.0-only */
package org.fcitx.fcitx5.android.ui.main

import android.app.Activity
import android.app.AlertDialog
import android.content.ClipData
import android.content.Context
import android.graphics.Typeface
import android.os.Bundle
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.view.inputmethod.EditorInfo
import android.widget.*
import androidx.core.widget.doAfterTextChanged
import kotlinx.coroutines.*
import org.fcitx.fcitx5.android.R
import org.fcitx.fcitx5.android.data.clipboard.ClipboardManager
import org.fcitx.fcitx5.android.data.prefs.AppPrefs
import org.fcitx.fcitx5.android.ui.common.SettingsUi
import org.fcitx.fcitx5.android.utils.AppUtil
import org.fcitx.fcitx5.android.utils.UiLanguage
import org.fcitx.fcitx5.android.utils.clipboardManager

/** The IME window cannot safely act as its own text editor. A private no-recents
 * activity owns the query and only copies a result on an explicit user action. */
class ClipboardSearchActivity : Activity() {
    private val scope = MainScope()
    private var searchJob: Job? = null
    private var offset = 0
    private lateinit var query: EditText
    private lateinit var pinned: CheckBox
    private lateinit var results: LinearLayout
    private lateinit var scroll: ScrollView
    private lateinit var status: TextView
    private val pageSize = 20
    private fun dp(value: Int) = SettingsUi.dp(this, value)
    private val prefs get() = AppPrefs.getInstance().clipboard

    override fun attachBaseContext(base: Context) { super.attachBaseContext(UiLanguage.wrap(base)) }

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        val ctx = this
        val root = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), dp(10), dp(14), dp(8))
            setBackgroundColor(SettingsUi.color(ctx, R.color.ui_background))
        }
        status = SettingsUi.text(ctx, "", 13f, true)
        root.addView(status)
        val line = LinearLayout(ctx).apply { gravity = Gravity.CENTER_VERTICAL }
        query = EditText(ctx).apply {
            setHint(R.string.clip_query)
            textSize = 15f
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
            imeOptions = EditorInfo.IME_ACTION_SEARCH or EditorInfo.IME_FLAG_NO_EXTRACT_UI
            if (android.os.Build.VERSION.SDK_INT >= 26) {
                imeOptions = imeOptions or EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING
            }
            isSingleLine = true
            isSaveEnabled = false
            setTextColor(SettingsUi.color(ctx, R.color.ui_text))
            setHintTextColor(SettingsUi.color(ctx, R.color.ui_muted))
            doAfterTextChanged { offset = 0; reload(true) }
        }
        line.addView(query, LinearLayout.LayoutParams(0, -2, 1f))
        pinned = CheckBox(ctx).apply {
            setText(R.string.clip_pinned)
            setTextColor(SettingsUi.color(ctx, R.color.ui_text))
            setOnCheckedChangeListener { _, _ -> offset = 0; reload(false) }
        }
        line.addView(pinned)
        root.addView(line)
        root.addView(SettingsUi.text(ctx, getText(if (prefs.clipboardListening.getValue())
            R.string.clip_private else R.string.clip_search_off), 12f, true))
        results = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL }
        scroll = ScrollView(ctx).apply { addView(results) }
        root.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))
        root.addView(LinearLayout(ctx).apply {
            addView(action(R.string.clip_limit_title) { finish(); AppUtil.launchClipboardSettings(ctx) },
                LinearLayout.LayoutParams(0, -2, 1f))
            addView(action(android.R.string.cancel) { finish() }, LinearLayout.LayoutParams(0, -2, 1f))
        })
        setContentView(root)
        window.setLayout(minOf(resources.displayMetrics.widthPixels, dp(580)),
            (resources.displayMetrics.heightPixels * .84f).toInt())
        window.setGravity(Gravity.TOP)
        reload(false)
        val id = intent.getIntExtra("entry_id", -1)
        if (id >= 0) open(id, true)
    }

    private fun action(label: Int, block: () -> Unit) = Button(this).apply {
        isAllCaps = false
        setText(label)
        setOnClickListener { block() }
    }

    private fun reload(debounce: Boolean) {
        searchJob?.cancel()
        val keyword = query.text.toString()
        val only = pinned.isChecked
        results.removeAllViews()
        searchJob = scope.launch {
            if (debounce) delay(150)
            try {
                val found = ClipboardManager.search(keyword, only, offset, pageSize + 1)
                val ordinary = ClipboardManager.unpinnedCount()
                val count = ClipboardManager.itemCount
                status.text = getString(R.string.clip_info, count, (count - ordinary).coerceAtLeast(0), prefs.clipboardHistoryLimit.getValue())
                val ctx = this@ClipboardSearchActivity
                if (found.isEmpty()) results.addView(SettingsUi.text(ctx, getText(R.string.clip_nothing), 16f))
                if (offset > 0) results.addView(action(R.string.clip_prev) { offset -= pageSize; reload(false) })
                found.take(pageSize).forEach { entry ->
                    val size = getString(R.string.clip_length, entry.size)
                    val title = if (entry.pinned) getString(R.string.clip_pinned_label, size) else size
                    val card = LinearLayout(ctx).apply {
                        orientation = LinearLayout.VERTICAL
                        background = SettingsUi.clickableSurface(ctx)
                        setPadding(dp(12), dp(10), dp(12), dp(10))
                        addView(SettingsUi.text(ctx, title, 12f, true).apply { setTypeface(typeface, Typeface.BOLD) })
                        addView(SettingsUi.text(ctx, entry.preview, 15f).apply {
                            maxLines = 3
                            ellipsize = android.text.TextUtils.TruncateAt.END
                        })
                        setOnClickListener { open(entry.id, false) }
                    }
                    results.addView(card, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(6) })
                }
                if (found.size > pageSize) results.addView(action(R.string.clip_more) { offset += pageSize; reload(false) })
                scroll.scrollTo(0, 0)
            } catch (e: CancellationException) { throw e }
            catch (_: Exception) { status.setText(R.string.clip_failed) }
        }
    }

    private fun open(id: Int, direct: Boolean) {
        scope.launch {
            val entry = ClipboardManager.get(id)
            if (entry == null || entry.sensitive) {
                Toast.makeText(this@ClipboardSearchActivity, R.string.clip_missing, Toast.LENGTH_SHORT).show()
                if (direct) finish() else reload(false)
                return@launch
            }
            val ctx = this@ClipboardSearchActivity
            val body = TextView(ctx).apply {
                text = entry.text
                setTextIsSelectable(true)
                textSize = 16f
                setPadding(dp(20), dp(8), dp(20), dp(8))
                isSaveEnabled = false
            }
            val dialog = AlertDialog.Builder(ctx)
                .setTitle(getString(R.string.clip_length, entry.text.codePointCount(0, entry.text.length)))
                .setView(ScrollView(ctx).apply { addView(body) })
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(R.string.clip_use, null)
                .setOnDismissListener { if (direct) finish() }
                .create()
            dialog.window?.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
            dialog.show()
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                try {
                    clipboardManager.setPrimaryClip(ClipData.newPlainText("", entry.text))
                    dialog.dismiss()
                    finish()
                } catch (_: RuntimeException) {
                    Toast.makeText(ctx, R.string.clip_copy_failed, Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }
}
