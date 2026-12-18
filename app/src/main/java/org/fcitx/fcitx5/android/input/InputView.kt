/*
 * SPDX-License-Identifier: LGPL-2.1-or-later
 * SPDX-FileCopyrightText: Copyright 2021-2025 Fcitx5 for Android Contributors
 */

package org.fcitx.fcitx5.android.input

import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import android.annotation.SuppressLint
import android.content.res.Configuration
import android.graphics.Point
import android.os.Build
import android.view.View
import android.view.WindowInsets
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InlineSuggestionsResponse
import android.widget.ImageView
import androidx.annotation.Keep
import androidx.annotation.RequiresApi
import androidx.core.view.updateLayoutParams
import org.fcitx.fcitx5.android.core.CapabilityFlags
import org.fcitx.fcitx5.android.core.FcitxEvent
import org.fcitx.fcitx5.android.daemon.FcitxConnection
import org.fcitx.fcitx5.android.data.keyboard.CustomKeyboardLayoutManager
import org.fcitx.fcitx5.android.data.prefs.AppPrefs
import org.fcitx.fcitx5.android.data.prefs.ManagedPreferenceProvider
import org.fcitx.fcitx5.android.data.theme.Theme
import org.fcitx.fcitx5.android.data.theme.ThemeManager
import org.fcitx.fcitx5.android.input.bar.KawaiiBarComponent
import org.fcitx.fcitx5.android.input.broadcast.InputBroadcaster
import org.fcitx.fcitx5.android.input.broadcast.PreeditEmptyStateComponent
import org.fcitx.fcitx5.android.input.broadcast.PunctuationComponent
import org.fcitx.fcitx5.android.input.broadcast.ReturnKeyDrawableComponent
import org.fcitx.fcitx5.android.input.candidates.horizontal.HorizontalCandidateComponent
import org.fcitx.fcitx5.android.input.keyboard.CommonKeyActionListener
import org.fcitx.fcitx5.android.input.keyboard.KeyboardHeightPercentBase.DisplayMetrics
import org.fcitx.fcitx5.android.input.keyboard.KeyboardHeightPercentBase.RealSize
import org.fcitx.fcitx5.android.input.keyboard.KeyboardWindow
import org.fcitx.fcitx5.android.input.keyboard.TabletLayoutPolicy
import org.fcitx.fcitx5.android.input.picker.emojiPicker
import org.fcitx.fcitx5.android.input.picker.emoticonPicker
import org.fcitx.fcitx5.android.input.picker.symbolPicker
import org.fcitx.fcitx5.android.input.popup.PopupComponent
import org.fcitx.fcitx5.android.input.preedit.PreeditComponent
import org.fcitx.fcitx5.android.input.wm.InputWindowManager
import org.fcitx.fcitx5.android.utils.unset
import org.fcitx.fcitx5.android.utils.windowManager
import org.mechdancer.dependency.DynamicScope
import org.mechdancer.dependency.manager.wrapToUniqueComponent
import org.mechdancer.dependency.plusAssign
import splitties.dimensions.dp
import splitties.views.dsl.constraintlayout.above
import splitties.views.dsl.constraintlayout.below
import splitties.views.dsl.constraintlayout.bottomOfParent
import splitties.views.dsl.constraintlayout.centerHorizontally
import splitties.views.dsl.constraintlayout.centerVertically
import splitties.views.dsl.constraintlayout.constraintLayout
import splitties.views.dsl.constraintlayout.endOfParent
import splitties.views.dsl.constraintlayout.endToStartOf
import splitties.views.dsl.constraintlayout.lParams
import splitties.views.dsl.constraintlayout.startOfParent
import splitties.views.dsl.constraintlayout.startToEndOf
import splitties.views.dsl.constraintlayout.topOfParent
import splitties.views.dsl.core.add
import splitties.views.dsl.core.imageView
import splitties.views.dsl.core.matchParent
import splitties.views.dsl.core.view
import splitties.views.dsl.core.wrapContent
import splitties.views.imageDrawable
import timber.log.Timber

@SuppressLint("ViewConstructor")
class InputView(
    service: FcitxInputMethodService,
    fcitx: FcitxConnection,
    theme: Theme
) : BaseInputView(service, fcitx, theme) {

    private val keyBorder by ThemeManager.prefs.keyBorder

    private val customBackground = imageView {
        scaleType = ImageView.ScaleType.CENTER_CROP
    }

    private val placeholderOnClickListener = OnClickListener { }

    // use clickable view as padding, so MotionEvent can be split to padding view and keyboard view
    private val leftPaddingSpace = view(::View) {
        setOnClickListener(placeholderOnClickListener)
    }
    private val rightPaddingSpace = view(::View) {
        setOnClickListener(placeholderOnClickListener)
    }
    private val bottomPaddingSpace = view(::View) {
        // height as keyboardBottomPadding
        // bottomMargin as WindowInsets (Navigation Bar) offset
        setOnClickListener(placeholderOnClickListener)
    }

    private val scope = DynamicScope()
    private val broadcaster = InputBroadcaster()
    private val popup = PopupComponent()
    private val punctuation = PunctuationComponent()
    private val returnKeyDrawable = ReturnKeyDrawableComponent()
    private val preeditEmptyState = PreeditEmptyStateComponent()
    private val preedit = PreeditComponent()
    private val commonKeyActionListener = CommonKeyActionListener()
    private val windowManager = InputWindowManager()
    private val kawaiiBar = KawaiiBarComponent()
    private val horizontalCandidate = HorizontalCandidateComponent()
    private val keyboardWindow = KeyboardWindow()
    internal val offline = org.fcitx.fcitx5.android.input.keyboard.OfflineTyping(
        this, keyboardWindow::displayDouble, horizontalCandidate::updateCorrections
    )
    private val symbolPicker = symbolPicker()
    private val emojiPicker = emojiPicker()
    private val emoticonPicker = emoticonPicker()

    private fun setupScope() {
        scope += this@InputView.wrapToUniqueComponent()
        scope += service.wrapToUniqueComponent()
        scope += fcitx.wrapToUniqueComponent()
        scope += theme.wrapToUniqueComponent()
        scope += themedContext.wrapToUniqueComponent()
        scope += broadcaster
        scope += popup
        scope += punctuation
        scope += returnKeyDrawable
        scope += preeditEmptyState
        scope += preedit
        scope += commonKeyActionListener
        scope += windowManager
        scope += kawaiiBar
        scope += horizontalCandidate
        broadcaster.onScopeSetupFinished(scope)
    }

    private val keyboardPrefs = AppPrefs.getInstance().keyboard

    private val focusChangeResetKeyboard by keyboardPrefs.focusChangeResetKeyboard

    private val keyboardHeightPercent = keyboardPrefs.keyboardHeightPercent
    private val keyboardHeightPercentLandscape = keyboardPrefs.keyboardHeightPercentLandscape
    private val keyboardSidePadding = keyboardPrefs.keyboardSidePadding
    private val keyboardSidePaddingLandscape = keyboardPrefs.keyboardSidePaddingLandscape
    private val keyboardBottomPadding = keyboardPrefs.keyboardBottomPadding
    private val keyboardBottomPaddingLandscape = keyboardPrefs.keyboardBottomPaddingLandscape
    private val tabletKeyboardLayout = keyboardPrefs.tabletKeyboardLayout
    private val tabletCompactDock = keyboardPrefs.tabletCompactDock
    private val tabletNineKeyMode = keyboardPrefs.tabletNineKeyMode
    private val tabletNineKeyDock = keyboardPrefs.tabletNineKeyDock
    private val tabletNineKeyWidthDp = keyboardPrefs.tabletNineKeyWidthDp
    private val tabletSplitWidthMode = keyboardPrefs.tabletSplitWidthMode
    private val splitCommaPeriodBottom = keyboardPrefs.splitCommaPeriodBottom
    private val splitMiddleRedundantKeys = keyboardPrefs.splitMiddleRedundantKeys
    private val showNumberRowOnTextKeyboard = keyboardPrefs.showNumberRowOnTextKeyboard
    private val bottomRowLayoutPreset = keyboardPrefs.bottomRowLayoutPreset
    private val candidateBarHeight = keyboardPrefs.candidateBarHeight
    private val candidateBarFontSize = keyboardPrefs.candidateBarFontSize

    private val advancedPrefs = AppPrefs.getInstance().advanced
    private val keyboardHeightPercentBase = advancedPrefs.keyboardHeightPercentBase

    private val keyboardSizePrefs = listOf(
        keyboardHeightPercent,
        keyboardHeightPercentLandscape,
        keyboardSidePadding,
        keyboardSidePaddingLandscape,
        keyboardBottomPadding,
        keyboardBottomPaddingLandscape,
        keyboardPrefs.keyboardFlushBottom,
        tabletKeyboardLayout,
        tabletCompactDock,
        tabletNineKeyMode,
        tabletNineKeyDock,
        tabletNineKeyWidthDp,
        tabletSplitWidthMode,
        splitCommaPeriodBottom,
        splitMiddleRedundantKeys,
        showNumberRowOnTextKeyboard,
        bottomRowLayoutPreset,
        candidateBarHeight,
        candidateBarFontSize,
        keyboardHeightPercentBase,
    )

    private var lastLeftPadding = -1
    private var lastRightPadding = -1
    private var isKeyboardViewReady = false
    private var sideInsetLeft = 0
    private var sideInsetRight = 0
    internal var bottomSafeArea = 0
        private set
    private val insetPosition = IntArray(2)
    private var lastInsets: WindowInsetsCompat? = null
    private val refreshInsets = Runnable { applySafeArea() }

    // Some devices fit the input area before delivering the insets. Only reserve
    // the portion of a system bar that actually intersects this view.
    private fun applySafeArea() {
        if (!isAttachedToWindow || !isKeyboardViewReady) return
        val insets = ViewCompat.getRootWindowInsets(this) ?: lastInsets ?: return
        val edges = insets.getInsets(
            WindowInsetsCompat.Type.navigationBars() or WindowInsetsCompat.Type.displayCutout()
        )
        val measured = width > 0 && height > 0
        if (measured) getLocationInWindow(insetPosition)
        val consumedBottom = if (measured) rootView.height - height - insetPosition[1] else 0
        val nextBottom = if (ignoreSystemWindowInsets) 0 else
            insets.keyboardBottom(keyboardFlushBottom, imeButtonStripHeight(), consumedBottom)
        val nextLeft = if (ignoreSystemWindowInsets) 0 else
            KeyboardInsets.side(edges.left, if (measured) insetPosition[0] else 0, 0, false)
        val nextRight = if (ignoreSystemWindowInsets) 0 else
            KeyboardInsets.side(edges.right, if (measured) rootView.width - width - insetPosition[0] else 0, 0, false)
        val sidesChanged = sideInsetLeft != nextLeft || sideInsetRight != nextRight
        val bottomChanged = bottomSafeArea != nextBottom
        sideInsetLeft = nextLeft
        sideInsetRight = nextRight
        bottomSafeArea = nextBottom
        if (sidesChanged || floating.enabled && bottomChanged) updateKeyboardSize()
        else if (bottomChanged) updateBottomSpace(false)
    }

    private fun updateBottomSpace(isFloating: Boolean) {
        val lp = bottomPaddingSpace.layoutParams as? LayoutParams ?: return
        val padding = if (isFloating) 0 else keyboardBottomPaddingPx
        val margin = if (isFloating) 0 else bottomSafeArea
        if (lp.height != padding || lp.bottomMargin != margin) {
            lp.height = padding
            lp.bottomMargin = margin
            bottomPaddingSpace.layoutParams = lp
        }
    }

    internal fun refreshSystemBars() {
        removeCallbacks(refreshInsets)
        post(refreshInsets)
    }

    private fun effectiveCandidateBarHeightDp(): Int {
        val configured = candidateBarHeight.getValue()
        val fontMinHeight = kotlin.math.ceil(candidateBarFontSize.getValue() * 1.65f + 8f).toInt()
        return maxOf(configured, fontMinHeight).coerceAtMost(68)
    }

    private fun computeKeyboardGeometry(): TabletLayoutPolicy.KeyboardGeometry {
        val baseType = keyboardHeightPercentBase.getValue()
        val displayMetrics = resources.displayMetrics
        val config = resources.configuration
        val baseHeight = when (baseType) {
            DisplayMetrics -> displayMetrics.heightPixels
            RealSize -> Point().also {
                @Suppress("DEPRECATION")
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    context.display
                } else {
                    context.windowManager.defaultDisplay
                }.getRealSize(it)
            }.y
        }
        val landscape = config.orientation == Configuration.ORIENTATION_LANDSCAPE
        val percent = (if (landscape) keyboardHeightPercentLandscape else keyboardHeightPercent).getValue()
        val sidePaddingDp = (if (landscape) keyboardSidePaddingLandscape else keyboardSidePadding).getValue()
        val availableWidthPx = if (width > 0) width else displayMetrics.widthPixels
        val geometry = TabletLayoutPolicy.computeGeometry(
            mode = tabletKeyboardLayout.getValue(),
            dock = tabletCompactDock.getValue(),
            screenWidthPx = availableWidthPx,
            baseHeightPx = baseHeight,
            density = displayMetrics.density,
            smallestScreenWidthDp = config.smallestScreenWidthDp,
            screenWidthDp = config.screenWidthDp,
            screenHeightDp = config.screenHeightDp,
            orientation = config.orientation,
            heightPercent = percent,
            userSidePaddingDp = sidePaddingDp,
            isCompactPreferredKeyboard = keyboardWindow.isCompactPreferredLayout,
            isSplitCapableKeyboard = keyboardWindow.isSplitCapableLayout,
            nineKeyMode = tabletNineKeyMode.getValue(),
            nineKeyDock = tabletNineKeyDock.getValue(),
            nineKeyWidthDp = tabletNineKeyWidthDp.getValue(),
            splitEdgeToEdge = true
        )
        Timber.d(
            "computeKeyboardGeometry: baseType=%s, base=%d, percent=%d, h=%d, l=%d, r=%d, split=%b, large=%b",
            baseType, baseHeight, percent, geometry.heightPx, geometry.leftPaddingPx,
            geometry.rightPaddingPx, geometry.useSplitTextLayout, geometry.isLargeScreenActive
        )
        return geometry
    }

    private val keyboardBottomPaddingPx: Int
        get() {
            val value = when (resources.configuration.orientation) {
                Configuration.ORIENTATION_LANDSCAPE -> keyboardBottomPaddingLandscape
                else -> keyboardBottomPadding
            }.getValue()
            return dp(value)
        }

    @Keep
    private val onKeyboardSizeChangeListener = ManagedPreferenceProvider.OnChangeListener { key ->
        if (key == keyboardPrefs.showKeyAltSymbols.key) keyboardWindow.refreshLegends()
        if (keyboardSizePrefs.any { it.key == key }) {
            keyboardWindow.discardPreviousLayout()
            updateKeyboardSize()
        }
    }

    @Keep
    private val onCustomLayoutChangeListener = CustomKeyboardLayoutManager.OnLayoutChangeListener {
        post { updateKeyboardSize() }
    }

    private val floating = FloatingKeyboard(this) { updateKeyboardSize() }
    val floatingBounds get() = floating.bounds

    val keyboardView: View

    init {
        // MUST call before any operation
        keyboardWindow.offline = offline
        setupScope()

        // onStartHandleFcitxEvent restores status and punctuation together from
        // the same cached IME, including when the input view is recreated.
        // make sure KeyboardWindow's view has been created before it receives any broadcast
        windowManager.addEssentialWindow(keyboardWindow, createView = true)
        windowManager.addEssentialWindow(symbolPicker)
        windowManager.addEssentialWindow(emojiPicker)
        windowManager.addEssentialWindow(emoticonPicker)
        // show KeyboardWindow by default
        windowManager.attachWindow(KeyboardWindow)

        broadcaster.onImeUpdate(fcitx.runImmediately { inputMethodEntryCached })

        customBackground.imageDrawable = ThemeManager.resolveBackgroundDrawable(
            theme,
            keyBorder,
            advanceShow = false
        )

        keyboardView = constraintLayout {
            // allow MotionEvent to be delivered to keyboard while pressing on padding views.
            // although it should be default for apps targeting Honeycomb (3.0, API 11) and higher,
            // but it's not the case on some devices ... just set it here
            isMotionEventSplittingEnabled = true
            add(customBackground, lParams {
                centerVertically()
                centerHorizontally()
            })
            add(kawaiiBar.view, lParams(matchParent, dp(effectiveCandidateBarHeightDp())) {
                topOfParent()
                centerHorizontally()
            })
            add(offline.strip, lParams(matchParent, dp(effectiveCandidateBarHeightDp())) {
                topOfParent()
                centerHorizontally()
            })
            add(leftPaddingSpace, lParams {
                below(kawaiiBar.view)
                startOfParent()
                bottomOfParent()
            })
            add(rightPaddingSpace, lParams {
                below(kawaiiBar.view)
                endOfParent()
                bottomOfParent()
            })
            add(windowManager.view, lParams {
                below(kawaiiBar.view)
                above(bottomPaddingSpace)
                /**
                 * set start and end constrain in [updateKeyboardSize]
                 */
            })
            add(bottomPaddingSpace, lParams {
                startToEndOf(leftPaddingSpace)
                endToStartOf(rightPaddingSpace)
                bottomOfParent()
            })
        }

        isKeyboardViewReady = true
        keyboardWindow.onLayoutGeometryMayHaveChanged = { updateKeyboardSize() }
        kawaiiBar.onToggleFloating = { floating.toggle() }

        add(preedit.ui.root, lParams(matchParent, wrapContent) {
            above(keyboardView)
            centerHorizontally()
        })
        add(keyboardView, lParams(matchParent, wrapContent) {
            centerHorizontally()
            bottomOfParent()
        })
        add(floating.grip, lParams(matchParent, floating.gripHeight) {
            above(keyboardView)
            centerHorizontally()
        })
        updateKeyboardSize()
        add(popup.root, lParams(matchParent, matchParent) {
            centerVertically()
            centerHorizontally()
        })

        keyboardPrefs.registerOnChangeListener(onKeyboardSizeChangeListener)
        advancedPrefs.registerOnChangeListener(onKeyboardSizeChangeListener)
        CustomKeyboardLayoutManager.addOnChangeListener(onCustomLayoutChangeListener)
    }

    private fun updateKeyboardSize() {
        if (!isKeyboardViewReady) return
        val barHeight = dp(effectiveCandidateBarHeightDp())
        val box = floating.measure(barHeight)
        val docked = computeKeyboardGeometry()
        val geometry = if (box == null) docked else docked.copy(
            heightPx = (box.height - barHeight - floating.gripHeight).coerceAtLeast(1),
            useSplitTextLayout = false, useNineKeyDualLayout = false,
            isLargeScreenActive = false, leftPaddingPx = 0, rightPaddingPx = 0
        )
        val targetWidth = box?.width ?: matchParent
        listOf(keyboardView, preedit.ui.root, floating.grip).forEach { child ->
            if (child.layoutParams != null && child.layoutParams.width != targetWidth) {
                child.updateLayoutParams { width = targetWidth }
            }
        }
        keyboardWindow.updateLayoutOptions(
            splitEnabled = geometry.useSplitTextLayout,
            nineKeyDualEnabled = geometry.useNineKeyDualLayout
        )
        kawaiiBar.updateTabletLayoutButtonVisibility(geometry.isLargeScreenActive)
        if (offline.strip.layoutParams?.height != barHeight) {
            offline.strip.updateLayoutParams { height = barHeight }
        }
        if (kawaiiBar.view.layoutParams?.height != barHeight) {
            kawaiiBar.view.updateLayoutParams { height = barHeight }
        }
        if (windowManager.view.layoutParams?.height != geometry.heightPx) {
            windowManager.view.updateLayoutParams { height = geometry.heightPx }
        }
        updateBottomSpace(box != null)
        val leftPad = KeyboardInsets.side(sideInsetLeft, 0, geometry.leftPaddingPx, box != null)
        val rightPad = KeyboardInsets.side(sideInsetRight, 0, geometry.rightPaddingPx, box != null)
        // The old constraints still apply to the same window when just the
        // language changes. Reassigning them triggers a second traversal.
        if (leftPad == lastLeftPadding && rightPad == lastRightPadding) return
        if (leftPad == 0 && rightPad == 0) {
            // hide side padding space views when unnecessary
            leftPaddingSpace.visibility = GONE
            rightPaddingSpace.visibility = GONE
            if (windowManager.view.layoutParams is LayoutParams) {
                windowManager.view.updateLayoutParams<LayoutParams> {
                    startToEnd = unset
                    endToStart = unset
                    startOfParent()
                    endOfParent()
                }
            }
        } else {
            leftPaddingSpace.visibility = if (leftPad > 0) VISIBLE else GONE
            rightPaddingSpace.visibility = if (rightPad > 0) VISIBLE else GONE
            if (leftPaddingSpace.layoutParams != null) {
                leftPaddingSpace.updateLayoutParams {
                    width = leftPad
                }
            }
            if (rightPaddingSpace.layoutParams != null) {
                rightPaddingSpace.updateLayoutParams {
                    width = rightPad
                }
            }
            if (windowManager.view.layoutParams is LayoutParams) {
                windowManager.view.updateLayoutParams<LayoutParams> {
                    if (leftPad > 0) {
                        startToStart = unset
                        startToEndOf(leftPaddingSpace)
                    } else {
                        startToEnd = unset
                        startOfParent()
                    }
                    if (rightPad > 0) {
                        endToEnd = unset
                        endToStartOf(rightPaddingSpace)
                    } else {
                        endToStart = unset
                        endOfParent()
                    }
                }
            }
        }
        preedit.ui.root.setPadding(leftPad, 0, rightPad, 0)
        kawaiiBar.view.setPadding(leftPad, 0, rightPad, 0)
        if (windowManager.view.layoutParams is LayoutParams) {
            lastLeftPadding = leftPad
            lastRightPadding = rightPad
        }
    }

    fun finishEditor() {
        keyboardWindow.finishEditor()
        offline.finish()
    }

    fun onScreenConfigChanged() {
        keyboardWindow.discardPreviousLayout()
        updateKeyboardSize()
    }

    override fun onLayout(changed: Boolean, left: Int, top: Int, right: Int, bottom: Int) {
        super.onLayout(changed, left, top, right, bottom)
        floating.position(keyboardView, preedit.ui.root)
        if (changed) refreshSystemBars()
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        if ((w != oldw || h != oldh) && w > 0 && h > 0) {
            post { updateKeyboardSize() }
        }
    }

    override fun onApplyWindowInsets(insets: WindowInsets): WindowInsets {
        lastInsets = WindowInsetsCompat.toWindowInsetsCompat(insets)
        // The decor navigation frame is laid out after the IME on some ROMs.
        applySafeArea()
        refreshSystemBars()
        return insets
    }

    /**
     * called when [InputView] is about to show, or restart
     */
    fun startInput(info: EditorInfo, capFlags: CapabilityFlags, restarting: Boolean = false) {
        if (!restarting && theme is Theme.Custom && theme.allBackgroundImages().size > 1) {
            customBackground.imageDrawable = ThemeManager.resolveBackgroundDrawable(
                theme,
                keyBorder,
                advanceShow = true
            )
        }
        broadcaster.onStartInput(info, capFlags)
        returnKeyDrawable.updateDrawableOnEditorInfo(info)
        if (org.fcitx.fcitx5.android.input.keyboard.TrialKeyboard.takeHandwriting(info)) {
            windowManager.attachWindow(org.fcitx.fcitx5.android.input.handwriting.HandwritingWindow())
        } else if (focusChangeResetKeyboard || !restarting) {
            windowManager.attachWindow(KeyboardWindow)
        }
    }

    override fun onStartHandleFcitxEvent() {
        val inputPanelData = fcitx.runImmediately { inputPanelCached }
        val inputMethodEntry = fcitx.runImmediately { inputMethodEntryCached }
        val statusAreaActions = fcitx.runImmediately { statusAreaActionsCached }
        arrayOf(
            FcitxEvent.InputPanelEvent(inputPanelData),
            FcitxEvent.IMChangeEvent(inputMethodEntry),
            FcitxEvent.StatusAreaEvent(
                FcitxEvent.StatusAreaEvent.Data(statusAreaActions, inputMethodEntry)
            )
        ).forEach { handleFcitxEvent(it) }
    }

    override fun handleFcitxEvent(it: FcitxEvent<*>) {
        when (it) {
            is FcitxEvent.CandidateListEvent -> {
                offline.nativeCandidates(it.data.candidates.take(20).map { word -> word.text })
                broadcaster.onCandidateUpdate(it.data)
            }
            is FcitxEvent.CommitStringEvent -> offline.nativeCleared()
            is FcitxEvent.ClientPreeditEvent -> {
                preeditEmptyState.updatePreeditEmptyState(clientPreedit = it.data)
                broadcaster.onClientPreeditUpdate(it.data)
            }
            is FcitxEvent.InputPanelEvent -> {
                preeditEmptyState.updatePreeditEmptyState(preedit = it.data.preedit)
                broadcaster.onInputPanelUpdate(it.data)
            }
            is FcitxEvent.IMChangeEvent -> {
                broadcaster.onImeUpdate(it.data)
            }
            is FcitxEvent.StatusAreaEvent -> {
                punctuation.updatePunctuationMapping(it.data.actions, it.data.im.languageCode)
                broadcaster.onStatusAreaUpdate(it.data.actions)
                broadcaster.onImeUpdate(it.data.im)
            }
            else -> {}
        }
    }

    fun updateSelection(start: Int, end: Int) {
        broadcaster.onSelectionUpdate(start, end)
    }

    fun showClearUndoBanner() {
        kawaiiBar.showUndoClearBanner()
    }

    fun dismissClearUndoBanner() {
        kawaiiBar.dismissUndoClearBanner(discardSnapshot = false)
    }

    @RequiresApi(Build.VERSION_CODES.R)
    fun handleInlineSuggestions(response: InlineSuggestionsResponse): Boolean {
        return kawaiiBar.handleInlineSuggestions(response)
    }

    override fun onDetachedFromWindow() {
        removeCallbacks(refreshInsets)
        punctuation.cancelPending()
        finishEditor()
        kawaiiBar.onToggleFloating = null
        keyboardWindow.onLayoutGeometryMayHaveChanged = null
        CustomKeyboardLayoutManager.removeOnChangeListener(onCustomLayoutChangeListener)
        advancedPrefs.unregisterOnChangeListener(onKeyboardSizeChangeListener)
        keyboardPrefs.unregisterOnChangeListener(onKeyboardSizeChangeListener)
        // clear DynamicScope, implies that InputView should not be attached again after detached.
        scope.clear()
        super.onDetachedFromWindow()
    }

}
