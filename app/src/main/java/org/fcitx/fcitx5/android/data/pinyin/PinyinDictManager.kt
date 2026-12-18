/*
 * SPDX-License-Identifier: LGPL-2.1-or-later
 * SPDX-FileCopyrightText: Copyright 2021-2023 Fcitx5 for Android Contributors
 */
package org.fcitx.fcitx5.android.data.pinyin

import org.fcitx.fcitx5.android.R
import org.fcitx.fcitx5.android.core.data.DataManager
import org.fcitx.fcitx5.android.data.pinyin.dict.BuiltinDictionary
import org.fcitx.fcitx5.android.data.pinyin.dict.LibIMEDictionary
import org.fcitx.fcitx5.android.data.pinyin.dict.PinyinDictionary
import org.fcitx.fcitx5.android.utils.appContext
import org.fcitx.fcitx5.android.utils.errorArg
import java.io.File
import java.io.IOException
import java.io.InputStream

object PinyinDictManager {

    private val pinyinDicDir = File(
        appContext.getExternalFilesDir(null)!!, "data/pinyin/dictionaries"
    ).also { it.mkdirs() }

    private val builtinPinyinDictDir = File(
        DataManager.dataDir, "usr/share/fcitx5/pinyin/dictionaries"
    )

    private val nativeDir = File(appContext.applicationInfo.nativeLibraryDir)

    private val scel2org5 by lazy { File(nativeDir, scel2org5Name) }

    fun listDictionaries(): List<PinyinDictionary> {
        val builtin = mutableListOf<PinyinDictionary>()
        builtinPinyinDictDir.listFiles()?.forEach {
            if (it.extension == PinyinDictionary.Type.LibIME.ext) {
                builtin.add(BuiltinDictionary(it))
            }
        }
        builtin.sortBy { it.name }
        val user = mutableListOf<PinyinDictionary>()
        pinyinDicDir.listFiles()?.forEach {
            PinyinDictionary.new(it)?.let { dict ->
                if (dict is LibIMEDictionary) {
                    user.add(dict)
                }
            }
        }
        user.sortBy { it.name }
        return builtin + user
    }

    @Synchronized
    fun importFromFile(file: File): Result<LibIMEDictionary> = runCatching {
        val raw = PinyinDictionary.new(file) ?: errorArg(R.string.exception_dict_filename, file.path)
        val name = file.nameWithoutExtension
        require(name.isNotBlank() && name != "." && name != "..")
        val dest = File(pinyinDicDir, "$name.dict")
        require(listDictionaries().none { it.name.equals(name, true) } && !dest.exists()) {
            appContext.getString(R.string.dict_already_exists)
        }
        // Conversion helpers clear their destination. Give them only a private staging path.
        val work = File(appContext.cacheDir, "py-" + java.util.UUID.randomUUID())
        check(work.mkdirs())
        try {
            val input = file.copyTo(File(work, "source." + raw.type.ext))
            val compiled = requireNotNull(PinyinDictionary.new(input)).toLibIMEDictionary(File(work, "result.dict"))
            check(compiled.file.length() > 0 && validCompiledDictionary(compiled.file.absolutePath)) {
                appContext.getString(R.string.import_invalid_pinyin)
            }
            check(dest.createNewFile())
            try {
                compiled.file.inputStream().use { src -> dest.outputStream().use { src.copyTo(it) } }
            } catch (failure: Exception) {
                dest.delete()
                throw failure
            }
            LibIMEDictionary(dest)
        } finally {
            work.listFiles()?.forEach { it.delete() }
            work.delete()
        }
    }

    fun importFromInputStream(stream: InputStream, name: String): Result<LibIMEDictionary> = runCatching {
        require(name == File(name).name && name != "." && name != ".." && !name.contains('\\'))
        val dir = File(appContext.cacheDir, "py-in-" + java.util.UUID.randomUUID())
        check(dir.mkdirs())
        val input = File(dir, name)
        try {
            stream.use { src -> input.outputStream().use { src.copyTo(it) } }
            importFromFile(input).getOrThrow()
        } finally {
            input.delete()
            dir.delete()
        }
    }

    fun sougouDictConv(src: String, dest: String) {
        val process = Runtime.getRuntime()
            .exec(
                arrayOf(scel2org5.absolutePath, "-o", dest, src),
                arrayOf("LD_LIBRARY_PATH=${nativeDir.absolutePath}")
            )
        process.waitFor()
        if (process.exitValue() != 0) {
            throw IOException(process.errorStream.bufferedReader().readText())
        }
    }

    @JvmStatic
    private external fun validCompiledDictionary(file: String): Boolean

    @JvmStatic
    external fun pinyinDictConv(src: String, dest: String, mode: Boolean)

    const val MODE_BIN_TO_TXT = true
    const val MODE_TXT_TO_BIN = false
    private const val scel2org5Name = "libscel2org5.so"

}