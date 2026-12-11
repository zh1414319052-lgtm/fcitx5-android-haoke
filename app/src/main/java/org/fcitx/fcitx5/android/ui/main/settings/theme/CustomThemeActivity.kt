/*
 * SPDX-License-Identifier: LGPL-2.1-or-later
 * SPDX-FileCopyrightText: Copyright 2021-2026 Fcitx5 for Android Contributors
 */
package org.fcitx.fcitx5.android.ui.main.settings.theme

import android.annotation.SuppressLint
import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.Rect
import android.graphics.Typeface
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
import android.os.Parcelable
import android.view.Gravity
import android.view.Menu
import android.view.MenuItem
import android.view.View
import android.view.ViewGroup
import android.webkit.MimeTypeMap
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import androidx.activity.addCallback
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContract
import androidx.annotation.StringRes
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.Toolbar
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updateLayoutParams
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.parcelize.Parcelize
import org.fcitx.fcitx5.android.R
import org.fcitx.fcitx5.android.data.theme.BackgroundCarouselMode
import org.fcitx.fcitx5.android.data.theme.Theme
import org.fcitx.fcitx5.android.data.theme.ThemeFilesManager
import org.fcitx.fcitx5.android.data.theme.ThemePreset
import org.fcitx.fcitx5.android.ui.common.SettingsUi
import org.fcitx.fcitx5.android.ui.common.withLoadingDialog
import org.fcitx.fcitx5.android.ui.main.CropImageActivity.CropContract
import org.fcitx.fcitx5.android.ui.main.CropImageActivity.CropOption
import org.fcitx.fcitx5.android.ui.main.CropImageActivity.CropResult
import org.fcitx.fcitx5.android.utils.DarkenColorFilter
import org.fcitx.fcitx5.android.utils.item
import org.fcitx.fcitx5.android.utils.parcelable
import splitties.dimensions.dp
import splitties.resources.color
import splitties.resources.resolveThemeAttribute
import splitties.resources.styledColor
import splitties.resources.styledDrawable
import splitties.views.backgroundColor
import splitties.views.bottomPadding
import splitties.views.dsl.appcompat.switch
import splitties.views.dsl.constraintlayout.below
import splitties.views.dsl.constraintlayout.bottomOfParent
import splitties.views.dsl.constraintlayout.centerHorizontally
import splitties.views.dsl.constraintlayout.constraintLayout
import splitties.views.dsl.constraintlayout.lParams
import splitties.views.dsl.constraintlayout.topOfParent
import splitties.views.dsl.core.add
import splitties.views.dsl.core.matchParent
import splitties.views.dsl.core.seekBar
import splitties.views.dsl.core.textView
import splitties.views.dsl.core.view
import splitties.views.dsl.core.wrapContent
import splitties.views.gravityVerticalCenter
import splitties.views.horizontalPadding
import splitties.views.textAppearance
import splitties.views.topPadding
import java.io.File

class CustomThemeActivity : AppCompatActivity() {

    override fun attachBaseContext(base: Context) {
        super.attachBaseContext(org.fcitx.fcitx5.android.utils.UiLanguage.wrap(base))
    }

    sealed interface BackgroundResult : Parcelable {
        @Parcelize
        data class Updated(val theme: Theme.Custom) : BackgroundResult

        @Parcelize
        data class Created(val theme: Theme.Custom) : BackgroundResult

        @Parcelize
        data class Deleted(val name: String) : BackgroundResult
    }

    class Contract : ActivityResultContract<Theme.Custom?, BackgroundResult?>() {
        override fun createIntent(context: Context, input: Theme.Custom?): Intent =
            Intent(context, CustomThemeActivity::class.java).apply {
                putExtra(ORIGIN_THEME, input)
            }

        override fun parseResult(resultCode: Int, intent: Intent?): BackgroundResult? =
            intent?.parcelable(RESULT)
    }

    private enum class CropAction {
        INITIAL,
        RECROP,
        ADD_EXTRA
    }

    private class ImageSlot(
        var croppedImageFile: File,
        var srcImageFile: File,
        var brightness: Int = 70,
        var cropRect: Rect? = null,
        var cropRotation: Int = 0,
        var croppedBitmap: Bitmap? = null,
        var filteredDrawable: BitmapDrawable? = null,
        var srcImageExtension: String? = null,
        var srcImageBuffer: ByteArray? = null,
        var isNewFile: Boolean = false,
        var dirtyCrop: Boolean = false
    ) {
        fun toCustomBackground(): Theme.Custom.CustomBackground =
            Theme.Custom.CustomBackground(
                croppedFilePath = croppedImageFile.absolutePath,
                srcFilePath = srcImageFile.absolutePath,
                brightness = brightness,
                cropRect = cropRect,
                cropRotation = cropRotation
            )
    }

    private val toolbar by lazy {
        view(::Toolbar) {
            backgroundColor = color(R.color.ui_background)
            elevation = dp(4f)
        }
    }

    private lateinit var previewUi: KeyboardPreviewUi

    private val previewContainer by lazy { FittedKeyboardPreviewView(this, previewUi) }

    private fun createTextView(@StringRes string: Int? = null, ripple: Boolean = false) = textView {
        if (string != null) {
            setText(string)
        }
        gravity = gravityVerticalCenter
        textAppearance = resolveThemeAttribute(android.R.attr.textAppearanceListItem)
        horizontalPadding = dp(16)
        if (ripple) {
            background = styledDrawable(android.R.attr.selectableItemBackground)
        }
    }

    private val galleryCountLabel by lazy {
        createTextView().apply {
            setTypeface(typeface, Typeface.BOLD)
        }
    }

    private val carouselModeLabel by lazy {
        createTextView(ripple = true).apply {
            setTextColor(SettingsUi.color(this@CustomThemeActivity, R.color.ui_primary))
        }
    }

    private val thumbnailStrip by lazy {
        LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(16), dp(8), dp(16), dp(8))
        }
    }

    private val gallerySection by lazy {
        LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(LinearLayout(this@CustomThemeActivity).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                addView(galleryCountLabel, LinearLayout.LayoutParams(0, dp(48), 1f))
                addView(carouselModeLabel, LinearLayout.LayoutParams(-2, dp(48)))
            }, LinearLayout.LayoutParams(-1, -2))
            addView(HorizontalScrollView(this@CustomThemeActivity).apply {
                isHorizontalScrollBarEnabled = false
                addView(thumbnailStrip, ViewGroup.LayoutParams(-2, -2))
            }, LinearLayout.LayoutParams(-1, -2))
        }
    }

    private val removeSlotLabel by lazy {
        createTextView(R.string.theme_remove_current_image, ripple = true).apply {
            setTextColor(color(R.color.red_400))
        }
    }

    private val variantLabel by lazy {
        createTextView(R.string.dark_keys, ripple = true)
    }
    private val variantSwitch by lazy {
        switch {
            isChecked = false
        }
    }

    private val brightnessLabel by lazy {
        createTextView(R.string.brightness)
    }
    private val brightnessValue by lazy {
        createTextView()
    }
    private val brightnessSeekBar by lazy {
        seekBar {
            max = 100
        }
    }

    private val cropLabel by lazy {
        createTextView(R.string.recrop_image, ripple = true)
    }

    private val scrollView by lazy {
        val controls = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = SettingsUi.surface(this@CustomThemeActivity)
            setPadding(0, dp(4), 0, dp(12))
            addView(gallerySection, LinearLayout.LayoutParams(-1, -2))
            addView(cropLabel, LinearLayout.LayoutParams(-1, dp(56)))
            addView(removeSlotLabel, LinearLayout.LayoutParams(-1, dp(52)))
            addView(LinearLayout(this@CustomThemeActivity).apply {
                gravity = Gravity.CENTER_VERTICAL
                visibility = variantLabel.visibility
                addView(variantLabel, LinearLayout.LayoutParams(0, dp(56), 1f))
                addView(variantSwitch, LinearLayout.LayoutParams(dp(56), dp(48)).apply { marginEnd = dp(12) })
            }, LinearLayout.LayoutParams(-1, -2))
            addView(LinearLayout(this@CustomThemeActivity).apply {
                gravity = Gravity.CENTER_VERTICAL
                visibility = brightnessLabel.visibility
                addView(brightnessLabel, LinearLayout.LayoutParams(0, dp(48), 1f))
                addView(brightnessValue, LinearLayout.LayoutParams(-2, dp(48)))
            }, LinearLayout.LayoutParams(-1, -2))
            addView(brightnessSeekBar, LinearLayout.LayoutParams(-1, dp(48)).apply { marginStart = dp(16); marginEnd = dp(16) })
        }
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(12), dp(16), dp(24))
            addView(previewContainer, LinearLayout.LayoutParams(-1, -2))
            addView(controls, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(20) })
        }
        ScrollView(this).apply {
            isFillViewport = false
            addView(content, ViewGroup.LayoutParams(-1, -2))
        }
    }

    private val ui by lazy {
        constraintLayout {
            add(toolbar, lParams(matchParent, wrapContent) {
                topOfParent()
                centerHorizontally()
            })
            add(scrollView, lParams {
                below(toolbar)
                centerHorizontally()
                bottomOfParent()
            })
        }
    }

    private var newCreated = true
    private lateinit var theme: Theme.Custom
    private var hasBackgroundTheme = false

    private val slots = mutableListOf<ImageSlot>()
    private val removedFilesToDelete = mutableListOf<File>()
    private var selectedSlotIndex = 0
    private var carouselMode: BackgroundCarouselMode = BackgroundCarouselMode.Fixed
    private var pendingCropAction: CropAction = CropAction.INITIAL
    private lateinit var cropLauncher: ActivityResultLauncher<CropOption>

    private fun currentSlot(): ImageSlot? = slots.getOrNull(selectedSlotIndex)

    private fun setKeyVariant(darkKeys: Boolean) {
        val slot = currentSlot() ?: return
        val template = if (darkKeys) ThemePreset.TransparentLight else ThemePreset.TransparentDark
        theme = template.deriveCustomBackground(
            theme.name,
            slot.croppedImageFile.absolutePath,
            slot.srcImageFile.absolutePath,
            slot.brightness,
            slot.cropRect,
            slot.cropRotation
        ).copy(
            extraBackgroundImages = slots.drop(1).map { it.toCustomBackground() },
            backgroundCarouselMode = carouselMode
        )
        slot.filteredDrawable?.let { previewUi.setTheme(theme, it) }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val originTheme = intent?.parcelable<Theme.Custom>(ORIGIN_THEME)?.also { t ->
            theme = t
            carouselMode = t.backgroundCarouselMode
            t.allBackgroundImages().forEach { bg ->
                val bmp = BitmapFactory.decodeFile(bg.croppedFilePath)
                if (bmp != null) {
                    slots.add(
                        ImageSlot(
                            croppedImageFile = File(bg.croppedFilePath),
                            srcImageFile = File(bg.srcFilePath),
                            brightness = bg.brightness,
                            cropRect = bg.cropRect,
                            cropRotation = bg.cropRotation,
                            croppedBitmap = bmp,
                            filteredDrawable = BitmapDrawable(resources, bmp)
                        )
                    )
                }
            }
            hasBackgroundTheme = slots.isNotEmpty()
            newCreated = false
        }
        if (originTheme == null) {
            val (n, c, s) = ThemeFilesManager.newCustomBackgroundImages()
            slots.add(
                ImageSlot(
                    croppedImageFile = c,
                    srcImageFile = s,
                    isNewFile = true
                )
            )
            theme = ThemePreset.TransparentDark.deriveCustomBackground(n, c.path, s.path)
            hasBackgroundTheme = true
        }

        previewUi = KeyboardPreviewUi(this, theme)
        if (!hasBackgroundTheme) {
            gallerySection.visibility = View.GONE
            brightnessLabel.visibility = View.GONE
            cropLabel.visibility = View.GONE
            removeSlotLabel.visibility = View.GONE
            variantLabel.visibility = View.GONE
            variantSwitch.visibility = View.GONE
            brightnessSeekBar.visibility = View.GONE
        }

        enableEdgeToEdge()
        ViewCompat.setOnApplyWindowInsetsListener(ui) { _, windowInsets ->
            val statusBars = windowInsets.getInsets(WindowInsetsCompat.Type.statusBars())
            val navBars = windowInsets.getInsets(WindowInsetsCompat.Type.navigationBars())
            ui.updateLayoutParams<ViewGroup.MarginLayoutParams> {
                leftMargin = navBars.left
                rightMargin = navBars.right
            }
            toolbar.topPadding = statusBars.top
            scrollView.bottomPadding = navBars.bottom
            windowInsets
        }
        setSupportActionBar(toolbar)
        supportActionBar!!.setDisplayHomeAsUpEnabled(true)
        setContentView(ui)

        if (hasBackgroundTheme) {
            variantSwitch.isChecked = !theme.isDark
            cropLauncher = registerForActivityResult(CropContract()) { result ->
                when (result) {
                    CropResult.Fail -> {
                        if (pendingCropAction == CropAction.INITIAL && newCreated) {
                            cancel()
                        }
                    }
                    is CropResult.Success -> handleCropSuccess(result)
                }
            }
            carouselModeLabel.setOnClickListener { showCarouselModeDialog() }
            cropLabel.setOnClickListener {
                val slot = currentSlot() ?: return@setOnClickListener
                pendingCropAction = CropAction.RECROP
                launchCropForSlot(slot, previewUi.intrinsicWidth, previewUi.intrinsicHeight)
            }
            removeSlotLabel.setOnClickListener { removeCurrentSlot() }
            variantLabel.setOnClickListener {
                variantSwitch.isChecked = !variantSwitch.isChecked
            }
            variantSwitch.setOnCheckedChangeListener { _, isChecked ->
                setKeyVariant(darkKeys = isChecked)
            }
            brightnessSeekBar.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onStartTrackingTouch(bar: SeekBar) {}
                override fun onStopTrackingTouch(bar: SeekBar) {}
                override fun onProgressChanged(bar: SeekBar, progress: Int, fromUser: Boolean) {
                    if (fromUser) {
                        currentSlot()?.brightness = progress
                        updatePreviewForSelectedSlot()
                    }
                }
            })
        }

        if (newCreated) {
            if (hasBackgroundTheme) {
                cropLabel.visibility = View.GONE
                removeSlotLabel.visibility = View.GONE
                previewUi.onSizeMeasured = { w, h ->
                    pendingCropAction = CropAction.INITIAL
                    cropLauncher.launch(CropOption.New(w, h))
                }
            }
        } else if (hasBackgroundTheme) {
            refreshGalleryUi()
            updatePreviewForSelectedSlot()
        }

        onBackPressedDispatcher.addCallback {
            cancel()
        }
    }

    private fun handleCropSuccess(result: CropResult.Success) {
        val ext = MimeTypeMap.getSingleton()
            .getExtensionFromMimeType(contentResolver.getType(result.srcUri))
        val bytes = runCatching {
            contentResolver.openInputStream(result.srcUri)?.use { it.readBytes() }
        }.getOrNull()

        when (pendingCropAction) {
            CropAction.INITIAL -> {
                val slot = slots.firstOrNull() ?: return
                slot.srcImageExtension = ext
                slot.srcImageBuffer = bytes
                slot.cropRect = result.rect
                slot.cropRotation = result.rotation
                slot.croppedBitmap = result.bitmap
                slot.filteredDrawable = BitmapDrawable(resources, result.bitmap)
                slot.isNewFile = true
                slot.dirtyCrop = true
                selectedSlotIndex = 0
                cropLabel.visibility = View.VISIBLE
            }
            CropAction.RECROP -> {
                val slot = currentSlot() ?: return
                if (slot.isNewFile && bytes != null) {
                    slot.srcImageExtension = ext
                    slot.srcImageBuffer = bytes
                }
                slot.cropRect = result.rect
                slot.cropRotation = result.rotation
                slot.croppedBitmap = result.bitmap
                slot.filteredDrawable = BitmapDrawable(resources, result.bitmap)
                slot.dirtyCrop = true
            }
            CropAction.ADD_EXTRA -> {
                if (slots.size >= Theme.Custom.MAX_BACKGROUND_IMAGES) return
                val (croppedFile, srcFile) = ThemeFilesManager.newExtraBackgroundImages(theme.name)
                val defaultBrightness = currentSlot()?.brightness ?: 70
                val newSlot = ImageSlot(
                    croppedImageFile = croppedFile,
                    srcImageFile = srcFile,
                    brightness = defaultBrightness,
                    cropRect = result.rect,
                    cropRotation = result.rotation,
                    croppedBitmap = result.bitmap,
                    filteredDrawable = BitmapDrawable(resources, result.bitmap),
                    srcImageExtension = ext,
                    srcImageBuffer = bytes,
                    isNewFile = true,
                    dirtyCrop = true
                )
                slots.add(newSlot)
                selectedSlotIndex = slots.lastIndex
                if (slots.size > 1 && carouselMode == BackgroundCarouselMode.Fixed) {
                    carouselMode = BackgroundCarouselMode.OnShow
                }
            }
        }
        refreshGalleryUi()
        updatePreviewForSelectedSlot()
    }

    private fun launchCropForSlot(slot: ImageSlot, w: Int, h: Int) {
        if (slot.isNewFile && !slot.srcImageFile.exists()) {
            cropLauncher.launch(CropOption.New(w, h))
        } else {
            cropLauncher.launch(
                CropOption.Edit(
                    width = w,
                    height = h,
                    Uri.fromFile(slot.srcImageFile),
                    initialRect = slot.cropRect,
                    initialRotation = slot.cropRotation
                )
            )
        }
    }

    private fun removeCurrentSlot() {
        if (slots.size <= 1) {
            Toast.makeText(this, R.string.theme_keep_at_least_one_image, Toast.LENGTH_SHORT).show()
            return
        }
        val removed = slots.removeAt(selectedSlotIndex)
        if (!removed.isNewFile) {
            removedFilesToDelete.add(removed.croppedImageFile)
            removedFilesToDelete.add(removed.srcImageFile)
        }
        selectedSlotIndex = selectedSlotIndex.coerceIn(0, slots.lastIndex)
        refreshGalleryUi()
        updatePreviewForSelectedSlot()
    }

    private fun showCarouselModeDialog() {
        val modes = BackgroundCarouselMode.entries.toTypedArray()
        val labels = modes.map { getString(it.stringRes) }.toTypedArray()
        val currentIdx = modes.indexOf(carouselMode).coerceAtLeast(0)
        AlertDialog.Builder(this)
            .setTitle(R.string.theme_carousel_mode)
            .setSingleChoiceItems(labels, currentIdx) { dialog, which ->
                carouselMode = modes[which]
                refreshGalleryUi()
                dialog.dismiss()
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    private fun refreshGalleryUi() {
        if (!hasBackgroundTheme) return
        val readySlots = slots.filter { it.croppedBitmap != null }
        galleryCountLabel.text = getString(
            R.string.theme_background_gallery_count,
            readySlots.size,
            Theme.Custom.MAX_BACKGROUND_IMAGES
        )
        carouselModeLabel.text = getString(carouselMode.stringRes)
        removeSlotLabel.visibility = if (slots.size > 1) View.VISIBLE else View.GONE

        thumbnailStrip.removeAllViews()
        val primaryColor = SettingsUi.color(this, R.color.ui_primary)
        val borderLine = SettingsUi.color(this, R.color.ui_line)

        slots.forEachIndexed { index, slot ->
            val bmp = slot.croppedBitmap ?: return@forEachIndexed
            val selected = index == selectedSlotIndex
            val card = FrameLayout(this).apply {
                background = GradientDrawable().apply {
                    cornerRadius = dp(8f)
                    setStroke(dp(if (selected) 2 else 1), if (selected) primaryColor else borderLine)
                    setColor(Color.TRANSPARENT)
                }
                setPadding(dp(2), dp(2), dp(2), dp(2))
                val img = ImageView(this@CustomThemeActivity).apply {
                    scaleType = ImageView.ScaleType.CENTER_CROP
                    setImageBitmap(bmp)
                }
                addView(img, FrameLayout.LayoutParams(matchParent, matchParent))
                val badge = TextView(this@CustomThemeActivity).apply {
                    text = "${index + 1}"
                    textSize = 11f
                    setTextColor(Color.WHITE)
                    setTypeface(typeface, Typeface.BOLD)
                    setPadding(dp(5), dp(1), dp(5), dp(1))
                    background = GradientDrawable().apply {
                        cornerRadius = dp(4f)
                        setColor(if (selected) primaryColor else 0xAA000000.toInt())
                    }
                }
                addView(
                    badge,
                    FrameLayout.LayoutParams(wrapContent, wrapContent, Gravity.BOTTOM or Gravity.END).apply {
                        marginEnd = dp(3)
                        bottomMargin = dp(3)
                    }
                )
                setOnClickListener {
                    selectedSlotIndex = index
                    refreshGalleryUi()
                    updatePreviewForSelectedSlot()
                }
            }
            thumbnailStrip.addView(
                card,
                LinearLayout.LayoutParams(dp(72), dp(48)).apply {
                    marginEnd = dp(8)
                }
            )
        }

        if (slots.size < Theme.Custom.MAX_BACKGROUND_IMAGES && slots.firstOrNull()?.croppedBitmap != null) {
            val addBtn = FrameLayout(this).apply {
                background = GradientDrawable().apply {
                    cornerRadius = dp(8f)
                    setStroke(dp(1), primaryColor)
                    setColor(SettingsUi.color(this@CustomThemeActivity, R.color.ui_soft))
                }
                val label = TextView(this@CustomThemeActivity).apply {
                    text = "+"
                    textSize = 22f
                    setTextColor(primaryColor)
                    gravity = Gravity.CENTER
                }
                addView(label, FrameLayout.LayoutParams(matchParent, matchParent))
                contentDescription = getString(R.string.theme_add_background_image)
                setOnClickListener {
                    val w = previewUi.intrinsicWidth.takeIf { it > 0 } ?: 1080
                    val h = previewUi.intrinsicHeight.takeIf { it > 0 } ?: 640
                    pendingCropAction = CropAction.ADD_EXTRA
                    cropLauncher.launch(CropOption.New(w, h))
                }
            }
            thumbnailStrip.addView(addBtn, LinearLayout.LayoutParams(dp(56), dp(48)))
        }
    }

    @SuppressLint("SetTextI18n")
    private fun updatePreviewForSelectedSlot() {
        val slot = currentSlot() ?: return
        val drawable = slot.filteredDrawable ?: return
        brightnessSeekBar.progress = slot.brightness
        brightnessValue.text = "${slot.brightness}%"
        drawable.colorFilter = DarkenColorFilter(100 - slot.brightness)
        previewUi.setBackground(drawable)
    }

    private fun cancel() {
        setResult(
            RESULT_CANCELED,
            Intent().apply { putExtra(RESULT, null as BackgroundResult?) }
        )
        finish()
    }

    private fun done() {
        lifecycleScope.withLoadingDialog(this) {
            if (hasBackgroundTheme) {
                withContext(Dispatchers.IO) {
                    slots.forEach { slot ->
                        val bmp = slot.croppedBitmap
                        if (bmp != null && (slot.dirtyCrop || slot.isNewFile)) {
                            slot.croppedImageFile.delete()
                            slot.croppedImageFile.outputStream().use {
                                bmp.compress(Bitmap.CompressFormat.PNG, 100, it)
                            }
                        }
                        if (slot.isNewFile && slot.srcImageBuffer != null) {
                            if (slot.srcImageExtension != null) {
                                slot.srcImageFile = File("${slot.srcImageFile.absolutePath}.${slot.srcImageExtension}")
                            }
                            slot.srcImageFile.writeBytes(slot.srcImageBuffer!!)
                        }
                    }
                    removedFilesToDelete.forEach { it.delete() }
                }
            }
            val newTheme = if (hasBackgroundTheme && slots.isNotEmpty()) {
                val allBgs = slots.map { it.toCustomBackground() }
                theme.copy(
                    backgroundImage = allBgs.first(),
                    extraBackgroundImages = allBgs.drop(1).take(Theme.Custom.MAX_BACKGROUND_IMAGES - 1),
                    backgroundCarouselMode = carouselMode
                )
            } else {
                theme
            }
            setResult(
                RESULT_OK,
                Intent().apply {
                    putExtra(
                        RESULT,
                        if (newCreated)
                            BackgroundResult.Created(newTheme)
                        else
                            BackgroundResult.Updated(newTheme)
                    )
                }
            )
            finish()
        }
    }

    private fun delete() {
        setResult(
            RESULT_OK,
            Intent().apply {
                putExtra(RESULT, BackgroundResult.Deleted(theme.name))
            }
        )
        finish()
    }

    private fun promptDelete() {
        AlertDialog.Builder(this)
            .setTitle(R.string.delete_theme)
            .setMessage(getString(R.string.delete_theme_msg, theme.name))
            .setPositiveButton(android.R.string.ok) { _, _ ->
                delete()
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    override fun onCreateOptionsMenu(menu: Menu): Boolean {
        if (!newCreated) {
            val iconTint = color(R.color.red_400)
            menu.item(R.string.delete_theme, R.drawable.ic_baseline_delete_24, iconTint, true) {
                promptDelete()
            }
        }
        val iconTint = styledColor(android.R.attr.colorControlNormal)
        menu.item(R.string.save, R.drawable.ic_baseline_check_24, iconTint, true) {
            done()
        }
        return true
    }

    override fun onOptionsItemSelected(item: MenuItem) = when (item.itemId) {
        android.R.id.home -> {
            cancel()
            true
        }
        else -> super.onOptionsItemSelected(item)
    }

    companion object {
        const val RESULT = "result"
        const val ORIGIN_THEME = "origin_theme"
    }
}
