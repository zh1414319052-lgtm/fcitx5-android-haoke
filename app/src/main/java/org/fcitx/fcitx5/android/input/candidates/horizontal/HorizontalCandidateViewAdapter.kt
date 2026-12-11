/*
 * SPDX-License-Identifier: LGPL-2.1-or-later
 * SPDX-FileCopyrightText: Copyright 2021-2024 Fcitx5 for Android Contributors
 */

package org.fcitx.fcitx5.android.input.candidates.horizontal

import android.annotation.SuppressLint
import android.view.ViewGroup
import androidx.annotation.CallSuper
import androidx.recyclerview.widget.RecyclerView
import com.google.android.flexbox.FlexboxLayoutManager
import org.fcitx.fcitx5.android.core.CandidateWord
import org.fcitx.fcitx5.android.data.prefs.AppPrefs
import org.fcitx.fcitx5.android.data.theme.Theme
import org.fcitx.fcitx5.android.input.candidates.CandidateItemUi
import org.fcitx.fcitx5.android.input.candidates.CandidateViewHolder
import org.fcitx.fcitx5.android.input.keyboard.TabletLayoutPolicy
import splitties.dimensions.dp
import splitties.views.dsl.core.matchParent
import splitties.views.dsl.core.wrapContent
import splitties.views.setPaddingDp

open class HorizontalCandidateViewAdapter(
    val theme: Theme,
    private val useFlexboxLayoutParams: Boolean = true
) : RecyclerView.Adapter<CandidateViewHolder>() {

    var hidePurePinyinComment: Boolean = false

    init {
        setHasStableIds(true)
    }

    private val items = mutableListOf<CandidateWord>()

    val candidates: Array<CandidateWord>
        get() = items.toTypedArray()

    var total = -1
        private set

    @SuppressLint("NotifyDataSetChanged")
    fun updateCandidates(data: Array<CandidateWord>, total: Int) {
        items.clear()
        items.addAll(data)
        this.total = total
        notifyDataSetChanged()
    }

    fun appendCandidates(more: Array<CandidateWord>) {
        if (more.isEmpty()) return
        val start = items.size
        items.addAll(more)
        notifyItemRangeInserted(start, more.size)
    }

    override fun getItemCount() = items.size

    override fun getItemId(position: Int): Long {
        val wordHash = items.getOrNull(position)?.hashCode()?.toLong() ?: 0L
        return (position.toLong() shl 32) or (wordHash and 0xffffffffL)
    }

    @CallSuper
    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): CandidateViewHolder {
        val ui = CandidateItemUi(parent.context, theme)
        val widthMode = AppPrefs.getInstance().keyboard.candidateItemWidth.getValue()
        val isLargeScreen = TabletLayoutPolicy.isWideWindow(parent.context.resources.configuration.screenWidthDp)
        val padDp = widthMode.horizontalPaddingDp()
        ui.root.apply {
            minimumWidth = dp(widthMode.minWidthDp(isLargeScreen))
            setPaddingDp(padDp, 0, padDp, 0)
            layoutParams = if (useFlexboxLayoutParams) {
                FlexboxLayoutManager.LayoutParams(wrapContent, matchParent)
            } else {
                RecyclerView.LayoutParams(wrapContent, matchParent)
            }
        }
        return CandidateViewHolder(ui)
    }

    @CallSuper
    override fun onBindViewHolder(holder: CandidateViewHolder, position: Int) {
        val widthMode = AppPrefs.getInstance().keyboard.candidateItemWidth.getValue()
        val padDp = widthMode.horizontalPaddingDp()
        holder.ui.root.setPaddingDp(padDp, 0, padDp, 0)
        holder.ui.applyFontSize(AppPrefs.getInstance().keyboard.candidateBarFontSize.getValue().toFloat())
        holder.update(position, items[position], hidePurePinyinComment)
    }

    @CallSuper
    override fun onViewRecycled(holder: CandidateViewHolder) {
        holder.clear()
    }

}
