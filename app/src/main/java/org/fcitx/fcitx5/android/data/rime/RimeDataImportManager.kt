/* SPDX-License-Identifier: GPL-3.0-only */
package org.fcitx.fcitx5.android.data.rime

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import org.fcitx.fcitx5.android.FcitxApplication
import java.io.BufferedInputStream
import java.io.File
import java.io.InputStream
import java.util.Locale
import java.util.zip.ZipInputStream

object RimeDataImportManager {

    private const val MAX_ZIP_ENTRIES = 2000
    private const val MAX_TOTAL_BYTES = 200L * 1024L * 1024L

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
        val entries = ArrayList<Pair<String, ByteArray>>()
        var totalBytes = 0L

        ZipInputStream(BufferedInputStream(input)).use { zis ->
            var count = 0
            while (true) {
                val entry = zis.nextEntry ?: break
                count++
                if (count > MAX_ZIP_ENTRIES) {
                    throw IllegalArgumentException("Archive contains too many entries (>$MAX_ZIP_ENTRIES)")
                }
                if (entry.isDirectory) {
                    zis.closeEntry()
                    continue
                }
                val safePath = sanitizeRelativePath(entry.name)
                if (safePath == null || !isSupportedRimeFileName(safePath)) {
                    zis.closeEntry()
                    continue
                }
                val data = zis.readBytes()
                totalBytes += data.size
                if (totalBytes > MAX_TOTAL_BYTES) {
                    throw IllegalArgumentException("Archive exceeds size limit (${MAX_TOTAL_BYTES / (1024 * 1024)} MB)")
                }
                entries.add(safePath to data)
                zis.closeEntry()
            }
        }

        if (entries.isEmpty()) {
            throw IllegalArgumentException("No supported Rime scheme/dictionary files found in archive")
        }

        val commonTop = detectCommonSingleTopDir(entries.map { it.first })
        val canonicalTarget = targetDir.canonicalFile
        val schemas = ArrayList<String>()

        for ((rawPath, bytes) in entries) {
            val finalRel = if (commonTop != null) rawPath.removePrefix("$commonTop/") else rawPath
            val safeRel = sanitizeRelativePath(finalRel) ?: continue
            val outFile = File(canonicalTarget, safeRel).canonicalFile
            if (!outFile.path.startsWith(canonicalTarget.path + File.separator) && outFile != canonicalTarget) {
                throw SecurityException("Blocked path traversal entry: $rawPath")
            }
            outFile.parentFile?.mkdirs()
            outFile.writeBytes(bytes)
            if (safeRel.endsWith(".schema.yaml", ignoreCase = true)) {
                schemas.add(safeRel.substringAfterLast('/'))
            }
        }

        return ImportSummary(
            importedFiles = entries.size,
            schemaFiles = schemas.sorted(),
            strippedTopDir = commonTop
        )
    }

    fun importDocumentUri(context: Context, uri: Uri, targetDir: File = rimeUserDir(context)): ImportSummary {
        val displayName = resolveDisplayName(context, uri) ?: "imported.yaml"
        val lower = displayName.lowercase(Locale.ROOT)
        val input = context.contentResolver.openInputStream(uri)
            ?: throw IllegalStateException("Cannot open selected document")
        return input.use { stream ->
            if (lower.endsWith(".zip")) {
                importZipStream(stream, targetDir)
            } else {
                val safeName = sanitizeRelativePath(displayName)?.substringAfterLast('/')
                    ?: throw IllegalArgumentException("Invalid file name: $displayName")
                if (!isSupportedRimeFileName(safeName)) {
                    throw IllegalArgumentException("Unsupported Rime file type: $safeName")
                }
                targetDir.mkdirs()
                val outFile = File(targetDir, safeName)
                outFile.outputStream().use { out -> stream.copyTo(out) }
                val schemas = if (safeName.endsWith(".schema.yaml", ignoreCase = true)) listOf(safeName) else emptyList()
                ImportSummary(importedFiles = 1, schemaFiles = schemas)
            }
        }
    }

    fun listUserFiles(targetDir: File = rimeUserDir()): List<UserFileItem> {
        if (!targetDir.exists()) return emptyList()
        val result = ArrayList<UserFileItem>()
        targetDir.walkTopDown()
            .onEnter { dir ->
                // Skip build cache & userdb directories so users focus on scheme/config files
                val name = dir.name
                name != "build" && !name.endsWith(".userdb")
            }
            .filter { it.isFile }
            .forEach { file ->
                val rel = file.relativeTo(targetDir).path.replace('\\', '/')
                if (rel != "installation.yaml" && rel != "user.yaml") {
                    result.add(UserFileItem(rel, file, file.length()))
                }
            }
        return result.sortedWith(
            compareByDescending<UserFileItem> { it.relativePath.endsWith(".schema.yaml") }
                .thenBy { it.relativePath }
        )
    }

    fun deleteUserFile(item: UserFileItem): Boolean = runCatching {
        item.file.delete()
    }.getOrDefault(false)

    fun clearBuildCache(targetDir: File = rimeUserDir()) {
        val buildDir = File(targetDir, "build")
        if (buildDir.exists()) {
            buildDir.deleteRecursively()
        }
    }

    private fun resolveDisplayName(context: Context, uri: Uri): String? {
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
