/* SPDX-License-Identifier: GPL-3.0-only */
package org.fcitx.fcitx5.android.data.pinyin

import org.fcitx.fcitx5.android.FcitxApplication
import java.io.File

object CustomShuangpinManager {

    data class ValidationResult(
        val valid: Boolean,
        val schemeName: String?,
        val mappingCount: Int,
        val errorReason: String? = null
    )

    fun profileFile(): File {
        val base = FcitxApplication.getInstance().directBootAwareContext.let {
            it.getExternalFilesDir(null) ?: it.filesDir
        }
        return File(base, "config/pinyin/sp.dat")
    }

    fun exists(): Boolean = profileFile().let { it.isFile && it.length() > 0L }

    fun read(): String? {
        val file = profileFile()
        if (!file.isFile) return null
        return runCatching { file.readText(Charsets.UTF_8) }.getOrNull()
    }

    fun save(content: String): File {
        val normalized = content.replace("\r\n", "\n").replace('\r', '\n')
        val file = profileFile()
        file.parentFile?.mkdirs()
        file.writeText(normalized, Charsets.UTF_8)
        return file
    }

    fun delete(): Boolean {
        val file = profileFile()
        return !file.exists() || file.delete()
    }

    fun validate(content: String): ValidationResult {
        val normalized = content.replace("\r\n", "\n").replace('\r', '\n')
        if (normalized.isBlank()) {
            return ValidationResult(false, null, 0, "EMPTY")
        }
        var section = ""
        var schemeName: String? = null
        var hasSchemeSection = false
        var hasFinalOrInitialSection = false
        var mappingCount = 0

        for (rawLine in normalized.lineSequence()) {
            val line = rawLine.trim()
            if (line.isEmpty() || line.startsWith("#")) continue
            if (line.startsWith("[") && line.endsWith("]")) {
                section = line.substring(1, line.length - 1).trim()
                when (section) {
                    "方案" -> hasSchemeSection = true
                    "声母", "韵母", "音节", "零声母标识" -> hasFinalOrInitialSection = true
                }
                continue
            }
            val eq = line.indexOf('=')
            if (eq < 0) continue
            val key = line.substring(0, eq).trim()
            val value = line.substring(eq + 1).trim()
            if (section == "方案" && key == "方案名称" && value.isNotEmpty()) {
                schemeName = value
            } else if (section in setOf("声母", "韵母", "音节") && key.isNotEmpty() && value.isNotEmpty()) {
                mappingCount++
            }
        }

        if (!hasSchemeSection && !hasFinalOrInitialSection) {
            return ValidationResult(false, schemeName, mappingCount, "MISSING_SECTIONS")
        }
        if (mappingCount == 0) {
            return ValidationResult(false, schemeName, 0, "NO_MAPPINGS")
        }
        return ValidationResult(true, schemeName, mappingCount)
    }

    fun sampleTemplate(): String = """
        # Fcitx5 自定义双拼方案文件（sp.dat）
        # 保存后请在「双拼」设置中将“双拼方案”切换为「自定义」
        # 可按此格式填写任意双拼方案（如首道双拼、小鹤变体、个人自定义布局）

        [方案]
        方案名称=自定义双拼

        [零声母标识]
        # 填 * 表示自然码/小鹤风格零声母；填 o 表示以 o 引导；留空则按 [音节] 手动指定
        =*

        [声母]
        # 与自身字母相同的声母无需列出
        zh=v
        ch=i
        sh=u

        [韵母]
        # 韵母=对应按键（小写字母或分号）
        iu=q
        ei=w
        e=e
        uan=r
        ue=t
        ve=t
        un=y
        u=u
        i=i
        uo=o
        o=o
        ie=p
        a=a
        ong=s
        iong=s
        ai=d
        en=f
        eng=g
        ang=h
        an=j
        uai=k
        ing=k
        iang=l
        uang=l
        ou=z
        ia=x
        ua=x
        ao=c
        ui=v
        v=v
        in=b
        iao=n
        ian=m

        [音节]
        # 如方案需要自定义特定零声母或特殊音节（例如 e=ue），可在此逐行指定
    """.trimIndent() + "\n"
}
