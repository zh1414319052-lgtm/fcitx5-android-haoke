/*
 * SPDX-License-Identifier: LGPL-2.1-or-later
 * SPDX-FileCopyrightText: Copyright 2021-2026 Fcitx5 for Android Contributors
 */

package org.fcitx.fcitx5.android.input.candidates.horizontal

import android.content.res.Configuration
import android.graphics.drawable.ShapeDrawable
import android.graphics.drawable.shapes.RectShape
import androidx.core.view.updateLayoutParams
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.flexbox.FlexboxLayoutManager
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.launch
import org.fcitx.fcitx5.android.R
import org.fcitx.fcitx5.android.core.FcitxEvent
import org.fcitx.fcitx5.android.core.InputMethodEntry
import org.fcitx.fcitx5.android.daemon.launchOnReady
import org.fcitx.fcitx5.android.data.prefs.AppPrefs
import org.fcitx.fcitx5.android.input.keyboard.AutoLayoutPolicy
import org.fcitx.fcitx5.android.input.bar.ExpandButtonStateMachine.BooleanKey.ExpandedCandidatesEmpty
import org.fcitx.fcitx5.android.input.bar.ExpandButtonStateMachine.TransitionEvent.ExpandedCandidatesUpdated
import org.fcitx.fcitx5.android.input.bar.KawaiiBarComponent
import org.fcitx.fcitx5.android.input.broadcast.InputBroadcastReceiver
import org.fcitx.fcitx5.android.input.candidates.CandidateViewHolder
import org.fcitx.fcitx5.android.input.candidates.expanded.decoration.FlexboxVerticalDecoration
import org.fcitx.fcitx5.android.input.candidates.horizontal.HorizontalCandidateMode.AlwaysFillWidth
import org.fcitx.fcitx5.android.input.candidates.horizontal.HorizontalCandidateMode.AutoFillWidth
import org.fcitx.fcitx5.android.input.candidates.horizontal.HorizontalCandidateMode.NeverFillWidth
import org.fcitx.fcitx5.android.input.dependency.UniqueViewComponent
import org.fcitx.fcitx5.android.input.dependency.context
import org.fcitx.fcitx5.android.input.dependency.fcitx
import org.fcitx.fcitx5.android.input.dependency.inputMethodService
import org.fcitx.fcitx5.android.input.dependency.inputView
import org.fcitx.fcitx5.android.input.dependency.theme
import org.fcitx.fcitx5.android.input.keyboard.TabletLayoutPolicy
import org.mechdancer.dependency.manager.must
import splitties.dimensions.dp
import kotlin.math.max

class HorizontalCandidateComponent :
    UniqueViewComponent<HorizontalCandidateComponent, RecyclerView>(), InputBroadcastReceiver {

    private val context by manager.context()
    private val service by manager.inputMethodService()
    private val fcitx by manager.fcitx()
    private val theme by manager.theme()
    private val inputView by manager.inputView()
    private val bar: KawaiiBarComponent by manager.must()

    private val keyboardPrefs = AppPrefs.getInstance().keyboard
    private val fillStyle by keyboardPrefs.horizontalCandidateStyle
    private val scrollableMode by keyboardPrefs.horizontalCandidateScrollable
    private val candidateItemWidthMode by keyboardPrefs.candidateItemWidth
    private val nineKeyHideCandidatePinyin by keyboardPrefs.nineKeyHideCandidatePinyin

    private var isNineKeyIme = false

    private fun configuredItemMinWidthPx(): Int {
        val isLargeScreen = TabletLayoutPolicy.isWideWindow(context.resources.configuration.screenWidthDp)
        return context.dp(candidateItemWidthMode.minWidthDp(isLargeScreen))
    }

    private fun shouldHidePurePinyinComment(): Boolean {
        if (!nineKeyHideCandidatePinyin) return false
        return isNineKeyIme ||
            fcitx.runImmediately { inputMethodEntryCached.uniqueName } == AutoLayoutPolicy.IME_NINE_KEY_PINYIN
    }
    private val maxSpanCountPref by lazy {
        keyboardPrefs.run {
            if (context.resources.configuration.orientation == Configuration.ORIENTATION_PORTRAIT)
                expandedCandidateGridSpanCount
            else
                expandedCandidateGridSpanCountLandscape
        }
    }

    private fun effectiveMaxSpanCount(): Int = TabletLayoutPolicy.candidateGridSpanCount(
        configuredSpan = maxSpanCountPref.getValue(),
        screenWidthDp = context.resources.configuration.screenWidthDp,
        mode = keyboardPrefs.tabletKeyboardLayout.getValue()
    )

    private var layoutMinWidth = 0
    private var layoutFlexGrow = 1f

    /**
     * (for [HorizontalCandidateMode.AutoFillWidth] in non-scrollable mode only)
     * Second layout pass is needed when:
     * [^1] total candidates count < maxSpanCount && [^2] RecyclerView cannot display all of them
     * In that case, displayed candidates should be stretched evenly (by setting flexGrow to 1.0f).
     */
    private var secondLayoutPassNeeded = false
    private var secondLayoutPassDone = false

    // Incremental paging state for horizontal scrolling mode
    private var candidateGeneration = 0L
    private var loadMoreJob: Job? = null
    private var isLoadingMore = false
    private var hasReachedEnd = true
    private var pendingFirstScreenRefresh = false

    // Since expanded candidate window is created once the expand button was clicked,
    // we need to replay the last offset
    private val _expandedCandidateOffset = MutableSharedFlow<Int>(
        replay = 1,
        onBufferOverflow = BufferOverflow.DROP_OLDEST
    )

    val expandedCandidateOffset = _expandedCandidateOffset.asSharedFlow()

    private fun refreshExpanded(childCount: Int) {
        _expandedCandidateOffset.tryEmit(childCount)
        val noMoreCandidates = if (adapter.total >= 0) {
            adapter.total <= childCount
        } else {
            hasReachedEnd && adapter.itemCount <= childCount
        }
        bar.expandButtonStateMachine.push(
            ExpandedCandidatesUpdated,
            ExpandedCandidatesEmpty to noMoreCandidates
        )
    }

    private fun maybeLoadMoreCandidates() {
        if (!scrollableMode || isLoadingMore || hasReachedEnd) return
        val lm = layoutManager as? LinearLayoutManager ?: return
        val itemCount = adapter.itemCount
        if (itemCount <= 0) return
        val lastVisible = lm.findLastVisibleItemPosition()
        if (lastVisible == RecyclerView.NO_POSITION || lastVisible < itemCount - LOAD_MORE_PREFETCH) {
            return
        }
        val expectedGen = candidateGeneration
        isLoadingMore = true
        loadMoreJob?.cancel()
        loadMoreJob = service.lifecycleScope.launch {
            val more = try {
                fcitx.runOnReady {
                    getCandidates(itemCount, LOAD_MORE_PAGE_SIZE)
                }
            } catch (_: Exception) {
                emptyArray()
            }
            if (expectedGen != candidateGeneration) return@launch
            isLoadingMore = false
            if (more.isEmpty()) {
                hasReachedEnd = true
                return@launch
            }
            adapter.appendCandidates(more)
            if (more.size < LOAD_MORE_PAGE_SIZE ||
                (adapter.total >= 0 && adapter.itemCount >= adapter.total)
            ) {
                hasReachedEnd = true
            }
        }
    }

    val adapter: HorizontalCandidateViewAdapter by lazy {
        object : HorizontalCandidateViewAdapter(theme, useFlexboxLayoutParams = !scrollableMode) {
            override fun onBindViewHolder(holder: CandidateViewHolder, position: Int) {
                super.onBindViewHolder(holder, position)
                if (scrollableMode) {
                    holder.itemView.minimumWidth = max(configuredItemMinWidthPx(), layoutMinWidth)
                } else {
                    holder.itemView.updateLayoutParams<FlexboxLayoutManager.LayoutParams> {
                        minWidth = max(configuredItemMinWidthPx(), layoutMinWidth)
                        flexGrow = layoutFlexGrow
                    }
                }
                holder.itemView.setOnClickListener {
                    fcitx.launchOnReady { it.select(holder.idx) }
                }
                holder.itemView.setOnLongClickListener {
                    inputView.showCandidateActionMenu(holder.idx, holder.candidate.text, holder.ui.root)
                    true
                }
            }

            override fun onViewRecycled(holder: CandidateViewHolder) {
                holder.itemView.setOnClickListener(null)
                holder.itemView.setOnLongClickListener(null)
                super.onViewRecycled(holder)
            }
        }
    }

    val layoutManager: RecyclerView.LayoutManager by lazy {
        if (scrollableMode) {
            object : LinearLayoutManager(context, RecyclerView.HORIZONTAL, false) {
                override fun onLayoutCompleted(state: RecyclerView.State) {
                    super.onLayoutCompleted(state)
                    if (pendingFirstScreenRefresh) {
                        pendingFirstScreenRefresh = false
                        val completelyVisible = findLastCompletelyVisibleItemPosition()
                        val visibleCount = when {
                            itemCount == 0 -> 0
                            completelyVisible >= 0 -> completelyVisible + 1
                            else -> max(1, findLastVisibleItemPosition() + 1)
                        }.coerceAtMost(itemCount)
                        refreshExpanded(visibleCount)
                    }
                    maybeLoadMoreCandidates()
                }
            }
        } else {
            object : FlexboxLayoutManager(context) {
                override fun canScrollVertically() = false
                override fun canScrollHorizontally() = false
                override fun onLayoutCompleted(state: RecyclerView.State) {
                    super.onLayoutCompleted(state)
                    val cnt = this.childCount
                    if (secondLayoutPassNeeded) {
                        if (cnt < adapter.itemCount) {
                            // [^2] RecyclerView can't display all candidates
                            // update LayoutParams in onLayoutCompleted would trigger another
                            // onLayoutCompleted, skip the second one to avoid infinite loop
                            if (secondLayoutPassDone) return
                            secondLayoutPassDone = true
                            for (i in 0 until cnt) {
                                getChildAt(i)!!.updateLayoutParams<LayoutParams> {
                                    flexGrow = 1f
                                }
                            }
                        } else {
                            secondLayoutPassNeeded = false
                        }
                    }
                    refreshExpanded(cnt)
                }
            }
        }
    }

    private val dividerDrawable by lazy {
        ShapeDrawable(RectShape()).apply {
            val intrinsicSize = max(1, context.dp(1))
            intrinsicWidth = intrinsicSize
            intrinsicHeight = intrinsicSize
            paint.color = theme.dividerColor
        }
    }

    override val view by lazy {
        object : RecyclerView(context) {
            override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
                super.onSizeChanged(w, h, oldw, oldh)
                if (!scrollableMode && fillStyle == AutoFillWidth) {
                    val maxSpanCount = effectiveMaxSpanCount()
                    layoutMinWidth = w / maxSpanCount - dividerDrawable.intrinsicWidth
                }
            }

            override fun onDetachedFromWindow() {
                candidateGeneration++
                loadMoreJob?.cancel()
                loadMoreJob = null
                isLoadingMore = false
                super.onDetachedFromWindow()
            }
        }.apply {
            id = R.id.candidate_view
            itemAnimator = null
            overScrollMode = RecyclerView.OVER_SCROLL_IF_CONTENT_SCROLLS
            adapter = this@HorizontalCandidateComponent.adapter
            layoutManager = this@HorizontalCandidateComponent.layoutManager
            addItemDecoration(FlexboxVerticalDecoration(dividerDrawable))
            if (scrollableMode) {
                addOnScrollListener(object : RecyclerView.OnScrollListener() {
                    override fun onScrolled(recyclerView: RecyclerView, dx: Int, dy: Int) {
                        if (dx != 0) {
                            maybeLoadMoreCandidates()
                        }
                    }
                })
            }
        }
    }

    override fun onImeUpdate(ime: InputMethodEntry) {
        isNineKeyIme = ime.uniqueName == AutoLayoutPolicy.IME_NINE_KEY_PINYIN
        adapter.hidePurePinyinComment = shouldHidePurePinyinComment()
    }

    override fun onCandidateUpdate(data: FcitxEvent.CandidateListEvent.Data) {
        adapter.hidePurePinyinComment = shouldHidePurePinyinComment()
        val candidates = data.candidates
        val total = data.total
        val maxSpanCount = effectiveMaxSpanCount()
        val baseMinWidth = configuredItemMinWidthPx()
        candidateGeneration++
        loadMoreJob?.cancel()
        loadMoreJob = null
        isLoadingMore = false
        hasReachedEnd = candidates.isEmpty() || (total >= 0 && candidates.size >= total)
        pendingFirstScreenRefresh = true

        if (scrollableMode) {
            layoutMinWidth = when (fillStyle) {
                NeverFillWidth -> baseMinWidth
                AutoFillWidth -> {
                    if (view.width > 0 && candidates.isNotEmpty() && candidates.size < maxSpanCount && hasReachedEnd) {
                        max(baseMinWidth, view.width / candidates.size - dividerDrawable.intrinsicWidth)
                    } else {
                        baseMinWidth
                    }
                }
                AlwaysFillWidth -> {
                    val count = max(1, minOf(candidates.size, maxSpanCount))
                    if (view.width > 0) {
                        max(baseMinWidth, view.width / count - dividerDrawable.intrinsicWidth)
                    } else {
                        baseMinWidth
                    }
                }
            }
            adapter.updateCandidates(candidates, total)
            view.scrollToPosition(0)
            if (candidates.isEmpty()) {
                pendingFirstScreenRefresh = false
                refreshExpanded(0)
            }
            return
        }

        when (fillStyle) {
            NeverFillWidth -> {
                layoutMinWidth = baseMinWidth
                layoutFlexGrow = 0f
                secondLayoutPassNeeded = false
            }
            AutoFillWidth -> {
                layoutMinWidth = max(baseMinWidth, view.width / maxSpanCount - dividerDrawable.intrinsicWidth)
                layoutFlexGrow = if (candidates.size < maxSpanCount) 0f else 1f
                // [^1] total candidates count < maxSpanCount
                secondLayoutPassNeeded = candidates.size < maxSpanCount
                secondLayoutPassDone = false
            }
            AlwaysFillWidth -> {
                layoutMinWidth = baseMinWidth
                layoutFlexGrow = 1f
                secondLayoutPassNeeded = false
            }
        }
        adapter.updateCandidates(candidates, total)
        // not sure why empty candidates won't trigger `FlexboxLayoutManager#onLayoutCompleted()`
        if (candidates.isEmpty()) {
            refreshExpanded(0)
        }
    }

    companion object {
        private const val LOAD_MORE_PAGE_SIZE = 32
        private const val LOAD_MORE_PREFETCH = 6
    }
}
