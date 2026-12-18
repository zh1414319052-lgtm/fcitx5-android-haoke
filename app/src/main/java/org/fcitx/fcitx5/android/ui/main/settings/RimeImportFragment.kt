/* SPDX-License-Identifier: GPL-3.0-only */
package org.fcitx.fcitx5.android.ui.main.settings

import android.app.AlertDialog
import android.os.Bundle
import android.text.format.Formatter
import android.view.View
import android.widget.*
import androidx.activity.result.contract.ActivityResultContracts
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.*
import org.fcitx.fcitx5.android.R
import org.fcitx.fcitx5.android.core.FcitxEvent
import org.fcitx.fcitx5.android.data.rime.ImportBatch
import org.fcitx.fcitx5.android.data.rime.RimeDataImportManager
import org.fcitx.fcitx5.android.ui.common.SettingsUi
import org.fcitx.fcitx5.android.utils.buildDocumentsProviderIntent
import org.fcitx.fcitx5.android.utils.navigateWithAnim

class RimeImportFragment : KeyboardPage(R.string.import_center) {
    private val session: SchemaImportModel by viewModels()
    private lateinit var status: TextView
    private lateinit var detail: Button
    private lateinit var runtime: TextView
    private lateinit var engine: TextView
    private lateinit var editor: EditText
    private lateinit var schemes: LinearLayout
    private lateinit var files: LinearLayout
    private lateinit var count: TextView
    private lateinit var controls: List<Button>
    private var dialog: AlertDialog? = null
    private var refresh: Job? = null
    private var active: Job? = null
    private var current: Job? = null
    private var version = -1
    private val report get() = ImportReport(requireContext())
    private val archive = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) session.prepare(listOf(uri))
    }
    private val documents = registerForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isNotEmpty()) session.prepare(uris)
    }

    private fun row(a: Int, one: () -> Unit, b: Int, two: () -> Unit): List<Button> {
        val ctx = requireContext()
        val group = LinearLayout(ctx)
        val left = action(a, one)
        val right = action(b, two)
        content.removeView(left)
        content.removeView(right)
        group.addView(left, LinearLayout.LayoutParams(0, -2, 1f))
        group.addView(right, LinearLayout.LayoutParams(0, -2, 1f).apply { marginStart = dp(6) })
        content.addView(group, gap())
        return listOf(left, right)
    }

    override fun buildPage() {
        val ctx = requireContext()
        note(getString(R.string.import_intro))
        val pick = row(R.string.rime_import_zip_btn, { archive.launch(arrayOf("*/*")) },
            R.string.import_choose_files, { documents.launch(arrayOf("*/*")) })
        status = note(bold = true)
        detail = action(R.string.import_detail) { reportDialog(session.state.value) }
        detail.visibility = View.GONE
        runtime = note()
        engine = note()
        editor = trialBox()
        editor.setOnFocusChangeListener { _, focus -> if (focus) readEngine() }
        schemes = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL }
        content.addView(schemes)
        controls = pick + row(R.string.rime_redeploy_btn, { deploy(null) },
            R.string.language_extensions, { navigateWithAnim(SettingsRoute.Extensions) })
        note(getString(R.string.import_default))
        section(R.string.import_advanced)
        row(R.string.pinyin_dict, { navigateWithAnim(SettingsRoute.PinyinDict()) },
            R.string.rime_open_table_im_btn, { navigateWithAnim(SettingsRoute.TableInputMethods) })
        action(R.string.custom_shuangpin_title) { navigateWithAnim(SettingsRoute.CustomShuangpin) }
        action(R.string.rime_open_documents_btn) {
            runCatching { ctx.startActivity(buildDocumentsProviderIntent()) }.onFailure { toast(getString(R.string.import_read)) }
        }
        section(R.string.rime_imported_files_section)
        count = note()
        files = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL }
        content.addView(files)
    }

    override fun onViewCreated(view: View, state: Bundle?) {
        super.onViewCreated(view, state)
        version = -1
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch {
                    model.fcitx.runImmediately { eventFlow }.collect { event ->
                        if (event is FcitxEvent.IMChangeEvent) readEngine()
                    }
                }
                session.state.collect { data ->
                    controls.forEach { it.isEnabled = !data.busy && !data.review && active?.isActive != true }
                    status.visibility = if (data.busy || data.entries.isNotEmpty()) View.VISIBLE else View.GONE
                    status.text = if (data.busy) getString(R.string.import_scan) else report.summary(data.entries, data.review)
                    detail.visibility = if (data.entries.isNotEmpty() && !data.review) View.VISIBLE else View.GONE
                    runtime.text = data.deployments.entries.joinToString("\n") { report.deployment(it.key, it.value) }
                    if (data.review && dialog?.isShowing != true) reportDialog(data)
                    if (data.version != version && !data.busy) {
                        version = data.version
                        refreshFiles()
                    }
                }
            }
        }
    }

    private fun reportDialog(data: SchemaImportModel.State) {
        val labels = data.entries.map { report.entry(it) }
        val list = ListView(requireContext()).apply {
            adapter = ArrayAdapter(context, android.R.layout.simple_list_item_1, labels)
        }
        val builder = AlertDialog.Builder(requireContext())
            .setTitle(report.summary(data.entries, data.review))
            .setView(list)
        if (data.review) {
            builder.setNegativeButton(android.R.string.cancel) { _, _ -> session.cancelReview() }
                .setOnCancelListener { session.cancelReview() }
            if (data.entries.any { it.state == ImportBatch.State.READY }) {
                builder.setPositiveButton(R.string.import_write) { _, _ -> session.confirm(model.fcitx) }
            }
        } else builder.setPositiveButton(android.R.string.ok, null)
        dialog = builder.show()
    }

    private fun readEngine() {
        if (view == null) return
        current?.cancel()
        current = viewLifecycleOwner.lifecycleScope.launch {
            delay(180)
            val now = try { model.fcitx.runOnReady {
                val im = currentIme()
                if (im.uniqueName == "rime") {
                    val actual = getAddonSubConfig("rime", "haoke-schema")
                        .findByName("cfg")?.findByName("Current")?.value.orEmpty()
                    actual.ifBlank { "" }
                } else if (im.uniqueName == "haoke-pinyin-t9" && prefs.internal.t9Double.getValue())
                    getString(R.string.t9_double_title)
                else im.displayName.takeIf { im.uniqueName.isNotBlank() }.orEmpty()
            } } catch (e: CancellationException) { throw e } catch (_: Exception) { "" }
            engine.text = if (now.isEmpty()) getString(R.string.import_pending) else getString(R.string.import_current, now)
        }
    }

    private fun deploy(id: String?) {
        if (active?.isActive == true || session.state.value.busy) return
        active = viewLifecycleOwner.lifecycleScope.launch {
            runtime.setText(R.string.import_wait)
            controls.forEach { it.isEnabled = false }
            try {
                val result = if (id == null) session.redeploy(model.fcitx) else session.deploy(model.fcitx, id, true)
                runtime.text = report.deployment(id ?: "Rime", result)
                if (result == "selected") showTrial(editor, "rime")
                readEngine()
            } catch (e: CancellationException) { throw e }
            catch (_: Exception) { runtime.setText(R.string.preview_import_error) }
            finally { controls.forEach { it.isEnabled = !session.state.value.busy } }
        }
    }

    private fun refreshFiles() {
        val ctx = requireContext()
        refresh?.cancel()
        refresh = viewLifecycleOwner.lifecycleScope.launch {
            val all = withContext(Dispatchers.IO) {
                RimeDataImportManager.listUserFiles().map { entry ->
                    val id = if (entry.relativePath.endsWith(".schema.yaml") && '/' !in entry.relativePath)
                        runCatching { ImportBatch.schemaId(entry.file) }.getOrNull() else null
                    entry to id
                }
            }
            count.text = getString(R.string.import_count, all.size)
            schemes.removeAllViews()
            files.removeAllViews()
            val latest = session.state.value.entries.mapNotNull { it.schema }.toSet()
            all.sortedByDescending { it.second in latest }.forEach { (_, id) ->
                if (id != null) schemes.addView(Button(ctx).apply {
                    isAllCaps = false
                    text = getString(R.string.import_schema_row, id)
                    setOnClickListener { deploy(id) }
                }, gap())
            }
            fun addPage(start: Int) {
                all.drop(start).take(35).forEach { (item, _) ->
                    val label = item.relativePath + "\n" + Formatter.formatShortFileSize(ctx, item.sizeBytes)
                    val line = LinearLayout(ctx).apply { background = SettingsUi.surface(ctx) }
                    line.addView(SettingsUi.text(ctx, label, 14f).apply {
                        setPadding(dp(12), dp(8), dp(8), dp(8))
                    }, LinearLayout.LayoutParams(0, -2, 1f))
                    line.addView(Button(ctx).apply {
                        setText(R.string.delete)
                        setOnClickListener {
                            if (session.state.value.busy || active?.isActive == true) return@setOnClickListener
                            AlertDialog.Builder(ctx).setTitle(R.string.delete).setMessage(item.relativePath)
                                .setNegativeButton(android.R.string.cancel, null)
                                .setPositiveButton(android.R.string.ok) { _, _ ->
                                    if (!RimeDataImportManager.deleteUserFile(item)) toast(getString(R.string.import_io))
                                    refreshFiles()
                                }.show()
                        }
                    })
                    files.addView(line, gap())
                }
                if (start + 35 < all.size) files.addView(Button(ctx).apply {
                    setText(R.string.clip_more)
                    setOnClickListener { files.removeView(this); addPage(start + 35) }
                }, gap())
            }
            addPage(0)
        }
    }

    override fun onResume() {
        super.onResume()
        readEngine()
        refreshFiles()
    }

    override fun onDestroyView() {
        dialog?.dismiss()
        dialog = null
        super.onDestroyView()
    }
}
