/* SPDX-License-Identifier: GPL-3.0-only */
package org.fcitx.fcitx5.android.input.bar.ui.idle

import android.content.Context
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import org.fcitx.fcitx5.android.R
import org.fcitx.fcitx5.android.data.theme.Theme
import org.fcitx.fcitx5.android.input.ScriptTypeface
import org.fcitx.fcitx5.android.input.keyboard.CustomGestureView
import org.fcitx.fcitx5.android.utils.rippleDrawable
import splitties.dimensions.dp
import splitties.resources.drawable
import splitties.views.dsl.constraintlayout.after
import splitties.views.dsl.constraintlayout.before
import splitties.views.dsl.constraintlayout.centerInParent
import splitties.views.dsl.constraintlayout.centerVertically
import splitties.views.dsl.constraintlayout.constraintLayout
import splitties.views.dsl.constraintlayout.endOfParent
import splitties.views.dsl.constraintlayout.lParams
import splitties.views.dsl.constraintlayout.matchConstraints
import splitties.views.dsl.constraintlayout.startOfParent
import splitties.views.dsl.core.Ui
import splitties.views.dsl.core.add
import splitties.views.dsl.core.imageView
import splitties.views.dsl.core.lParams
import splitties.views.dsl.core.matchParent
import splitties.views.dsl.core.textView
import splitties.views.dsl.core.verticalMargin
import splitties.views.dsl.core.wrapContent
import splitties.views.imageDrawable

/**
 * Transient top-bar banner shown right after clearing the current input field,
 * allowing one-tap restoration in case of accidental clearing.
 */
class UndoClearUi(override val ctx: Context, private val theme: Theme) : Ui {

    private val icon = imageView {
        imageDrawable = drawable(R.drawable.ic_baseline_undo_24)!!.apply {
            setTint(theme.accentKeyTextColor)
        }
    }

    val text = textView {
        isSingleLine = true
        ellipsize = TextUtils.TruncateAt.END
        gravity = Gravity.CENTER_VERTICAL
        setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13f)
        setTypeface(typeface, Typeface.BOLD)
        val label = ctx.getString(R.string.cleared_tap_to_undo)
        this.text = label
        ScriptTypeface.apply(this, label)
        setTextColor(theme.accentKeyTextColor)
    }

    private val pillLayout = constraintLayout {
        val spacing = dp(6)
        background = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dp(16f)
            setColor(theme.accentKeyBackgroundColor)
        }
        add(icon, lParams(dp(18), dp(18)) {
            startOfParent(dp(10))
            before(text)
            centerVertically()
        })
        add(text, lParams(wrapContent, wrapContent) {
            after(icon, spacing)
            endOfParent(dp(12))
            centerVertically()
        })
    }

    val undoButton = CustomGestureView(ctx).apply {
        contentDescription = ctx.getString(R.string.cleared_tap_to_undo)
        add(pillLayout, lParams(wrapContent, matchParent))
        foreground = rippleDrawable(theme.keyPressHighlightColor)
    }

    override val root = constraintLayout {
        add(undoButton, lParams(wrapContent, matchConstraints) {
            centerInParent()
            verticalMargin = dp(5)
        })
    }
}
