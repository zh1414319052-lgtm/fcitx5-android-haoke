/* SPDX-License-Identifier: GPL-3.0-only */
package org.fcitx.fcitx5.android.ui.main.settings

import android.content.Context
import android.graphics.Typeface
import android.os.Bundle
import android.text.InputType
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.*
import androidx.annotation.StringRes
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import org.fcitx.fcitx5.android.R
import org.fcitx.fcitx5.android.data.prefs.AppPrefs
import org.fcitx.fcitx5.android.input.keyboard.TrialKeyboard
import org.fcitx.fcitx5.android.ui.common.SettingsUi
import org.fcitx.fcitx5.android.ui.main.MainViewModel
import org.fcitx.fcitx5.android.utils.InputMethodUtil

abstract class KeyboardPage(@StringRes private val title: Int) : Fragment() {
    protected val model: MainViewModel by activityViewModels()
    protected val prefs get() = AppPrefs.getInstance()
    protected lateinit var content: LinearLayout
    protected fun dp(v: Int) = SettingsUi.dp(requireContext(), v)
    protected fun gap(v: Int = 8) = LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(v) }

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, state: Bundle?): View {
        val ctx = requireContext()
        content = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL }
        buildPage()
        return ScrollView(ctx).apply {
            isFillViewport = true
            clipToPadding = false
            setPadding(dp(14), dp(6), dp(14), dp(18))
            setBackgroundColor(SettingsUi.color(ctx, R.color.ui_background))
            addView(content, ViewGroup.LayoutParams(-1, -2))
            SettingsUi.applyBottomInset(this)
        }
    }

    protected abstract fun buildPage()

    override fun onResume() {
        super.onResume()
        model.setToolbarTitle(getString(title))
    }

    protected fun section(@StringRes label: Int) =
        content.addView(SettingsUi.section(requireContext(), label))

    protected fun note(value: CharSequence = "", bold: Boolean = false): TextView =
        SettingsUi.text(requireContext(), value, if (bold) 16f else 14f, !bold).apply {
            if (bold) setTypeface(typeface, Typeface.BOLD)
            setLineSpacing(dp(3).toFloat(), 1f)
            setPadding(dp(6), dp(4), dp(6), dp(4))
            content.addView(this, gap())
        }

    protected fun action(@StringRes label: Int, block: () -> Unit) = Button(requireContext()).apply {
        isAllCaps = false
        setText(label)
        setTextColor(SettingsUi.color(context, R.color.ui_primary))
        background = SettingsUi.clickableSurface(context)
        minimumHeight = dp(50)
        setPadding(dp(12), dp(6), dp(12), dp(6))
        setOnClickListener { block() }
        content.addView(this, gap())
    }

    protected fun toggle(@StringRes label: Int, checked: Boolean, block: (Boolean) -> Unit) =
        androidx.appcompat.widget.SwitchCompat(requireContext()).apply {
            setText(label)
            textSize = 15f
            switchPadding = dp(12)
            isChecked = checked
            setTextColor(SettingsUi.color(context, R.color.ui_text))
            background = SettingsUi.surface(context)
            minimumHeight = dp(54)
            setPadding(dp(14), dp(8), dp(14), dp(8))
            setOnCheckedChangeListener { _, value -> block(value) }
            content.addView(this, gap(12))
        }

    protected fun trialBox() = EditText(requireContext()).apply {
        privateImeOptions = TrialKeyboard.OPTION
        inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
        imeOptions = EditorInfo.IME_ACTION_DONE or EditorInfo.IME_FLAG_NO_EXTRACT_UI
        isSaveEnabled = false
        setHint(R.string.quick_test)
        textSize = 17f
        background = SettingsUi.surface(context, R.color.ui_soft)
        setTextColor(SettingsUi.color(context, R.color.ui_text))
        setHintTextColor(SettingsUi.color(context, R.color.ui_muted))
        setPadding(dp(16), dp(14), dp(16), dp(14))
        content.addView(this, gap(12))
        // Leave room for the floating preedit line above the keyboard. Some
        // devices resize the viewport, others only deliver IME insets.
        val breathingRoom = dp(62)
        fun reveal() {
            if (!isAttachedToWindow || !hasFocus()) return
            val scroll = content.parent as? ScrollView ?: return
            val ime = ViewCompat.getRootWindowInsets(this)?.getInsets(WindowInsetsCompat.Type.ime())?.bottom ?: return
            if (ime <= 0) return
            val pos = IntArray(2)
            rootView.getLocationOnScreen(pos)
            val keyboard = pos[1] + rootView.height - ime
            getLocationOnScreen(pos)
            val excess = pos[1] + height + breathingRoom - keyboard
            if (excess > 0) scroll.scrollBy(0, minOf(excess, (pos[1] - breathingRoom).coerceAtLeast(0)))
        }
        setOnFocusChangeListener { _, focused -> if (focused) post { reveal() } }
        ViewCompat.setOnApplyWindowInsetsListener(this) { _, insets ->
            post { reveal() }
            insets
        }
    }

    protected fun showTrial(editor: EditText, method: String) {
        if (!InputMethodUtil.isEnabled() || !InputMethodUtil.isSelected()) {
            toast(getString(R.string.quick_activate))
            if (InputMethodUtil.isEnabled()) InputMethodUtil.showPicker()
            else InputMethodUtil.startSettingsActivity(requireContext())
            return
        }
        TrialKeyboard.prepare(method)
        val imm = requireContext().getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
        val restart = editor.hasFocus()
        editor.requestFocus()
        // First focus after returning from the system picker may precede the
        // binder connection. Keep retries short and scoped to the active editor.
        editor.post(object : Runnable {
            var attempts = 0
            override fun run() {
                if (!editor.isAttachedToWindow || !editor.hasFocus() || !isResumed) return
                if (editor.hasWindowFocus() && imm.isActive(editor)) {
                    if (restart) imm.restartInput(editor)
                    if (imm.showSoftInput(editor, InputMethodManager.SHOW_IMPLICIT)) return
                }
                if (++attempts < 8) editor.postDelayed(this, 80L)
            }
        })
    }

    override fun onDestroyView() {
        TrialKeyboard.prepare(null)
        super.onDestroyView()
    }

    protected fun toast(text: CharSequence) =
        Toast.makeText(requireContext(), text, Toast.LENGTH_LONG).show()
}
