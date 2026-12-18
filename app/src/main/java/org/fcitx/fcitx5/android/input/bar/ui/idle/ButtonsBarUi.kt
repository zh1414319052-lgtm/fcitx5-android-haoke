/*
 * SPDX-License-Identifier: LGPL-2.1-or-later
 * SPDX-FileCopyrightText: Copyright 2021-2023 Fcitx5 for Android Contributors
 */
package org.fcitx.fcitx5.android.input.bar.ui.idle

import android.content.Context
import androidx.annotation.DrawableRes
import com.google.android.flexbox.AlignItems
import com.google.android.flexbox.FlexboxLayout
import com.google.android.flexbox.JustifyContent
import org.fcitx.fcitx5.android.R
import org.fcitx.fcitx5.android.data.theme.Theme
import org.fcitx.fcitx5.android.input.bar.ui.ToolButton
import splitties.dimensions.dp
import splitties.views.dsl.core.Ui
import splitties.views.dsl.core.view

class ButtonsBarUi(override val ctx: Context, private val theme: Theme) : Ui {

    private val strip = view(::FlexboxLayout) {
        alignItems = AlignItems.CENTER
        justifyContent = JustifyContent.SPACE_AROUND
    }

    private val scroller = android.widget.HorizontalScrollView(ctx).apply {
        isFillViewport = true
        isHorizontalScrollBarEnabled = false
        addView(strip, android.widget.FrameLayout.LayoutParams(-2, -1))
    }

    private fun toolButton(@DrawableRes icon: Int) = ToolButton(ctx, icon, theme).also {
        val size = ctx.dp(40)
        strip.addView(it, FlexboxLayout.LayoutParams(size, -1).apply { flexShrink = 0f })
    }

    val voiceButton = toolButton(R.drawable.ic_baseline_keyboard_voice_24).apply {
        contentDescription = ctx.getString(R.string.voice_hub)
        visibility = android.view.View.GONE
    }

    val floatButton = toolButton(R.drawable.ic_keyboard_float).apply {
        contentDescription = ctx.getString(R.string.float_mode)
    }

    val undoButton = toolButton(R.drawable.ic_baseline_undo_24).apply {
        contentDescription = ctx.getString(R.string.undo)
    }

    val redoButton = toolButton(R.drawable.ic_baseline_redo_24).apply {
        contentDescription = ctx.getString(R.string.redo)
    }

    val cursorMoveButton = toolButton(R.drawable.ic_cursor_move).apply {
        contentDescription = ctx.getString(R.string.text_editing)
    }

    val clipboardButton = toolButton(R.drawable.ic_clipboard).apply {
        contentDescription = ctx.getString(R.string.clipboard)
    }

    val quickPhraseButton = toolButton(R.drawable.ic_baseline_format_quote_24).apply {
        contentDescription = ctx.getString(R.string.quickphrase_panel_title)
    }

    val handwritingButton = toolButton(R.drawable.ic_baseline_draw_24).apply {
        contentDescription = ctx.getString(R.string.handwriting_panel_title)
    }

    val clearInputButton = toolButton(R.drawable.ic_baseline_delete_sweep_24).apply {
        contentDescription = ctx.getString(R.string.clear_input_field)
    }

    val tabletLayoutButton = toolButton(R.drawable.ic_tablet_split_keyboard_24).apply {
        id = R.id.button_tablet_layout
        contentDescription = ctx.getString(R.string.tablet_layout_quick_switch)
        visibility = android.view.View.GONE
    }

    val moreButton = ToolButton(ctx, R.drawable.ic_baseline_more_horiz_24, theme).apply {
        contentDescription = ctx.getString(R.string.status_area)
    }

    // Keep the menu reachable even when a compact or floating board must scroll its tools.
    override val root = android.widget.LinearLayout(ctx).apply {
        addView(scroller, android.widget.LinearLayout.LayoutParams(0, -1, 1f))
        addView(moreButton, android.widget.LinearLayout.LayoutParams(ctx.dp(40), -1))
    }

}
