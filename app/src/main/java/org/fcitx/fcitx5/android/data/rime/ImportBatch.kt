/* SPDX-License-Identifier: GPL-3.0-only */
package org.fcitx.fcitx5.android.data.rime

import java.io.BufferedInputStream
import java.io.Closeable
import java.io.File
import java.io.InputStream
import java.util.UUID
import java.util.zip.ZipInputStream

/**
 * Prepare outside the live profile, with a bounded streaming reader. Scan the staged
 * bytes once and consume exactly those bytes on confirmation, even for cloud URIs.
 */
class ImportBatch(
    cache: File,
    private val destination: File,
    private val pinyinNames: Set<String> = emptySet()
) : Closeable {
    enum class Kind { SCHEMA, DICTIONARY, RIME, PINYIN, TABLE, SHUANGPIN, UNSUPPORTED }
    enum class State { READY, SKIP, FAILED, WRITTEN }
    enum class Issue { NONE, PROTECTED, EXISTS, INVALID, EMPTY, MISSING, BAD_SCHEMA, WRONG_ENGINE, READ, WRITE, LIMIT }
    data class Entry(
        val path: String,
        val kind: Kind,
        val temporary: File? = null,
        var state: State = State.READY,
        var issue: Issue = Issue.NONE,
        var hint: String = "",
        var schema: String? = null
    ) {
        fun reject(reason: Issue, detail: String = "", skip: Boolean = false) {
            state = if (skip) State.SKIP else State.FAILED
            issue = reason
            hint = detail.take(240)
        }
    }
    private val staging = File(cache, "ime-import-" + UUID.randomUUID()).apply { check(mkdirs()) }
    val entries = arrayListOf<Entry>()
    private val taken = hashSetOf<String>()
    var stripped: String? = null
        private set
    private var size = 0L
    private var count = 0
    private val work = ByteArray(32 * 1024)
    private class TooLarge : Exception()
    private fun stream(input: InputStream, output: File?) {
        val dest = output?.outputStream()?.buffered()
        try {
            while (true) {
                val n = input.read(work)
                if (n < 0) break
                size += n
                if (size > 200L * 1024 * 1024) throw TooLarge()
                dest?.write(work, 0, n)
            }
        } finally { dest?.close() }
    }

    private fun stage(input: InputStream): File =
        File(staging, "input-" + UUID.randomUUID()).also { stream(input, it) }

    fun failed(name: String, error: Exception) {
        entries += Entry(name, Kind.UNSUPPORTED).apply {
            reject(if (error is TooLarge) Issue.LIMIT else Issue.READ, error.localizedMessage.orEmpty())
        }
    }

    fun read(name: String, input: InputStream) {
        try {
            if (name.endsWith(".zip", true)) zip(input, name)
            else {
                if (++count > 2000) throw TooLarge()
                val path = RimeDataImportManager.sanitizeRelativePath(name)
                if (path == null || '/' in path || name != path) {
                    entries += Entry(name, Kind.UNSUPPORTED).apply { reject(Issue.INVALID) }
                } else add(path, stage(input), false)
            }
        } catch (ex: Exception) { failed(name, ex) }
    }

    private fun zip(input: InputStream, name: String) {
        val files = arrayListOf<Pair<String, File>>()
        ZipInputStream(BufferedInputStream(input)).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                if (++count > 2000) throw TooLarge()
                val path = RimeDataImportManager.sanitizeRelativePath(entry.name)
                when {
                    entry.isDirectory -> stream(zip, null)
                    path == null || entry.name.startsWith('/') || entry.name.startsWith('\\') ||
                        !RimeDataImportManager.isSupportedRimeFileName(path) -> {
                        entries += Entry(entry.name, Kind.UNSUPPORTED).apply { reject(Issue.INVALID, skip = true) }
                        stream(zip, null)
                    }
                    else -> files.add(path to stage(zip))
                }
                zip.closeEntry()
            }
        }
        if (files.isEmpty()) {
            entries += Entry(name, Kind.UNSUPPORTED).apply { reject(Issue.EMPTY) }
            return
        }
        val top = RimeDataImportManager.detectCommonSingleTopDir(files.map { it.first })
            ?.takeUnless { it.lowercase() in setOf("opencc", "lua") || RimeDataImportManager.protectedDirectory(it.lowercase()) }
        stripped = top
        for ((rel, file) in files) add(if (top != null) rel.removePrefix("$top/") else rel, file, true)
    }

    private fun add(path: String, file: File, zip: Boolean) {
        val lower = path.lowercase()
        val kind = when {
            lower.endsWith(".schema.yaml") -> Kind.SCHEMA
            lower.endsWith(".dict.yaml") -> Kind.DICTIONARY
            lower.endsWith(".main.dict") || lower.endsWith(".conf") -> Kind.TABLE
            lower == "sp.dat" -> Kind.SHUANGPIN
            !zip && (lower.endsWith(".dict") || lower.endsWith(".scel") || lower.endsWith(".txt")) -> Kind.PINYIN
            RimeDataImportManager.isSupportedRimeFileName(path) -> Kind.RIME
            else -> Kind.UNSUPPORTED
        }
        val item = Entry(path, kind, file)
        entries += item
        val key = if (kind == Kind.PINYIN) "py:" + lower.substringBeforeLast('.') else "r:$lower"
        when {
            path.length > 240 || ':' in path || path.any { it.code < 32 } || path.split('/').any { it.startsWith('.') || it.isBlank() } ->
                item.reject(Issue.INVALID)
            file.length() == 0L -> item.reject(Issue.EMPTY)
            kind == Kind.UNSUPPORTED -> item.reject(Issue.INVALID)
            kind == Kind.TABLE || kind == Kind.SHUANGPIN -> item.reject(Issue.WRONG_ENGINE, skip = true)
            RimeDataImportManager.protectedFile(lower.substringAfterLast('/')) ||
                lower.split('/').any { RimeDataImportManager.protectedDirectory(it) } ->
                item.reject(Issue.PROTECTED, skip = true)
            !taken.add(key) || (kind == Kind.PINYIN && lower.substringBeforeLast('.') in pinyinNames) ||
                (kind != Kind.PINYIN && File(destination, path).exists()) -> item.reject(Issue.EXISTS, skip = true)
            kind == Kind.SCHEMA -> {
                val id = schemaId(file)
                if (id == null || path != "$id.schema.yaml") item.reject(Issue.BAD_SCHEMA, id.orEmpty())
                else item.schema = id
            }
        }
    }

    fun validate() {
        val files = entries.filter { it.state == State.READY }.map { it.path }.toSet()
        for (e in entries) if (e.state == State.READY && e.kind == Kind.SCHEMA) {
            val missing = missingDictionaries(requireNotNull(e.temporary), destination, files)
            if (missing.isNotEmpty()) e.reject(Issue.MISSING, missing.joinToString())
        }
    }

    /** No replacing writes. Check again at confirmation time for concurrent imports. */
    fun apply(pinyin: (File, String) -> Unit = { _, _ -> error("Pinyin handler missing") }) {
        validate()
        for (e in entries.sortedBy { it.kind == Kind.SCHEMA }) {
            if (e.state != State.READY) continue
            try {
                val src = requireNotNull(e.temporary)
                if (e.kind == Kind.PINYIN) pinyin(src, e.path)
                else {
                    if (e.kind == Kind.SCHEMA) {
                        val missing = missingDictionaries(src, destination)
                        if (missing.isNotEmpty()) { e.reject(Issue.MISSING, missing.joinToString()); continue }
                    }
                    val base = destination.canonicalFile
                    val out = File(base, e.path).canonicalFile
                    require(out.path.startsWith(base.path + File.separator))
                    out.parentFile?.mkdirs()
                    if (!out.createNewFile()) { e.reject(Issue.EXISTS, skip = true); continue }
                    try {
                        src.inputStream().use { input -> out.outputStream().use { input.copyTo(it) } }
                    } catch (ex: Exception) {
                        out.delete()
                        throw ex
                    }
                }
                e.state = State.WRITTEN
            } catch (ex: Exception) { e.reject(Issue.WRITE, ex.localizedMessage.orEmpty()) }
        }
    }

    override fun close() {
        staging.listFiles()?.forEach { it.delete() }
        staging.delete()
    }

    companion object {
        private val schemaPattern = Regex("""(?m)^[ \t]*schema_id[ \t]*:[ \t]*["']?([A-Za-z0-9_-][A-Za-z0-9_.-]{0,95})["']?[ \t]*(?:#.*)?$""")
        private val dictPattern = Regex("""(?m)^[ \t]*dictionary[ \t]*:[ \t]*["']?([A-Za-z0-9_.-]+)["']?[ \t]*(?:#.*)?$""")
        private fun header(file: File) = file.bufferedReader().use { reader ->
            val data = CharArray(128 * 1024)
            var n = 0
            while (n < data.size) {
                val count = reader.read(data, n, data.size - n)
                if (count < 0) break
                n += count
            }
            String(data, 0, n)
        }
        fun schemaId(file: File): String? = schemaPattern.find(header(file))?.groupValues?.get(1)
            ?.takeUnless { ".." in it || it == "haoke_pinyin_t9" }
        fun missingDictionaries(file: File, dest: File, incoming: Set<String> = emptySet()) =
            dictPattern.findAll(header(file)).map { it.groupValues[1] }.distinct()
                .filterNot { it in setOf("luna_pinyin", "stroke", "haoke_pinyin_t9", "null") }
                .map { "$it.dict.yaml" }
                .filterNot { it in incoming || File(dest, it).isFile }.toList()
    }
}
