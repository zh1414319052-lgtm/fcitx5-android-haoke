/* SPDX-License-Identifier: GPL-3.0-only */
package org.fcitx.fcitx5.android.ui.main.settings

import android.app.AlertDialog
import android.graphics.Typeface
import android.os.Bundle
import android.text.format.Formatter
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.fcitx.fcitx5.android.R
import org.fcitx.fcitx5.android.data.rime.RimeDataImportManager
import org.fcitx.fcitx5.android.ui.common.SettingsUi
import org.fcitx.fcitx5.android.ui.main.MainViewModel
import org.fcitx.fcitx5.android.utils.buildDocumentsProviderIntent
import org.fcitx.fcitx5.android.utils.navigateWithAnim
import org.fcitx.fcitx5.android.utils.toast

class RimeImportFragment : Fragment() {

    private val viewModel: MainViewModel by activityViewModels()

    private lateinit var statusView: TextView
    private lateinit var filesContainer: LinearLayout

    private val importZipLauncher =
        registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri == null) return@registerForActivityResult
            importUris(listOf(uri))
        }

    private val importFilesLauncher =
        registerForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
            if (uris.isNullOrEmpty()) return@registerForActivityResult
            importUris(uris)
        }

    private fun importUris(uris: List<android.net.Uri>) {
        val ctx = requireContext()
        lifecycleScope.launch {
            var totalFiles = 0
            val schemas = mutableListOf<String>()
            val errors = mutableListOf<String>()
            withContext(Dispatchers.IO) {
                for (uri in uris) {
                    runCatching {
                        RimeDataImportManager.importDocumentUri(ctx, uri)
                    }.onSuccess { summary ->
                        totalFiles += summary.importedFiles
                        schemas.addAll(summary.schemaFiles)
                    }.onFailure { err ->
                        errors.add(err.localizedMessage ?: err.javaClass.simpleName)
                    }
                }
            }
            if (totalFiles > 0) {
                deployAndReloadRime()
                val msg = if (schemas.isNotEmpty()) {
                    getString(R.string.rime_import_success_with_schemas, totalFiles, schemas.joinToString(", "))
                } else {
                    getString(R.string.rime_import_success, totalFiles)
                }
                Toast.makeText(ctx, msg, Toast.LENGTH_LONG).show()
            } else if (errors.isNotEmpty()) {
                Toast.makeText(
                    ctx,
                    getString(R.string.rime_import_failed, errors.first()),
                    Toast.LENGTH_LONG
                ).show()
            }
            refreshFileList()
        }
    }

    private fun deployAndReloadRime() {
        val ctx = requireContext()
        lifecycleScope.launch {
            withContext(Dispatchers.IO) {
                RimeDataImportManager.clearBuildCache(RimeDataImportManager.rimeUserDir(ctx))
            }
            runCatching {
                viewModel.fcitx.runOnReady {
                    reloadConfig()
                }
            }
        }
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        val ctx = requireContext()
        fun dp(value: Int) = SettingsUi.dp(ctx, value)

        val rootContent = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
        }

        val infoCard = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            background = SettingsUi.surface(ctx, R.color.ui_soft)
            setPadding(dp(16), dp(14), dp(16), dp(14))
            addView(
                SettingsUi.text(ctx, getString(R.string.rime_import_title), 18f).apply {
                    setTypeface(typeface, Typeface.BOLD)
                }
            )
            addView(
                SettingsUi.text(ctx, getString(R.string.rime_import_subtitle), 13f, muted = true),
                LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(6) }
            )
            statusView = SettingsUi.text(ctx, "", 13f).apply {
                setTextColor(SettingsUi.color(ctx, R.color.ui_primary))
            }
            addView(statusView, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(8) })
        }
        rootContent.addView(infoCard, LinearLayout.LayoutParams(-1, -2))

        fun actionButton(labelRes: Int, onClick: () -> Unit): Button = Button(ctx).apply {
            text = getString(labelRes)
            isAllCaps = false
            setOnClickListener { onClick() }
        }

        val row1 = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            addView(
                actionButton(R.string.rime_import_zip_btn) {
                    importZipLauncher.launch(arrayOf("application/zip", "application/x-zip-compressed", "*/*"))
                },
                LinearLayout.LayoutParams(0, -2, 1f).apply { marginEnd = dp(6) }
            )
            addView(
                actionButton(R.string.rime_import_files_btn) {
                    importFilesLauncher.launch(arrayOf("*/*"))
                },
                LinearLayout.LayoutParams(0, -2, 1f).apply { marginStart = dp(6) }
            )
        }
        rootContent.addView(row1, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(12) })

        val row2 = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            addView(
                actionButton(R.string.rime_redeploy_btn) {
                    deployAndReloadRime()
                    Toast.makeText(ctx, R.string.rime_redeploy_triggered, Toast.LENGTH_SHORT).show()
                },
                LinearLayout.LayoutParams(0, -2, 1f).apply { marginEnd = dp(6) }
            )
            addView(
                actionButton(R.string.rime_open_table_im_btn) {
                    navigateWithAnim(SettingsRoute.TableInputMethods)
                },
                LinearLayout.LayoutParams(0, -2, 1f).apply { marginStart = dp(6) }
            )
        }
        rootContent.addView(row2, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(8) })

        // Xiaohe Yinxing / Rime scheme guide card
        val guideCard = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            background = SettingsUi.surface(ctx)
            setPadding(dp(16), dp(14), dp(16), dp(14))
            addView(
                SettingsUi.text(ctx, getString(R.string.rime_xiaohe_guide_title), 15f).apply {
                    setTypeface(typeface, Typeface.BOLD)
                }
            )
            addView(
                SettingsUi.text(ctx, getString(R.string.rime_xiaohe_guide_body), 13f, muted = true),
                LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(6) }
            )
            addView(
                actionButton(R.string.rime_open_documents_btn) {
                    try {
                        ctx.startActivity(buildDocumentsProviderIntent())
                    } catch (e: Exception) {
                        ctx.toast(e)
                    }
                },
                LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(8) }
            )
        }
        rootContent.addView(guideCard, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(12) })

        rootContent.addView(
            SettingsUi.section(ctx, R.string.rime_imported_files_section),
            LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(6) }
        )

        filesContainer = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            background = SettingsUi.surface(ctx)
        }
        rootContent.addView(filesContainer, LinearLayout.LayoutParams(-1, -2))

        refreshFileList()

        return ScrollView(ctx).apply {
            isFillViewport = true
            clipToPadding = false
            setPadding(dp(16), dp(12), dp(16), dp(16))
            setBackgroundColor(SettingsUi.color(ctx, R.color.ui_background))
            addView(rootContent, ViewGroup.LayoutParams(-1, -2))
            SettingsUi.applyBottomInset(this)
        }
    }

    override fun onResume() {
        super.onResume()
        viewModel.setToolbarTitle(getString(R.string.rime_import_title))
        refreshFileList()
    }

    private fun refreshFileList() {
        val ctx = context ?: return
        fun dp(value: Int) = SettingsUi.dp(ctx, value)
        val dir = RimeDataImportManager.rimeUserDir(ctx)
        val files = RimeDataImportManager.listUserFiles(dir)
        statusView.text = getString(R.string.rime_import_status, files.size, dir.absolutePath)
        filesContainer.removeAllViews()
        if (files.isEmpty()) {
            filesContainer.addView(
                SettingsUi.text(ctx, getString(R.string.rime_imported_files_empty), 13f, muted = true).apply {
                    setPadding(dp(16), dp(14), dp(16), dp(14))
                }
            )
            return
        }
        files.forEachIndexed { index, item ->
            val row = LinearLayout(ctx).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(16), dp(12), dp(12), dp(12))
                val infoCol = LinearLayout(ctx).apply {
                    orientation = LinearLayout.VERTICAL
                    addView(SettingsUi.text(ctx, item.relativePath, 14f))
                    addView(
                        SettingsUi.text(ctx, Formatter.formatShortFileSize(ctx, item.sizeBytes), 12f, muted = true),
                        LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(2) }
                    )
                }
                addView(infoCol, LinearLayout.LayoutParams(0, -2, 1f))
                val deleteBtn = Button(ctx).apply {
                    text = getString(R.string.delete)
                    isAllCaps = false
                    setOnClickListener {
                        AlertDialog.Builder(ctx)
                            .setTitle(R.string.delete)
                            .setMessage(item.relativePath)
                            .setNegativeButton(android.R.string.cancel, null)
                            .setPositiveButton(android.R.string.ok) { _, _ ->
                                RimeDataImportManager.deleteUserFile(item)
                                refreshFileList()
                            }
                            .show()
                    }
                }
                addView(deleteBtn, LinearLayout.LayoutParams(-2, -2))
            }
            filesContainer.addView(row, LinearLayout.LayoutParams(-1, -2))
            if (index != files.lastIndex) {
                filesContainer.addView(
                    View(ctx).apply { setBackgroundColor(SettingsUi.color(ctx, R.color.ui_line)) },
                    LinearLayout.LayoutParams(-1, dp(1)).apply {
                        marginStart = dp(16)
                        marginEnd = dp(16)
                    }
                )
            }
        }
    }
}
