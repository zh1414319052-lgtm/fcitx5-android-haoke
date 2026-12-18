/*
 * SPDX-License-Identifier: LGPL-2.1-or-later
 * SPDX-FileCopyrightText: Copyright 2021-2023 Fcitx5 for Android Contributors
 */
package org.fcitx.fcitx5.android.input.keyboard

import android.annotation.SuppressLint
import android.content.Context
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.Rect
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.Drawable
import android.graphics.drawable.InsetDrawable
import android.graphics.drawable.RippleDrawable
import android.graphics.drawable.StateListDrawable
import android.util.TypedValue
import android.view.MotionEvent
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import androidx.annotation.ColorInt
import androidx.annotation.DrawableRes
import androidx.annotation.FloatRange
import androidx.constraintlayout.widget.ConstraintLayout
import org.fcitx.fcitx5.android.R
import org.fcitx.fcitx5.android.data.prefs.AppPrefs
import org.fcitx.fcitx5.android.data.theme.Theme
import org.fcitx.fcitx5.android.data.theme.ThemeManager
import org.fcitx.fcitx5.android.data.theme.ThemePrefs.PunctuationPosition
import org.fcitx.fcitx5.android.input.AutoScaleTextView
import org.fcitx.fcitx5.android.input.keyboard.KeyDef.Appearance.Border
import org.fcitx.fcitx5.android.input.keyboard.KeyDef.Appearance.Variant
import org.fcitx.fcitx5.android.utils.alpha
import org.fcitx.fcitx5.android.utils.styledFloat
import splitties.dimensions.dp
import splitties.views.dsl.constraintlayout.constraintLayout
import splitties.views.dsl.constraintlayout.lParams
import splitties.views.dsl.core.add
import splitties.views.dsl.core.imageView
import splitties.views.dsl.core.lParams
import splitties.views.dsl.core.matchParent
import splitties.views.dsl.core.view
import splitties.views.dsl.core.wrapContent
import splitties.views.imageResource
import splitties.views.padding
import kotlin.math.min
import kotlin.math.roundToInt

abstract class KeyView(ctx: Context, val theme: Theme, val def: KeyDef.Appearance) :
    CustomGestureView(ctx) {

    val bordered: Boolean
    val borderStroke: Boolean
    val rippled: Boolean
    val radius: Float
    private val requestedX: Int
    private val requestedY: Int
    var hMargin: Int
        private set
    var vMargin: Int
        private set

    init {
        val prefs = ThemeManager.prefs
        bordered = prefs.keyBorder.getValue()
        borderStroke = prefs.keyBorderStroke.getValue()
        rippled = prefs.keyRippleEffect.getValue()
        radius = dp(prefs.keyRadius.getValue().toFloat())
        val landscape = resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
        val hMarginPref =
            if (landscape) prefs.keyHorizontalMarginLandscape else prefs.keyHorizontalMargin
        val vMarginPref =
            if (landscape) prefs.keyVerticalMarginLandscape else prefs.keyVerticalMargin
        requestedX = if (def.margin) dp(hMarginPref.getValue()) else 0
        requestedY = if (def.margin) dp(vMarginPref.getValue()) else 0
        hMargin = requestedX
        vMargin = requestedY
    }

    private val cachedLocation = intArrayOf(0, 0)
    private val cachedBounds = Rect()
    private var boundsValid = false
    val bounds: Rect
        get() = cachedBounds.also {
            if (!boundsValid) updateBounds()
        }

    /**
     * KeyView content left margin, in percentage of parent width
     */
    @FloatRange(0.0, 1.0)
    var layoutMarginLeft = 0f

    /**
     * KeyView content right margin, in percentage of parent width
     */
    @FloatRange(0.0, 1.0)
    var layoutMarginRight = 0f

    /**
     * [KeyView] contains 2 parts: `TouchEventView` and `AppearanceView`.
     *
     * `TouchEventView` is the outer [CustomGestureView] that handles touch events.
     *
     * `AppearanceView` in the inner [ConstraintLayout], it can be smaller than its parent,
     * and holds the [bounds] for popup.
     */
    protected val appearanceView = constraintLayout {
        // sync any state from parent
        isDuplicateParentStateEnabled = true
    }

    init {
        // trigger setEnabled(true)
        isEnabled = true
        isClickable = true
        isHapticFeedbackEnabled = false
        if (def.viewId > 0) {
            id = def.viewId
        }
        applyFace()
        add(appearanceView, lParams(matchParent, matchParent))
    }

    private fun applyFace() {
        if ((bordered && def.border != Border.Off) || def.border == Border.On) {
            val bkgColor = when (def.variant) {
                Variant.Normal, Variant.AltForeground -> theme.keyBackgroundColor
                Variant.Alternative -> theme.altKeyBackgroundColor
                Variant.Accent -> theme.accentKeyBackgroundColor
            }
            val borderOrShadowWidth = dp(1)
            // background: key border
            appearanceView.background = if (borderStroke) borderedKeyBackgroundDrawable(
                bkgColor, theme.keyShadowColor,
                radius, borderOrShadowWidth, hMargin, vMargin
            ) else shadowedKeyBackgroundDrawable(
                bkgColor, theme.keyShadowColor,
                radius, borderOrShadowWidth, hMargin, vMargin
            )
            // foreground: press highlight or ripple
            setupPressHighlight()
        } else {
            // normal press highlight for keys without special background
            // special background is handled in `onSizeChanged()`
            if (def.border != Border.Special) {
                setupPressHighlight()
            }
        }
        appearanceView.padding = 0
    }

    private val stylusHoverHighlight by AppPrefs.getInstance().keyboard.stylusHoverHighlight
    private var normalForeground: Drawable? = null
    private var hoverMask: Drawable? = null
    private val hoverForeground: Drawable get() = hoverMask ?: borderedKeyBackgroundDrawable(
            theme.accentKeyBackgroundColor.alpha(0.14f),
            theme.accentKeyBackgroundColor.alpha(0.65f),
            radius,
            dp(2),
            hMargin,
            vMargin
        ).also { hoverMask = it }

    private fun setupPressHighlight(mask: Drawable? = null) {
        val fg = if (rippled) {
            RippleDrawable(
                ColorStateList.valueOf(theme.keyPressHighlightColor), null,
                // ripple should be masked with an opaque color
                mask ?: highlightMaskDrawable(Color.WHITE)
            )
        } else if (bordered && borderStroke) {
            StateListDrawable().apply {
                addState(
                    intArrayOf(android.R.attr.state_pressed),
                    borderedKeyBackgroundDrawable(
                        Color.TRANSPARENT, theme.keyShadowColor,
                        radius, dp(2), hMargin, vMargin
                    )
                )
            }
        } else {
            StateListDrawable().apply {
                addState(
                    intArrayOf(android.R.attr.state_pressed),
                    // use mask drawable as highlight directly
                    mask ?: highlightMaskDrawable(theme.keyPressHighlightColor)
                )
            }
        }
        normalForeground = fg
        appearanceView.foreground = fg
    }

    override fun onHoverEvent(event: MotionEvent): Boolean {
        if (!isEnabled || !stylusOptimization || !stylusHoverHighlight) {
            return super.onHoverEvent(event)
        }
        val tool = event.getToolType(0)
        if (tool != MotionEvent.TOOL_TYPE_STYLUS && tool != MotionEvent.TOOL_TYPE_MOUSE) {
            return super.onHoverEvent(event)
        }
        when (event.actionMasked) {
            MotionEvent.ACTION_HOVER_ENTER, MotionEvent.ACTION_HOVER_MOVE -> {
                if (!isHovered) {
                    isHovered = true
                    appearanceView.foreground = hoverForeground
                }
                return true
            }
            MotionEvent.ACTION_HOVER_EXIT -> {
                if (isHovered) {
                    isHovered = false
                    appearanceView.foreground = normalForeground
                }
                return true
            }
        }
        return super.onHoverEvent(event)
    }

    private fun highlightMaskDrawable(@ColorInt color: Int): Drawable {
        return if (bordered) insetRadiusDrawable(hMargin, vMargin, radius, color)
        else InsetDrawable(ColorDrawable(color), hMargin, vMargin, hMargin, vMargin)
    }

    override fun setPressed(pressed: Boolean) {
        if (pressed && isHovered) {
            isHovered = false
            appearanceView.foreground = normalForeground
        }
        super.setPressed(pressed)
    }

    override fun setEnabled(enabled: Boolean) {
        super.setEnabled(enabled)
        appearanceView.alpha = if (enabled) 1f else styledFloat(android.R.attr.disabledAlpha)
    }

    protected fun legendGroup(
        main: View, hint: View? = null, extra: View? = null, above: Boolean = false,
        icon: Boolean = false, useCorner: () -> Boolean = { false }
    ): FrameLayout = keyLegends(
        context, main, hint, extra, above, icon, useCorner, { hMargin }, { vMargin }
    )

    fun updateBounds() {
        val (x, y) = cachedLocation.also { appearanceView.getLocationInWindow(it) }
        cachedBounds.set(x, y, x + appearanceView.width, y + appearanceView.height)
        boundsValid = true
    }

    // The hit target spans the unused row edges. Inset just the key face.
    // Do this before FrameLayout measures its children, without scheduling
    // another traversal from inside onLayout on every keyboard switch.
    private fun insetFace(w: Int) {
        val lp = appearanceView.layoutParams as FrameLayout.LayoutParams
        lp.leftMargin = (w * layoutMarginLeft).roundToInt()
        lp.rightMargin = (w * layoutMarginRight).roundToInt()
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        if ((layoutMarginLeft != 0f || layoutMarginRight != 0f) &&
            MeasureSpec.getMode(widthMeasureSpec) == MeasureSpec.EXACTLY) {
            insetFace(MeasureSpec.getSize(widthMeasureSpec))
        }
        super.onMeasure(widthMeasureSpec, heightMeasureSpec)
    }

    override fun onLayout(changed: Boolean, left: Int, top: Int, right: Int, bottom: Int) {
        boundsValid = false
        if (layoutMarginLeft != 0f || layoutMarginRight != 0f) {
            val w = right - left
            val h = bottom - top
            insetFace(w)
            val lp = appearanceView.layoutParams as FrameLayout.LayoutParams
            val faceWidth = (w - lp.leftMargin - lp.rightMargin).coerceAtLeast(0)
            // Non-exact passes may have been measured before the row settled.
            if (appearanceView.measuredWidth != faceWidth || appearanceView.measuredHeight != h) {
                appearanceView.measure(
                    MeasureSpec.makeMeasureSpec(faceWidth, MeasureSpec.EXACTLY),
                    MeasureSpec.makeMeasureSpec(h, MeasureSpec.EXACTLY)
                )
            }
        }
        super.onLayout(changed, left, top, right, bottom)
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        // Respect stored gaps at regular heights. Reserve space for readable labels on
        // reduced landscape, floating and split layouts without shrinking touch targets.
        val x = minOf(requestedX, ((w - dp(21)) / 2).coerceAtLeast(minOf(w / 12, dp(1))))
        val y = minOf(requestedY, ((h - dp(32)) / 2).coerceAtLeast(minOf(h / 12, dp(2))))
        if (x != hMargin || y != vMargin) {
            hMargin = x
            vMargin = y
            hoverMask = null
            applyFace()
        }
        if (bordered) return
        when (def.viewId) {
            R.id.button_space, R.id.button_space_right -> {
                val bkgRadius = dp(3f)
                val minHeight = dp(26)
                val hInset = dp(10)
                val vInset = if (h < minHeight) 0 else min((h - minHeight) / 2, dp(16))
                appearanceView.background = insetRadiusDrawable(
                    hInset, vInset, bkgRadius, theme.spaceBarColor
                )
                // InsetDrawable sets padding to container view; remove padding to prevent text from bing clipped
                appearanceView.padding = 0
                // apply press highlight for background area
                setupPressHighlight(
                    insetRadiusDrawable(
                        hInset, vInset, bkgRadius,
                        if (rippled) Color.WHITE else theme.keyPressHighlightColor
                    )
                )
            }
            R.id.button_return -> {
                val drawableSize = min(min(w, h), dp(35))
                val hInset = (w - drawableSize) / 2
                val vInset = (h - drawableSize) / 2
                appearanceView.background = insetOvalDrawable(
                    hInset, vInset, theme.accentKeyBackgroundColor
                )
                appearanceView.padding = 0
                setupPressHighlight(
                    insetOvalDrawable(
                        hInset, vInset, if (rippled) Color.WHITE else theme.keyPressHighlightColor
                    )
                )
            }
        }
    }
}

private fun AutoScaleTextView.centerLegend(role: AutoScaleTextView.Legend) {
    gravity = android.view.Gravity.CENTER
    setPadding(0, 0, 0, 0)
    legend = role
}

@SuppressLint("ViewConstructor")
open class TextKeyView(ctx: Context, theme: Theme, def: KeyDef.Appearance.Text) :
    KeyView(ctx, theme, def) {
    val mainText = view(::AutoScaleTextView) {
        includeFontPadding = false
        isClickable = false
        isFocusable = false
        background = null
        text = def.displayText
        setTextSize(TypedValue.COMPLEX_UNIT_DIP, def.textSize)
        textDirection = View.TEXT_DIRECTION_FIRST_STRONG_LTR
        // keep original typeface, apply textStyle only
        setTypeface(typeface, def.textStyle)
        setTextColor(
            when (def.variant) {
                Variant.Normal -> theme.keyTextColor
                Variant.AltForeground, Variant.Alternative -> theme.altKeyTextColor
                Variant.Accent -> theme.accentKeyTextColor
            }
        )
    }

    init {
        appearanceView.apply {
            if (def !is KeyDef.Appearance.AltText && def !is KeyDef.Appearance.NineKey &&
                def !is KeyDef.Appearance.ImageText) {
                mainText.centerLegend(AutoScaleTextView.Legend.Symbol)
                add(legendGroup(mainText), lParams(matchParent, matchParent))
            }
        }
    }
}

@SuppressLint("ViewConstructor")
class AltTextKeyView(ctx: Context, theme: Theme, def: KeyDef.Appearance.AltText) :
    TextKeyView(ctx, theme, def) {
    val altText = view(::AutoScaleTextView) {
        includeFontPadding = false
        isClickable = false
        isFocusable = false
        setTextSize(TypedValue.COMPLEX_UNIT_DIP, 10f)
        setTypeface(typeface, Typeface.BOLD)
        text = def.altText
        textDirection = View.TEXT_DIRECTION_FIRST_STRONG_LTR
        setTextColor(
            when (def.variant) {
                Variant.Normal, Variant.AltForeground, Variant.Alternative -> theme.altKeyTextColor
                Variant.Accent -> theme.accentKeyTextColor
            }
        )
    }

    val bottomAltText = view(::AutoScaleTextView) {
        includeFontPadding = false
        isClickable = false
        isFocusable = false
        setTextSize(TypedValue.COMPLEX_UNIT_DIP, 9.5f)
        setTypeface(typeface, Typeface.BOLD)
        text = def.bottomAltText
        textDirection = View.TEXT_DIRECTION_FIRST_STRONG_LTR
        setTextColor(
            when (def.variant) {
                Variant.Normal, Variant.AltForeground, Variant.Alternative -> theme.altKeyTextColor
                Variant.Accent -> theme.accentKeyTextColor
            }
        )
        visibility = View.GONE
    }

    private val showLabels get() = AppPrefs.getInstance().keyboard.showKeyAltSymbols.getValue()
    private val position get() = ThemeManager.prefs.punctuationPosition.getValue()
    private var inCorner = false

    init {
        mainText.centerLegend(AutoScaleTextView.Legend.Letter)
        altText.centerLegend(AutoScaleTextView.Legend.Symbol)
        bottomAltText.centerLegend(AutoScaleTextView.Legend.Symbol)
        appearanceView.addView(legendGroup(mainText, altText, bottomAltText, useCorner = { inCorner }),
            ConstraintLayout.LayoutParams(-1, -1))
        applyLayout(resources.configuration.orientation)
    }

    internal fun applyLayout(orientation: Int = resources.configuration.orientation) {
        val show = showLabels && position != PunctuationPosition.None
        val dual = !bottomAltText.text.isNullOrEmpty()
        inCorner = placeHintInCorner(dual, position, orientation)
        altText.visibility = if (show && !altText.text.isNullOrEmpty()) View.VISIBLE else View.GONE
        bottomAltText.visibility = if (show && dual) View.VISIBLE else View.GONE
        (mainText.parent as View).requestLayout()
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        applyLayout(newConfig.orientation)
    }
}

@SuppressLint("ViewConstructor")
class ImageKeyView(ctx: Context, theme: Theme, def: KeyDef.Appearance.Image) :
    KeyView(ctx, theme, def) {
    val img = imageView { configure(theme, def.src, def.variant) }

    init {
        appearanceView.apply {
            add(legendGroup(img), lParams(matchParent, matchParent))
        }
    }
}

private fun ImageView.configure(theme: Theme, @DrawableRes src: Int, variant: Variant) = apply {
    isClickable = false
    isFocusable = false
    scaleType = ImageView.ScaleType.CENTER_INSIDE
    imageTintList = ColorStateList.valueOf(
        when (variant) {
            Variant.Normal -> theme.keyTextColor
            Variant.AltForeground, Variant.Alternative -> theme.altKeyTextColor
            Variant.Accent -> theme.accentKeyTextColor
        }
    )
    imageResource = src
}

@SuppressLint("ViewConstructor")
class ImageTextKeyView(ctx: Context, theme: Theme, def: KeyDef.Appearance.ImageText) :
    TextKeyView(ctx, theme, def) {
    val img = imageView {
        configure(theme, def.src, def.variant)
    }

    init {
        mainText.centerLegend(AutoScaleTextView.Legend.Symbol)
        img.scaleType = ImageView.ScaleType.CENTER_INSIDE
        img.adjustViewBounds = true
        appearanceView.addView(legendGroup(img, mainText, icon = true), ConstraintLayout.LayoutParams(-1, -1))
    }
}

@SuppressLint("ViewConstructor")
class NineKeyView(ctx: Context, theme: Theme, def: KeyDef.Appearance.NineKey) :
    TextKeyView(ctx, theme, def) {
    val digitText = view(::AutoScaleTextView) {
        includeFontPadding = false
        isClickable = false
        isFocusable = false
        setTextSize(TypedValue.COMPLEX_UNIT_DIP, 11f)
        setTypeface(typeface, Typeface.NORMAL)
        text = def.digitText
        textDirection = View.TEXT_DIRECTION_FIRST_STRONG_LTR
        setTextColor(theme.altKeyTextColor)
    }

    init {
        mainText.centerLegend(AutoScaleTextView.Legend.Symbol)
        digitText.centerLegend(AutoScaleTextView.Legend.Symbol)
        // Expose one accessible key despite the two visual text rows.
        contentDescription = "${def.digitText} ${def.lettersText}"
        digitText.importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
        mainText.importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
        appearanceView.addView(legendGroup(mainText, digitText, above = true),
            ConstraintLayout.LayoutParams(-1, -1))
    }
}
