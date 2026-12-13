/* SPDX-License-Identifier: GPL-3.0-only */
package org.fcitx.fcitx5.android.data.keyboard

import org.fcitx.fcitx5.android.input.keyboard.T9PinyinCatalog
import org.fcitx.fcitx5.android.utils.appContext
import timber.log.Timber
import java.io.File

/**
 * Offline T9 English & user-custom English vocabulary for 9-key Pinyin mode.
 * Allows typing common tech/daily English terms (e.g. fcitx, linux, android, github)
 * as well as user-defined custom English words directly on the 9-key keypad.
 */
object NineKeyEnglishCatalog {

    private const val FILE_NAME = "nine_key_english_words.txt"
    private const val MAX_CUSTOM_WORDS = 2000

    val builtInWords: List<String> = listOf(
        // Tech, Linux & IME terms frequently requested by users
        "fcitx", "Fcitx5", "linux", "Linux", "android", "Android", "github", "GitHub",
        "rime", "Rime", "haoke", "ubuntu", "debian", "arch", "fedora", "gentoo",
        "nixos", "manjaro", "kde", "gnome", "wayland", "xorg", "kernel", "root",
        "sudo", "bash", "zsh", "shell", "ssh", "git", "commit", "push", "pull",
        "merge", "branch", "issue", "patch", "build", "debug", "release", "beta",
        "alpha", "docker", "nginx", "redis", "mysql", "sqlite", "postgres", "mongo",
        "python", "java", "kotlin", "rust", "golang", "swift", "cmake", "gradle",
        "clang", "llvm", "gcc", "vim", "neovim", "emacs", "vscode", "idea", "termux",
        "magisk", "ksu", "adb", "fastboot", "apk", "aab", "zip", "tar", "pdf", "png",
        "jpg", "mp3", "mp4", "mkv", "flac", "json", "yaml", "toml", "xml", "html",
        "css", "http", "https", "url", "uri", "dns", "vpn", "proxy", "ipv6", "tcp",
        "udp", "api", "sdk", "ndk", "abi", "arm64", "cpu", "gpu", "npu", "ram", "rom",
        "ssd", "usb", "hdmi", "wifi", "WiFi", "bluetooth", "nfc", "gps", "oled", "lcd",
        "windows", "Windows", "macos", "macOS", "ipad", "iPad", "iphone", "iPhone",
        "apple", "google", "huawei", "xiaomi", "honor", "oppo", "vivo", "samsung",
        "oneplus", "realme", "lenovo", "asus", "sony", "steam", "bilibili", "wechat",
        "WeChat", "alipay", "taobao", "douyin", "tiktok", "youtube", "telegram",
        "discord", "twitter", "reddit", "openai", "claude", "gemini", "deepseek",
        "qwen", "chatgpt", "copilot", "cursor", "codex",
        // Everyday English words
        "ok", "OK", "app", "App", "yes", "no", "hi", "hey", "hello", "bye", "thanks",
        "thank", "sorry", "please", "good", "nice", "cool", "great", "best", "love",
        "like", "help", "need", "want", "make", "work", "home", "time", "today",
        "name", "user", "admin", "login", "email", "phone", "code", "file", "open",
        "close", "save", "edit", "copy", "paste", "undo", "redo", "clear", "reset",
        "start", "stop", "play", "pause", "next", "back", "done", "test", "bug", "fix",
        "update", "version", "install", "download", "upload", "share", "search",
        "music", "video", "photo", "image", "game", "book", "note", "plan", "list",
        "menu", "mode", "auto", "dark", "light", "theme", "font", "size", "width",
        "height", "left", "right", "center", "split", "compact", "tablet", "stylus",
        "qq", "QQ", "vip", "VIP", "diy", "DIY", "ppt", "PPT", "word", "excel", "wps"
    )

    private val validWordRegex = Regex("^[A-Za-z][A-Za-z0-9_.-]{0,31}$")

    @Volatile
    private var cachedCustomWords: List<String>? = null

    private data class IndexedEntry(
        val word: String,
        val digits: String,
        val isCustom: Boolean
    )

    @Volatile
    private var cachedIndex: List<IndexedEntry>? = null

    private fun storageFile(): File = File(appContext.filesDir, FILE_NAME)

    fun digitsForWord(word: String): String = buildString(word.length) {
        for (ch in word) {
            val d = T9PinyinCatalog.digitForLetter(ch)
            if (d != null) {
                append(d)
            } else if (ch in '2'..'9') {
                append(ch)
            }
        }
    }

    fun parseCustomWordsText(raw: String): List<String> {
        val seenLower = LinkedHashSet<String>()
        val result = ArrayList<String>()
        raw.split('\n', '\r', ',', ';', ' ', '\t').forEach { token ->
            val word = token.trim()
            if (word.length >= 2 && validWordRegex.matches(word)) {
                val digits = digitsForWord(word)
                if (digits.length >= 2 && seenLower.add(word)) {
                    result.add(word)
                    if (result.size >= MAX_CUSTOM_WORDS) return result
                }
            }
        }
        return result
    }

    fun getCustomWords(): List<String> {
        cachedCustomWords?.let { return it }
        val loaded = runCatching {
            val file = storageFile()
            if (!file.exists()) emptyList()
            else parseCustomWordsText(file.readText(Charsets.UTF_8))
        }.getOrElse {
            Timber.w(it, "Failed to read custom 9-key English words")
            emptyList()
        }
        cachedCustomWords = loaded
        return loaded
    }

    fun saveCustomWords(rawText: String): List<String> {
        val parsed = parseCustomWordsText(rawText)
        cachedCustomWords = parsed
        cachedIndex = null
        runCatching {
            storageFile().writeText(parsed.joinToString("\n"), Charsets.UTF_8)
        }.onFailure {
            Timber.w(it, "Failed to write custom 9-key English words")
        }
        return parsed
    }

    private fun getIndex(customWords: List<String> = getCustomWords()): List<IndexedEntry> {
        if (customWords === cachedCustomWords) {
            cachedIndex?.let { return it }
        }
        val seen = LinkedHashSet<String>()
        val entries = ArrayList<IndexedEntry>(customWords.size + builtInWords.size)
        for (w in customWords) {
            if (seen.add(w)) {
                val d = digitsForWord(w)
                if (d.length >= 2) entries.add(IndexedEntry(w, d, isCustom = true))
            }
        }
        for (w in builtInWords) {
            if (seen.add(w)) {
                val d = digitsForWord(w)
                if (d.length >= 2) entries.add(IndexedEntry(w, d, isCustom = false))
            }
        }
        if (customWords === cachedCustomWords) {
            cachedIndex = entries
        }
        return entries
    }

    /**
     * Matches T9 digit sequence [digits] against custom and built-in English words.
     * Exact matches always come before prefix matches; custom words always outrank built-in words.
     */
    fun matchDigits(
        digits: String,
        limit: Int = 4,
        customWords: List<String> = getCustomWords()
    ): List<String> {
        val clean = digits.filter { it in '2'..'9' }
        if (clean.length < 2 || limit <= 0) return emptyList()
        val entries = getIndex(customWords)
        val exactCustom = ArrayList<String>()
        val exactBuiltin = ArrayList<String>()
        val prefixCustom = ArrayList<String>()
        val prefixBuiltin = ArrayList<String>()
        for (entry in entries) {
            if (entry.digits == clean) {
                if (entry.isCustom) exactCustom.add(entry.word) else exactBuiltin.add(entry.word)
            } else if (clean.length >= 3 && entry.digits.startsWith(clean)) {
                if (entry.isCustom) prefixCustom.add(entry.word) else prefixBuiltin.add(entry.word)
            }
        }
        val out = ArrayList<String>(limit)
        fun addAllFrom(src: List<String>) {
            for (w in src) {
                if (out.size >= limit) return
                out.add(w)
            }
        }
        addAllFrom(exactCustom)
        addAllFrom(exactBuiltin)
        addAllFrom(prefixCustom)
        addAllFrom(prefixBuiltin)
        return out
    }
}
