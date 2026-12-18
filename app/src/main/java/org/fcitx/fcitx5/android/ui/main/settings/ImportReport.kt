/* SPDX-License-Identifier: GPL-3.0-only */
package org.fcitx.fcitx5.android.ui.main.settings

import android.content.Context
import org.fcitx.fcitx5.android.R
import org.fcitx.fcitx5.android.data.rime.ImportBatch.Entry
import org.fcitx.fcitx5.android.data.rime.ImportBatch.Issue
import org.fcitx.fcitx5.android.data.rime.ImportBatch.Kind
import org.fcitx.fcitx5.android.data.rime.ImportBatch.State

internal class ImportReport(private val ctx: Context) {
    fun entry(item: Entry): String {
        val state = when (item.state) {
            State.READY -> R.string.import_ready
            State.WRITTEN -> R.string.import_ok
            State.SKIP -> R.string.import_skipped
            State.FAILED -> R.string.import_unable
        }
        val kind = when (item.kind) {
            Kind.SCHEMA -> R.string.import_schema
            Kind.DICTIONARY -> R.string.import_dict
            Kind.RIME -> R.string.import_asset
            Kind.PINYIN -> R.string.import_pinyin
            Kind.TABLE -> R.string.preview_import_table
            Kind.SHUANGPIN -> R.string.import_sp
            Kind.UNSUPPORTED -> R.string.import_unknown
        }
        val issue = when (item.issue) {
            Issue.NONE -> null
            Issue.PROTECTED -> R.string.import_protected
            Issue.EXISTS -> R.string.import_duplicate
            Issue.INVALID -> R.string.import_invalid
            Issue.EMPTY -> R.string.import_empty
            Issue.MISSING -> R.string.import_missing
            Issue.BAD_SCHEMA -> R.string.import_bad_schema
            Issue.WRONG_ENGINE -> R.string.import_wrong
            Issue.READ -> R.string.import_read
            Issue.WRITE -> R.string.import_io
            Issue.LIMIT -> R.string.import_limit
        }
        val hint = when {
            issue == null -> ""
            item.issue == Issue.WRITE && item.kind == Kind.PINYIN -> "\n" + ctx.getString(R.string.import_invalid_pinyin)
            else -> "\n" + ctx.getString(issue, item.hint)
        }
        return ctx.getString(state) + " · " + ctx.getString(kind) + "\n" + item.path.take(240) + hint
    }

    fun summary(items: List<Entry>, preview: Boolean) = ctx.getString(
        if (preview) R.string.import_found else R.string.import_finish,
        items.count { it.state == if (preview) State.READY else State.WRITTEN },
        items.count { it.state == State.SKIP }, items.count { it.state == State.FAILED }
    )

    fun deployment(id: String, result: String): String {
        val message = when (result.substringBefore(" ")) {
            "built" -> R.string.import_built
            "selected" -> R.string.import_selected
            "success" -> R.string.import_redeployed
            "read" -> R.string.import_read
            "pinyin" -> R.string.import_pinyin_ready
            "disabled" -> R.string.import_disabled
            "dict" -> R.string.import_dict_help
            "missing" -> R.string.import_missing
            "pending", "idle", "busy" -> R.string.import_pending
            else -> R.string.preview_import_error
        }
        return id + " · " + ctx.getString(message, if (result.startsWith("missing ")) result.substringAfter(" ") else id)
    }
}
