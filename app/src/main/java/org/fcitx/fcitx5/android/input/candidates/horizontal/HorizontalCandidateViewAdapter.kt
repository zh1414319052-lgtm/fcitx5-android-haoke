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

    data class DisplaySlot(
        val word: CandidateWord,
        val fcitxIndex: Int,
        val directEnglish: String? = null
    )

    private val slots = mutableListOf<DisplaySlot>()
    private var fcitxCandidateCount = 0

    val candidates: Array<CandidateWord>
        get() = slots.filter { it.directEnglish == null }.map { it.word }.toTypedArray()

    var total = -1
        private set

    fun slotAt(position: Int): DisplaySlot? = slots.getOrNull(position)

    fun countFcitxItemsBefore(visibleCount: Int): Int {
        val end = visibleCount.coerceIn(0, slots.size)
        var count = 0
        for (i in 0 until end) {
            if (slots[i].directEnglish == null) count++
        }
        return count
    }

    @SuppressLint("NotifyDataSetChanged")
    fun updateCandidates(
        data: Array<CandidateWord>,
        total: Int,
        inlineEnglishWords: List<String> = emptyList(),
        pinyinSupplement: Boolean = false
    ) {
        slots.clear()
        fcitxCandidateCount = data.size
        this.total = total
        val existingTexts = HashSet<String>(data.size)
        data.forEach { existingTexts.add(it.text) }
        val filteredEnglish = inlineEnglishWords.filter { it.isNotEmpty() && existingTexts.add(it) }

        if (filteredEnglish.isEmpty()) {
            data.forEachIndexed { idx, word ->
                slots.add(DisplaySlot(word, idx))
            }
        } else if (data.isEmpty()) {
            filteredEnglish.forEach { word ->
                slots.add(DisplaySlot(CandidateWord("", word, "", false), -1, directEnglish = word))
            }
        } else {
            // Keep the space-bar choice and its original page index. A complete
            // technical spelling is useful next to the first choice, while
            // ambiguous T9 completions must not displace the first three candidates.
            val keep = if (pinyinSupplement || filteredEnglish.first().any { it in '一'..'鿿' }) 1
                else minOf(data.size, 3)
            for (idx in 0 until keep) slots.add(DisplaySlot(data[idx], idx))
            filteredEnglish.forEach { word ->
                slots.add(DisplaySlot(CandidateWord("", word, "", false), -1, directEnglish = word))
            }
            for (idx in keep until data.size) {
                slots.add(DisplaySlot(data[idx], idx))
            }
        }
        notifyDataSetChanged()
    }

    fun appendCandidates(more: Array<CandidateWord>) {
        if (more.isEmpty()) return
        val start = slots.size
        more.forEach { word ->
            slots.add(DisplaySlot(word, fcitxCandidateCount++))
        }
        notifyItemRangeInserted(start, more.size)
    }

    override fun getItemCount() = slots.size

    override fun getItemId(position: Int): Long {
        val slot = slots.getOrNull(position)
        val wordHash = slot?.word?.hashCode()?.toLong() ?: 0L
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
        val slot = slots[position]
        holder.update(slot.fcitxIndex, slot.word, hidePurePinyinComment)
    }

    @CallSuper
    override fun onViewRecycled(holder: CandidateViewHolder) {
        holder.clear()
    }

}
