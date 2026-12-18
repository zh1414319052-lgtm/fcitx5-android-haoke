/* SPDX-License-Identifier: GPL-3.0-only */
package org.fcitx.fcitx5.android

import org.fcitx.fcitx5.android.input.keyboard.*
import org.fcitx.fcitx5.android.data.rime.ImportBatch
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class HaokeV8Test {
    @get:Rule val temp = TemporaryFolder()

    private val xh = DoublePinyin("xiaohe")
    private val zr = DoublePinyin("ziranma")
    companion object {
        private val index by lazy {
            val file = File("src/main/assets/keyboard/phrases.tsv")
            file.bufferedReader().use { LocalLexicon.load(it) }
        }
    }

    @Test fun naturalAndXiaoheAndZeroInitials() {
        assertEquals("ni", xh.letters("ni"))
        assertEquals("hc", xh.letters("hao"))
        assertEquals("hk", zr.letters("hao"))
        assertEquals("6442", xh.digits("ni") + xh.digits("hao"))
        assertEquals("6445", zr.digits("ni") + zr.digits("hao"))
        assertEquals("vs", xh.letters("zhong"))
        assertEquals("vh", xh.letters("zhang"))
        assertEquals("an", xh.letters("an"))
        for (codec in listOf(xh, zr)) {
            for ((s, d) in mapOf("an" to "26", "en" to "36", "er" to "37", "ai" to "24", "o" to "66")) {
                assertEquals(d, codec.digits(s))
                assertTrue(s in codec.byDigits.getValue(d))
            }
        }
        assertEquals("oo", zr.letters("o"))
        assertEquals("ah", xh.letters("ang"))
        assertEquals("lv", xh.letters("lv"))
        assertEquals("lt", zr.letters("lve"))
        assertTrue(xh.byDigits.getValue("64").contains("ni"))
        assertTrue(xh.byDigits.getValue("64").size > 1)
    }

    @Test fun customMapDoesNotOverwriteTheBaseProfile() {
        val changed = DoublePinyin("xiaohe", mapOf("i.n" to '9', "f.ao" to '8'))
        assertEquals("9448", changed.digits("ni") + changed.digits("hao"))
        assertEquals("6442", xh.digits("ni") + xh.digits("hao"))
        val roundTrip = DoublePinyin("xiaohe", DoublePinyin.parse(changed.serialize())!!)
        assertEquals(changed.mapping, roundTrip.mapping)
        assertNull(DoublePinyin.parse("i.n=1"))
        assertNull(DoublePinyin.parse("i.n=9 i.n=8"))
        assertNull(DoublePinyin.parse("i.bad=4"))
        assertEquals("你好", index.matches(changed, "9448", mapOf(0 to "ni", 1 to "hao")).first().word)
    }

    @Test fun backspaceUndoesOnlyOneKeyOrOneReading() {
        val c = DoubleComposition(xh)
        "6442".forEach { assertTrue(c.digit(it)) }
        assertTrue(c.pin("ni"))
        assertFalse(c.pin("zhong"))
        assertTrue(c.pin("hao"))
        assertTrue(c.back())
        assertEquals(mapOf(0 to "ni"), c.locked)
        assertEquals("6442", c.raw)
        assertTrue(c.back())
        assertTrue(c.locked.isEmpty())
        assertTrue(c.back())
        assertEquals("644", c.raw)
        c.consume(1)
        assertEquals("4", c.raw)
        assertTrue(c.back())
        assertFalse(c.active)
        assertFalse(c.back())
        assertFalse(c.digit('1'))
        repeat(32) { assertTrue(c.digit('2')) }
        assertFalse(c.digit('9'))
    }

    @Test fun undoAfterPartialCommitKeepsUnconsumedDigits() {
        val c = DoubleComposition(xh)
        "644226".forEach { assertTrue(c.digit(it)) }
        for (reading in listOf("ni", "hao", "an")) assertTrue(c.pin(reading))
        c.consume(1)
        assertEquals(mapOf(0 to "hao", 1 to "an"), c.locked)
        assertTrue(c.back())
        assertEquals("4226", c.raw)
        assertEquals(mapOf(0 to "hao"), c.locked)
        assertTrue(c.back())
        assertTrue(c.locked.isEmpty())
        assertTrue(c.back())
        assertEquals("422", c.raw)
    }

    @Test fun phrasesAndNamesWorkEvenWithExplicitDisambiguation() {
        for (codec in listOf(xh, zr)) {
            for ((phrase, py) in mapOf("你好" to "ni hao", "张三" to "zhang san", "李明" to "li ming",
                "小企鹅" to "xiao qi e", "中国" to "zhong guo", "我爱你" to "wo ai ni")) {
                val parts = py.split(' ')
                val code = parts.joinToString("") { codec.digits(it)!! }
                val list = index.matches(codec, code, emptyMap())
                assertTrue("$phrase $code", list.any { it.word == phrase })
                val filtered = index.matches(codec, code, parts.withIndex().associate { it.index to it.value })
                assertTrue(filtered.take(3).any { it.word == phrase })
                assertTrue(filtered.all { py.startsWith(it.reading) })
                println("9-key " + codec.preset + " " + code + " " + phrase + " rank=" + (1 + list.indexOfFirst { it.word == phrase }))
            }
        }
    }

    @Test fun offlineRepairIsOptionalAndDoesNotReplaceCorrectWords() {
        fun fix(raw: String, preset: String? = null, native: List<String> = emptyList()) =
            index.suggest(raw, preset, setOf("linux", "github", "http", "android"), native)
        for (correct in listOf("nihao", "zhongguo", "yeshi", "meiyou", "zhangsan", "linux", "github", "http", "android"))
            assertTrue(correct, fix(correct).isEmpty())
        for (typo in listOf("nihao".replace("ha","ga"), "nihap", "nihoa")) {
            assertTrue("$typo " + fix(typo), "你好" in fix(typo))
        }
        assertTrue("你好" in fix("nihx", "xiaohe"))
        // nihL is exact 你还. nihI is a slip from nihK, not a valid syllable.
        assertTrue(fix("nihl", "ziranma").isEmpty())
        assertTrue("你好" in fix("nihi", "ziranma"))
        assertTrue(fix("nihc", "xiaohe").isEmpty())
        assertTrue(fix("nihx", "custom").isEmpty())
        assertTrue(fix("nihap", native = listOf("你好")).isEmpty())
        assertTrue(fix("http://a").isEmpty())
        assertTrue(fix("1").isEmpty())
        assertEquals(listOf("也是"), fix("yes"))
        assertEquals(listOf("没有"), fix("my"))
        assertTrue(fix("my", native = listOf("没有")).isEmpty())
    }

    @Test fun exactTechnicalWordsAreAvailableWithoutReplacingPinyin() {
        val latin = setOf("github", "linux", "fcitx", "android", "kotlin", "yes", "an", "app")
        for (raw in listOf("github", "linux", "fcitx", "android", "kotlin")) {
            assertEquals(raw, listOf(raw), index.supplemental(raw, null, latin, listOf("首选")))
            assertTrue(index.supplemental(raw, null, latin, listOf(raw.uppercase())).isEmpty())
            assertTrue(index.supplemental(raw, "xiaohe", latin, emptyList()).isEmpty())
        }
        assertEquals(listOf("也是"), index.supplemental("yes", null, latin, emptyList()))
        assertTrue(index.supplemental("an", null, latin, emptyList()).isEmpty())
    }

    @Test fun letterAndLegendsRemainDisjointWhenKeySizeChanges() {
        for (w in listOf(4, 22, 36, 72, 120, 270)) for (h in listOf(8, 25, 37, 48, 76, 96, 140, 260)) {
            for (position in 0..3) for (d in listOf(.75f, 1f, 2f, 3.5f)) for (m in listOf(0, 6, 24)) {
                val layout = KeyLegendGeometry.place(w, h, m, m, d, position >= 2, position % 2 == 1)
                val letter = layout.letter
                assertTrue(letter.top < letter.bottom && letter.left < letter.right)
                layout.lower?.let {
                    assertTrue(it.top >= letter.bottom && it.bottom <= h)
                    if (h >= 25) assertTrue(it.top > letter.bottom)
                }
                layout.corner?.let { assertTrue(it.left >= letter.right && it.right <= w) }
                if (position == 0) assertEquals(w, letter.left + letter.right)
            }
        }
    }

    @Test fun floatingCoordinatesClampSnapAndRestoreAcrossDisplayChanges() {
        val phone = FloatingGeometry(5, 44, 1050, 2030, 3f, 120, 102)
        val p = FloatingPosition.decode("", false)
        val initial = phone.place(p)
        val dock = phone.drag(initial, 8000, -7000, false, true)
        assertEquals(1f, dock.x, 0f)
        assertEquals(0f, dock.y, 0f)
        assertEquals(dock, FloatingPosition.decode(dock.encode(), false))
        assertEquals(p, FloatingPosition.decode("NaN,1,2,33", false))
        val compact = FloatingGeometry(4, 8, 437, 230, 2f, 88, 62)
        val box = compact.place(dock)
        assertEquals(4, box.x)
        assertEquals(8, box.y)
        assertTrue(box.width <= 437 && box.height <= 230)
        val moved = phone.place(phone.drag(initial, -9000, 9000, false, true))
        val larger = phone.place(phone.drag(moved, 1000, -1000, true, true))
        assertTrue(larger.width >= moved.width)
        assertEquals(moved.y + moved.height, larger.y + larger.height)
        assertNotEquals(FloatingPosition.decode("", true), p)
    }

    private fun archive(vararg rows: Pair<String, String>) = ByteArrayOutputStream().apply {
        ZipOutputStream(this).use { zip ->
            for ((path, data) in rows) {
                zip.putNextEntry(ZipEntry(path))
                zip.write(data.toByteArray())
                zip.closeEntry()
            }
        }
    }.toByteArray()

    @Test fun rimeCachesAndTrashAreNotUserSchemes() {
        val data = temp.newFolder()
        val hidden = listOf("sync", "build", "trash", "installation", ".test", "old.userdb")
        for (dir in hidden) data.resolve(dir).apply { mkdirs() }.resolve("test.schema.yaml").writeText("stale")
        for (file in listOf("installation.yaml", "haoke_pinyin_t9.schema.yaml", "user.yaml", ".settings"))
            data.resolve(file).writeText("private")
        data.resolve("test.schema.yaml").writeText("real")
        val files = org.fcitx.fcitx5.android.data.rime.RimeDataImportManager.listUserFiles(data)
        assertEquals(listOf("test.schema.yaml"), files.map { it.relativePath })
        for (dir in hidden) ImportBatch(temp.root, data).use {
            it.read("archive.zip", archive("$dir/stale.dict.yaml" to "bad").inputStream())
            it.apply()
            assertTrue(it.entries.none { row -> row.state == ImportBatch.State.WRITTEN })
        }
    }

    @Test fun mixedImportDoesNotOverwriteProfilesAndSurfacesBadFiles() {
        val data = temp.newFolder()
        val old = data.resolve("default.custom.yaml").apply { writeText("keep me") }
        val zip = archive(
            "x/default.custom.yaml" to "changed",
            "x/demo.schema.yaml" to "schema:\n  schema_id: demo\ntranslator:\n  dictionary: fixture",
            "x/fixture.dict.yaml" to "name: fixture",
            "x/missing.schema.yaml" to "schema:\n  schema_id: missing\n  dictionary: absent",
            "x/user.yaml" to "do not write",
            "../escape.yaml" to "do not write"
        )
        ImportBatch(temp.root, data).use { batch ->
            batch.read("mix.zip", zip.inputStream())
            batch.validate()
            assertEquals(2, batch.entries.count { it.state == ImportBatch.State.READY })
            assertEquals(3, batch.entries.count { it.state == ImportBatch.State.SKIP })
            assertEquals(ImportBatch.Issue.MISSING, batch.entries.single { it.schema == "missing" }.issue)
            assertEquals(1, data.listFiles()!!.size)
            batch.apply()
            assertEquals(2, batch.entries.count { it.state == ImportBatch.State.WRITTEN })
            assertEquals("keep me", old.readText())
            assertFalse(data.resolve("user.yaml").exists())
            assertFalse(temp.root.resolve("escape.yaml").exists())
        }
    }

    @Test fun cancelAndConcurrentImportLeavePreviouslySavedFilesAlone() {
        val dest = temp.newFolder()
        ImportBatch(temp.root, dest).use { it.read("test.dict.yaml", "user".byteInputStream()) }
        assertTrue(dest.listFiles()!!.isEmpty())
        ImportBatch(temp.root, dest, setOf("user")).use {
            it.read("demo.dict.yaml", "a".byteInputStream())
            it.read("user.scel", "b".byteInputStream())
            it.read("local.txt", "c".byteInputStream())
            it.read("test.schema.yaml", "schema:\n  schema_id: wrong".byteInputStream())
            it.validate()
            dest.resolve("demo.dict.yaml").writeText("concurrent")
            it.apply { file, name ->
                assertEquals("local.txt", name)
                assertEquals("c", file.readText())
            }
            assertEquals("concurrent", dest.resolve("demo.dict.yaml").readText())
            assertEquals(2, it.entries.count { e -> e.issue == ImportBatch.Issue.EXISTS })
            assertEquals(1, it.entries.count { e -> e.issue == ImportBatch.Issue.BAD_SCHEMA })
        }
    }
}
