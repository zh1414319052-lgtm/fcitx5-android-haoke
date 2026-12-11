package org.fcitx.fcitx5.android.data.theme

import kotlinx.serialization.json.Json
import org.fcitx.fcitx5.android.R
import org.fcitx.fcitx5.android.utils.appContext
import org.fcitx.fcitx5.android.utils.errorRuntime
import org.fcitx.fcitx5.android.utils.extract
import org.fcitx.fcitx5.android.utils.withTempDir
import timber.log.Timber
import java.io.File
import java.io.FileFilter
import java.io.InputStream
import java.io.OutputStream
import java.util.UUID
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

object ThemeFilesManager {

    private val dir = File(appContext.getExternalFilesDir(null), "theme").also { it.mkdirs() }

    private fun themeFile(theme: Theme.Custom) = File(dir, theme.name + ".json")

    fun newCustomBackgroundImages(): Triple<String, File, File> {
        val themeName = UUID.randomUUID().toString()
        val croppedImageFile = File(dir, "$themeName-cropped.png")
        val srcImageFile = File(dir, "$themeName-src")
        return Triple(themeName, croppedImageFile, srcImageFile)
    }

    fun newExtraBackgroundImages(themeName: String): Pair<File, File> {
        val slotId = UUID.randomUUID().toString().take(8)
        val croppedImageFile = File(dir, "$themeName-$slotId-cropped.png")
        val srcImageFile = File(dir, "$themeName-$slotId-src")
        return croppedImageFile to srcImageFile
    }

    fun saveThemeFiles(theme: Theme.Custom) {
        themeFile(theme).writeText(Json.encodeToString(CustomThemeSerializer, theme))
    }

    fun deleteThemeFiles(theme: Theme.Custom) {
        themeFile(theme).delete()
        theme.allBackgroundImages().forEach {
            File(it.croppedFilePath).delete()
            File(it.srcFilePath).delete()
        }
    }

    fun listThemes(): MutableList<Theme.Custom> {
        val files = dir.listFiles(FileFilter { it.extension == "json" }) ?: return mutableListOf()
        return files
            .sortedByDescending { it.lastModified() } // newest first
            .mapNotNull decode@{
                val (theme, migrated) = runCatching {
                    Json.decodeFromString(CustomThemeSerializer.WithMigrationStatus, it.readText())
                }.getOrElse { e ->
                    Timber.w("Failed to decode theme file ${it.absolutePath}: ${e.message}")
                    return@decode null
                }
                if (theme.backgroundImage != null) {
                    if (!File(theme.backgroundImage.croppedFilePath).exists() ||
                        !File(theme.backgroundImage.srcFilePath).exists()
                    ) {
                        Timber.w("Cannot find background image file for theme ${theme.name}")
                        return@decode null
                    }
                }
                val validExtras = theme.extraBackgroundImages.filter { extra ->
                    File(extra.croppedFilePath).exists() && File(extra.srcFilePath).exists()
                }
                val resolvedTheme = if (validExtras.size != theme.extraBackgroundImages.size) {
                    theme.copy(extraBackgroundImages = validExtras)
                } else {
                    theme
                }
                // Update the saved file if migration happens
                if (migrated || resolvedTheme !== theme) {
                    saveThemeFiles(resolvedTheme)
                }
                return@decode resolvedTheme
            }.toMutableList()
    }

    /**
     * [dest] will be closed on finished
     */
    fun exportTheme(theme: Theme.Custom, dest: OutputStream) =
        runCatching {
            ZipOutputStream(dest.buffered()).use { zipStream ->
                // we don't export the internal path of images
                fun stripPaths(bg: Theme.Custom.CustomBackground) = bg.copy(
                    croppedFilePath = bg.croppedFilePath.substringAfterLast('/'),
                    srcFilePath = bg.srcFilePath.substringAfterLast('/')
                )
                val tweakedTheme = theme.copy(
                    backgroundImage = theme.backgroundImage?.let(::stripPaths),
                    extraBackgroundImages = theme.extraBackgroundImages.map(::stripPaths)
                )
                val exportedEntries = HashSet<String>()
                fun writeImagePair(orig: Theme.Custom.CustomBackground) {
                    val croppedName = orig.croppedFilePath.substringAfterLast('/')
                    val srcName = orig.srcFilePath.substringAfterLast('/')
                    val croppedFile = File(orig.croppedFilePath)
                    val srcFile = File(orig.srcFilePath)
                    if (croppedFile.exists() && exportedEntries.add(croppedName)) {
                        zipStream.putNextEntry(ZipEntry(croppedName))
                        croppedFile.inputStream().use { it.copyTo(zipStream) }
                    }
                    if (srcFile.exists() && exportedEntries.add(srcName)) {
                        zipStream.putNextEntry(ZipEntry(srcName))
                        srcFile.inputStream().use { it.copyTo(zipStream) }
                    }
                }
                theme.allBackgroundImages().forEach(::writeImagePair)
                // write json
                zipStream.putNextEntry(ZipEntry("${tweakedTheme.name}.json"))
                zipStream.write(
                    Json.encodeToString(CustomThemeSerializer, tweakedTheme)
                        .encodeToByteArray()
                )
                // done
                zipStream.closeEntry()
            }
        }

    /**
     * @return (newCreated, theme, migrated)
     */
    fun importTheme(src: InputStream): Result<Triple<Boolean, Theme.Custom, Boolean>> =
        runCatching {
            ZipInputStream(src).use { zipStream ->
                withTempDir { tempDir ->
                    val extracted = zipStream.extract(tempDir)
                    val jsonFile = extracted.find { it.extension == "json" }
                        ?: errorRuntime(R.string.exception_theme_json)
                    val (decoded, migrated) = Json.decodeFromString(
                        CustomThemeSerializer.WithMigrationStatus,
                        jsonFile.readText()
                    )
                    if (ThemeManager.BuiltinThemes.find { it.name == decoded.name } != null)
                        errorRuntime(R.string.exception_theme_name_clash)
                    val oldTheme = ThemeManager.getTheme(decoded.name) as? Theme.Custom
                    val newCreated = oldTheme == null
                    val newTheme = if (decoded.backgroundImage != null) {
                        val oldPaths = oldTheme?.allBackgroundImages()?.flatMap {
                            listOf(it.srcFilePath, it.croppedFilePath)
                        }?.toSet().orEmpty()
                        val keptPaths = HashSet<String>()

                        fun restoreBg(bg: Theme.Custom.CustomBackground, required: Boolean): Theme.Custom.CustomBackground? {
                            val srcFile = File(dir, bg.srcFilePath.substringAfterLast('/'))
                            val extractedSrc = extracted.find { it.name == srcFile.name }
                            if (extractedSrc == null) {
                                if (required) errorRuntime(R.string.exception_theme_src_image)
                                return null
                            }
                            extractedSrc.copyTo(srcFile, overwrite = true)
                            val croppedFile = File(dir, bg.croppedFilePath.substringAfterLast('/'))
                            val extractedCropped = extracted.find { it.name == croppedFile.name }
                            if (extractedCropped == null) {
                                if (required) errorRuntime(R.string.exception_theme_cropped_image)
                                return null
                            }
                            extractedCropped.copyTo(croppedFile, overwrite = true)
                            keptPaths.add(srcFile.path)
                            keptPaths.add(croppedFile.path)
                            return bg.copy(croppedFilePath = croppedFile.path, srcFilePath = srcFile.path)
                        }

                        val restoredPrimary = restoreBg(decoded.backgroundImage, required = true)!!
                        val restoredExtras = decoded.extraBackgroundImages
                            .take(Theme.Custom.MAX_BACKGROUND_IMAGES - 1)
                            .mapNotNull { restoreBg(it, required = false) }
                        oldPaths.filter { it !in keptPaths }.forEach { File(it).delete() }
                        decoded.copy(
                            backgroundImage = restoredPrimary,
                            extraBackgroundImages = restoredExtras
                        )
                    } else {
                        decoded
                    }
                    saveThemeFiles(newTheme)
                    Triple(newCreated, newTheme, migrated)
                }
            }
        }

}
