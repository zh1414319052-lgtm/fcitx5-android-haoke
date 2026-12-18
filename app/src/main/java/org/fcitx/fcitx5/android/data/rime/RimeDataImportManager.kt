/* SPDX-License-Identifier: GPL-3.0-only */
package org.fcitx.fcitx5.android.data.rime

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import org.fcitx.fcitx5.android.FcitxApplication
import java.io.File
import java.io.InputStream
import java.util.Locale

object RimeDataImportManager {

    private val ALLOWED_EXTENSIONS = setOf(
        "yaml", "yml", "txt", "lua", "gram", "ocd", "ocd2", "json", "bin", "csv", "schema", "dict"
    )

    data class ImportSummary(
        val importedFiles: Int,
        val schemaFiles: List<String>,
        val strippedTopDir: String? = null
    )

    data class UserFileItem(
        val relativePath: String,
        val file: File,
        val sizeBytes: Long
    )

    fun rimeUserDir(context: Context = FcitxApplication.getInstance().directBootAwareContext): File {
        val base = context.getExternalFilesDir(null) ?: context.filesDir
        return File(base, "data/rime").apply { mkdirs() }
    }

    /**
     * Validates a zip/relative path and rejects Zip Slip traversal, absolute roots,
     * macOS metadata entries, and empty segments.
     */
    fun sanitizeRelativePath(rawPath: String): String? {
        val normalized = rawPath.replace('\\', '/').trim()
        if (normalized.isEmpty()) return null
        val trimmed = normalized.trimStart('/')
        if (trimmed.isEmpty()) return null
        val parts = trimmed.split('/')
        val clean = ArrayList<String>(parts.size)
        for (part in parts) {
            if (part.isEmpty() || part == ".") continue
            if (part == ".." || part.contains('\u0000')) return null
            clean.add(part)
        }
        if (clean.isEmpty()) return null
        val first = clean.first()
        if (first == "__MACOSX" || clean.last() == ".DS_Store" || clean.last().startsWith("._")) {
            return null
        }
        return clean.joinToString("/")
    }

    fun isSupportedRimeFileName(path: String): Boolean {
        val name = path.substringAfterLast('/')
        if (name.isEmpty()) return false
        val ext = name.substringAfterLast('.', "").lowercase(Locale.ROOT)
        return ext in ALLOWED_EXTENSIONS
    }

    /**
     * Detects whether all zip entries are wrapped inside one common top-level directory
     * (common for downloaded scheme archives like `flypy-rime/flypy.schema.yaml`).
     */
    fun detectCommonSingleTopDir(paths: List<String>): String? {
        if (paths.isEmpty()) return null
        var candidate: String? = null
        for (path in paths) {
            val slash = path.indexOf('/')
            if (slash <= 0) return null
            val top = path.substring(0, slash)
            if (candidate == null) {
                candidate = top
            } else if (candidate != top) {
                return null
            }
        }
        return candidate
    }

    fun importZipStream(input: InputStream, targetDir: File): ImportSummary {
        targetDir.mkdirs()
        ImportBatch(targetDir, targetDir).use { batch ->
            batch.read("archive.zip", input)
            batch.apply()
            val written = batch.entries.filter { it.state == ImportBatch.State.WRITTEN }
            return ImportSummary(written.size, written.filter { it.schema != null }.map { it.path }.sorted(), batch.stripped)
        }
    }

    internal fun protectedDirectory(name: String) =
        name.startsWith('.') || name in setOf("build", "sync", "trash", "installation") || name.endsWith(".userdb")

    internal fun protectedFile(name: String) = name.startsWith('.') ||
        name in setOf("installation.yaml", "user.yaml", "haoke_pinyin_t9.schema.yaml", "haoke_pinyin_t9.dict.yaml")

    fun listUserFiles(targetDir: File = rimeUserDir()): List<UserFileItem> {
        if (!targetDir.exists()) return emptyList()
        val result = ArrayList<UserFileItem>()
        targetDir.walkTopDown()
            .onEnter { dir ->
                dir == targetDir || (!protectedDirectory(dir.name.lowercase()) &&
                    runCatching { dir.canonicalFile == File(dir.parentFile!!.canonicalFile, dir.name) }.getOrDefault(false))
            }
            .filter { it.isFile && !protectedFile(it.name.lowercase()) &&
                runCatching { it.canonicalFile == File(it.parentFile!!.canonicalFile, it.name) }.getOrDefault(false) }
            .forEach { file ->
                val rel = file.relativeTo(targetDir).path.replace('\\', '/')
                result.add(UserFileItem(rel, file, file.length()))
            }
        return result.sortedWith(
            compareByDescending<UserFileItem> { it.relativePath.endsWith(".schema.yaml") }
                .thenBy { it.relativePath }
        )
    }

    fun deleteUserFile(item: UserFileItem): Boolean = runCatching {
        item.file.delete()
    }.getOrDefault(false)

    fun resolveDisplayName(context: Context, uri: Uri): String? {
        runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) return cursor.getString(idx)
                }
            }
        }
        return uri.lastPathSegment?.substringAfterLast('/')
    }
}
