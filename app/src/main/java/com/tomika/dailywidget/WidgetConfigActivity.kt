package com.tomika.dailywidget

import android.Manifest
import android.appwidget.AppWidgetManager
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.widget.*
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.widget.doAfterTextChanged
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.tabs.TabLayout
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.concurrent.Executors

class WidgetConfigActivity : AppCompatActivity() {
    private class UiMessageException(val messageId: Int) : IllegalArgumentException()
    private lateinit var ui: ConfigUi
    private lateinit var draft: WidgetConfig
    private lateinit var original: WidgetConfig
    private lateinit var names: Map<String, String>
    private lateinit var originalNames: Map<String, String>
    private lateinit var previewPanel: LinearLayout
    private lateinit var body: LinearLayout
    private lateinit var status: TextView
    private lateinit var saveButton: View
    private var preview: LinearLayout? = null
    private var adapter: SectionAdapter? = null
    private var selectedTab = 0
    private var editingDark = false
    private var previewWidthCells = 3
    private var previewHeightCells = 2
    private var previewDimensions: TextView? = null
    private var month = LocalDate.now().monthValue
    private var appWidgetId = AppWidgetManager.INVALID_APPWIDGET_ID
    private var pendingExport: String? = null
    private var saving = false
    private val worker = Executors.newSingleThreadExecutor()

    private val permissionLauncher = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        if (selectedTab == 2) renderPage()
        notice(getString(R.string.permissions_updated))
    }
    private val importLauncher = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) importNames(uri)
    }
    private val exportLauncher = registerForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) { uri ->
        val content = pendingExport
        pendingExport = null
        if (uri != null && content != null) backgroundTask({
            contentResolver.openOutputStream(uri, "wt")?.bufferedWriter(Charsets.UTF_8)?.use { it.write(content) }
                ?: throw UiMessageException(R.string.file_write_error)
        }) { notice(getString(R.string.export_success)) }
    }

    @Suppress("DEPRECATION")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        ui = ConfigUi(this)
        original = WidgetConfigStore.load(this)
        originalNames = NameDayStore.load(this)
        draft = savedInstanceState?.getSerializable("draft") as? WidgetConfig ?: original
        names = savedInstanceState?.getString("names")?.let(NameDayStore::deserialize) ?: originalNames
        selectedTab = savedInstanceState?.getInt("tab") ?: 0
        editingDark = savedInstanceState?.getBoolean("editing_dark") ?: (draft.theme == WidgetTheme.DARK ||
            (draft.theme == WidgetTheme.AUTO && resources.configuration.uiMode and
                android.content.res.Configuration.UI_MODE_NIGHT_MASK == android.content.res.Configuration.UI_MODE_NIGHT_YES))
        previewWidthCells = savedInstanceState?.getInt("preview_width_cells") ?: 3
        previewHeightCells = savedInstanceState?.getInt("preview_height_cells") ?: 2
        month = savedInstanceState?.getInt("month") ?: LocalDate.now().monthValue
        pendingExport = savedInstanceState?.getString("export")
        appWidgetId = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
        setResult(RESULT_CANCELED)
        val root = ui.column()
        root.setBackgroundColor(ui.color(android.R.attr.colorBackground))
        ViewCompat.setOnApplyWindowInsetsListener(root) { v, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.ime())
            v.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            insets
        }
        val heading = ui.column().apply { setPadding(ui.dp(20), ui.dp(12), ui.dp(20), 0) }
        heading.addView(ui.text(getString(R.string.heading), 24f, true))
        heading.addView(ui.text(getString(R.string.shared_settings), 12f))
        root.addView(heading)
        root.addView(TabLayout(this).apply {
            listOf(getString(R.string.tab_appearance), getString(R.string.tab_name_days), getString(R.string.tab_settings)).forEach { addTab(newTab().setText(it)) }
            getTabAt(selectedTab)?.select()
            addOnTabSelectedListener(object : TabLayout.OnTabSelectedListener {
                override fun onTabSelected(tab: TabLayout.Tab) { selectedTab = tab.position; renderPage() }
                override fun onTabUnselected(tab: TabLayout.Tab) = Unit
                override fun onTabReselected(tab: TabLayout.Tab) = Unit
            })
        })
        previewPanel = ui.column().apply { setPadding(ui.dp(16), ui.dp(4), ui.dp(16), 0) }
        root.addView(previewPanel)
        body = ui.column().apply { setPadding(ui.dp(16), ui.dp(16), ui.dp(16), ui.dp(24)) }
        val centered = android.widget.FrameLayout(this).apply {
            addView(body, android.widget.FrameLayout.LayoutParams(
                minOf(resources.displayMetrics.widthPixels - ui.dp(16), ui.dp(840)), -2, Gravity.TOP or Gravity.CENTER_HORIZONTAL))
        }
        root.addView(ui.scroll(centered), LinearLayout.LayoutParams(-1, 0, 1f))
        val footer = ui.row().apply {
            setPadding(ui.dp(16), ui.dp(4), ui.dp(16), ui.dp(4))
            setBackgroundColor(ui.surface)
        }
        status = ui.text("", 12f)
        ui.addWeighted(footer, status)
        saveButton = ui.button(getString(R.string.save)) { save() }
        footer.addView(saveButton)
        root.addView(footer)
        setContentView(root)
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (saving) return
                if (!dirty()) finish()
                else MaterialAlertDialogBuilder(this@WidgetConfigActivity)
                    .setTitle(getString(R.string.unsaved_title))
                    .setMessage(getString(R.string.save_before_exit))
                    .setPositiveButton(getString(R.string.save)) { _, _ -> save() }
                    .setNegativeButton(getString(R.string.discard)) { _, _ -> finish() }
                    .setNeutralButton(getString(R.string.continue_editing), null).show()
            }
        })
        renderPage()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putSerializable("draft", draft)
        outState.putString("names", NameDayStore.serialize(names))
        outState.putInt("tab", selectedTab)
        outState.putBoolean("editing_dark", editingDark)
        outState.putInt("preview_width_cells", previewWidthCells)
        outState.putInt("preview_height_cells", previewHeightCells)
        outState.putInt("month", month)
        outState.putString("export", pendingExport)
        super.onSaveInstanceState(outState)
    }
    override fun onResume() {
        super.onResume()
        if (::body.isInitialized && selectedTab == 2) renderPage()
    }
    override fun onDestroy() {
        worker.shutdown()
        super.onDestroy()
    }
    private fun dirty() = draft != original || names != originalNames
    private fun updateStatus() {
        status.text = if (dirty()) getString(R.string.unsaved) else getString(R.string.all_saved)
    }
    private fun change(config: WidgetConfig) {
        draft = config
        updateStatus()
        renderPreview()
    }
    private fun renderPage() {
        body.removeAllViews()
        previewPanel.removeAllViews()
        previewPanel.visibility = if (selectedTab == 0) View.VISIBLE else View.GONE
        preview = null
        previewDimensions = null
        adapter = null
        when (selectedTab) {
            0 -> appearancePage()
            1 -> nameDaysPage()
            2 -> settingsPage()
        }
        updateStatus()
    }
    private fun appearancePage() {
        val previewHeading = ui.row()
        ui.addWeighted(previewHeading, ui.text(getString(R.string.preview_title), 18f, true))
        previewPanel.addView(previewHeading)
        previewPanel.addView(ui.text(getString(R.string.preview_hint), 12f))
        previewPanel.addView(ui.text(getString(R.string.preview_size_hint), 12f))
        previewDimensions = ui.text("").also(previewPanel::addView)
        ui.slider(previewPanel, getString(R.string.preview_width), previewWidthCells, 1, 6) {
            previewWidthCells = it
            renderPreview()
        }
        ui.slider(previewPanel, getString(R.string.preview_height), previewHeightCells, 1, 4) {
            previewHeightCells = it
            renderPreview()
        }
        val backdrop = ui.card()
        preview = ui.column().apply { gravity = Gravity.CENTER_HORIZONTAL }
        backdrop.addView(preview)
        previewPanel.addView(backdrop)
        layoutSettings()
        val colors = ui.card()
        ui.choice(colors, getString(R.string.theme), listOf(getString(R.string.mode_auto),
            getString(R.string.mode_light), getString(R.string.mode_dark)), draft.theme.ordinal) {
            change(draft.copy(theme = WidgetTheme.entries[it]))
        }
        ui.choice(colors, getString(R.string.palette), listOf(getString(R.string.mode_light),
            getString(R.string.mode_dark)), if (editingDark) 1 else 0) {
            editingDark = it == 1; renderPreview()
        }
        colors.addView(ui.button(getString(R.string.background_button)) {
            ui.pickColor(getString(R.string.widget_background), draft.background(editingDark), true) {
                change(if (editingDark) draft.copy(darkBackgroundColor = it) else draft.copy(backgroundColor = it))
            }
        })
        colors.addView(ui.text(getString(R.string.all_color_hint), 12f))
        colors.addView(ui.button(getString(R.string.all_text_color)) {
            ui.pickColor(getString(R.string.all_text_color), draft.appearance(SectionType.DATE, editingDark).color) {
                change(draft.withTextColor(it, editingDark))
                adapter?.let { it.notifyItemRangeChanged(0, it.itemCount) }
            }
        })
        body.addView(colors)
        body.addView(ui.button(getString(R.string.reset_typography_labels)) {
            change(draft.withDefaultTypographyAndLabels())
            adapter?.let { it.notifyItemRangeChanged(0, it.itemCount) }
        })
        body.addView(ui.text(getString(R.string.sections), 22f, true))
        body.addView(ui.text(getString(R.string.sections_hint), 13f))
        val sectionAdapter = SectionAdapter(ui, { draft }, ::change, ::editAppearance)
        adapter = sectionAdapter
        val list = SectionListView(this).apply { adapter = sectionAdapter }
        sectionAdapter.touchHelper.attachToRecyclerView(list)
        body.addView(list, LinearLayout.LayoutParams(-1, -2))
        renderPreview()
    }
    private fun renderPreview() {
        val container = preview ?: return
        container.removeAllViews()
        (container.parent as? LinearLayout)?.background = ui.rounded(
            if (editingDark) Color.rgb(30, 41, 59) else Color.rgb(203, 213, 225))
        val today = LocalDate.now()
        val key = java.time.MonthDay.from(today).toString().removePrefix("--")
        val rawSamples = mapOf(
            SectionType.DATE to WidgetFormatting.date(this, draft, today),
            SectionType.NAME_DAY to (names[key] ?: getString(R.string.no_name_day)),
            SectionType.BIRTHDAYS to listOf(
                today.plusDays(1) to getString(R.string.sample_birthday_name_one),
                today.with(java.time.temporal.TemporalAdjusters.previousOrSame(java.time.DayOfWeek.MONDAY))
                    .plusWeeks(1).plusDays(1) to getString(R.string.sample_birthday_name_two)
            ).joinToString("\n") { (date, name) ->
                getString(R.string.birthday_line,
                    WidgetDataProvider.birthdayDateLabel(this, today, date, draft.birthdayDateStyle), name)
            },
            SectionType.EVENTS to getString(R.string.sample_events)
        )
        val samples = rawSamples.mapValues { (section, text) -> WidgetFormatting.decorate(this, draft, section, text) }
        val width = previewWidthCells * PREVIEW_CELL_DP
        val height = previewHeightCells * PREVIEW_CELL_DP
        previewDimensions?.text = getString(R.string.preview_dimensions,
            previewWidthCells, previewHeightCells, width, height)
        val previewConfig = draft.copy(theme = if (editingDark) WidgetTheme.DARK else WidgetTheme.LIGHT)
        val widget = WidgetUpdater.createViews(this, previewConfig, samples, width, height).apply(this, container)
        val heightLimit = (resources.configuration.screenHeightDp / 3).coerceAtLeast(PREVIEW_CELL_DP)
        val frame = ScaledPreviewLayout(this, width, height, heightLimit).apply {
            addView(widget)
            foreground = GradientDrawable().apply {
                setColor(Color.TRANSPARENT)
                setStroke(ui.dp(1), if (editingDark) Color.LTGRAY else Color.DKGRAY)
            }
        }
        container.addView(frame, LinearLayout.LayoutParams(-2, -2).apply { gravity = Gravity.CENTER_HORIZONTAL })
        if (draft.visibility.values.none { it }) container.addView(ui.text(getString(R.string.enable_section)))
    }
    private fun editAppearance(section: SectionType) {
        var appearance = draft.appearance(section)
        var affixes = draft.sectionTexts[section] ?: SectionText()
        var birthdayDateStyle = draft.birthdayDateStyle
        val content = ui.column().apply { setPadding(ui.dp(24), 0, ui.dp(24), ui.dp(12)) }
        val sample = ui.text("").apply { setPadding(ui.dp(12), ui.dp(12), ui.dp(12), ui.dp(12)) }
        val prefix = ui.field(getString(R.string.prefix), affixes.prefix.orEmpty())
        val suffix = ui.field(getString(R.string.suffix), affixes.suffix)
        val dateFormat = ui.field(getString(R.string.date_format), draft.datePattern)
        fun refresh() {
            val temp = draft.copy(sectionTexts = draft.sectionTexts + (section to affixes), datePattern = dateFormat.text.toString())
            val now = LocalDate.now()
            val raw = when (section) {
                SectionType.DATE -> WidgetFormatting.date(this, temp, now)
                SectionType.BIRTHDAYS -> getString(R.string.birthday_line,
                    WidgetDataProvider.birthdayDateLabel(this, now, now.plusDays(1), birthdayDateStyle),
                    getString(R.string.sample_birthday_name_one))
                else -> getString(R.string.font_sample)
            }
            sample.text = WidgetText.styled(WidgetFormatting.decorate(this, temp, section, raw),
                if (editingDark) appearance.copy(color = appearance.darkColor) else appearance, resources.configuration.fontScale)
            sample.setBackgroundColor(androidx.core.graphics.ColorUtils.compositeColors(draft.background(editingDark), Color.LTGRAY))
        }
        refresh()
        content.addView(sample)
        if (section == SectionType.BIRTHDAYS) {
            ui.choice(content, getString(R.string.birthday_date_style),
                listOf(getString(R.string.birthday_date_style_date),
                    getString(R.string.birthday_date_style_relative)), birthdayDateStyle.ordinal) {
                birthdayDateStyle = BirthdayDateStyle.entries[it]
                refresh()
            }
        }
        ui.choice(content, getString(R.string.palette), listOf(getString(R.string.mode_light), getString(R.string.mode_dark)),
            if (editingDark) 1 else 0) { editingDark = it == 1; refresh(); renderPreview() }
        ui.choice(content, getString(R.string.font_family), fontLabels(this), fontFamilies.indexOf(appearance.family).coerceAtLeast(0)) {
            appearance = appearance.copy(family = fontFamilies[it]); refresh()
        }
        ui.choice(content, getString(R.string.font_style), listOf(getString(R.string.style_normal), getString(R.string.style_bold),
            getString(R.string.style_italic), getString(R.string.style_bold_italic)), appearance.style) {
            appearance = appearance.copy(style = it); refresh()
        }
        ui.slider(content, getString(R.string.font_size), appearance.sizeSp, 10, 40) {
            appearance = appearance.copy(sizeSp = it); refresh()
        }
        content.addView(ui.button(getString(R.string.select_text_color)) {
            ui.pickColor(getString(R.string.text_color), if (editingDark) appearance.darkColor else appearance.color) {
                appearance = if (editingDark) appearance.copy(darkColor = it) else appearance.copy(color = it)
                refresh()
            }
        })
        content.addView(ui.text(getString(R.string.affix_hint), 12f))
        content.addView(ui.text(getString(R.string.prefix), bold = true))
        content.addView(prefix)
        prefix.doAfterTextChanged { affixes = affixes.copy(prefix = it.toString()); refresh() }
        content.addView(ui.button(getString(R.string.reset_prefix)) {
            prefix.setText("")
            affixes = affixes.copy(prefix = null)
            refresh()
        })
        content.addView(ui.text(getString(R.string.suffix), bold = true))
        content.addView(suffix)
        suffix.doAfterTextChanged { affixes = affixes.copy(suffix = it.toString()); refresh() }
        if (section == SectionType.DATE) {
            content.addView(ui.text(getString(R.string.date_format), bold = true))
            content.addView(ui.text(getString(R.string.date_format_hint), 12f))
            content.addView(dateFormat)
            dateFormat.doAfterTextChanged {
                dateFormat.error = if (DatePatterns.valid(it.toString())) null else getString(R.string.invalid_date_format)
                refresh()
            }
        }
        val dialog = MaterialAlertDialogBuilder(this).setTitle(section.label(this)).setView(ui.scroll(content))
            .setNegativeButton(getString(R.string.cancel), null)
            .setPositiveButton(getString(R.string.apply), null).create()
        dialog.setOnShowListener {
            dialog.getButton(-1).setOnClickListener {
                if (section == SectionType.DATE && !DatePatterns.valid(dateFormat.text.toString())) {
                    dateFormat.error = getString(R.string.invalid_date_format)
                } else {
                    change(draft.copy(appearances = draft.appearances + (section to appearance),
                        sectionTexts = draft.sectionTexts + (section to affixes),
                        datePattern = if (section == SectionType.DATE) dateFormat.text.toString() else draft.datePattern,
                        birthdayDateStyle = birthdayDateStyle))
                    adapter?.let { it.notifyItemChanged(draft.sectionOrder.indexOf(section)) }
                    dialog.dismiss()
                }
            }
        }
        dialog.setOnDismissListener { renderPage() }
        dialog.show()
    }
    private fun layoutSettings() {
        val card = ui.card()
        card.addView(ui.text(getString(R.string.layout_title), 20f, true))
        card.addView(ui.text(getString(R.string.layout_hint), 13f))
        val modeSettings = ui.column()
        fun renderModeSettings(mode: LayoutMode) {
            modeSettings.removeAllViews()
            when (mode) {
                LayoutMode.AUTO -> ui.slider(modeSettings, getString(R.string.min_panel_width),
                    draft.minPanelWidthDp, 40, 240) { change(draft.copy(minPanelWidthDp = it)) }
                LayoutMode.GRID -> ui.slider(modeSettings, getString(R.string.columns),
                    draft.columns, 1, 4) { change(draft.copy(columns = it)) }
                else -> Unit
            }
        }
        ui.choice(card, getString(R.string.layout_mode), listOf(getString(R.string.mode_auto),
            getString(R.string.layout_vertical), getString(R.string.layout_horizontal), getString(R.string.layout_grid)),
            draft.layoutMode.ordinal) {
            val mode = LayoutMode.entries[it]
            change(draft.copy(layoutMode = mode))
            renderModeSettings(mode)
        }
        card.addView(modeSettings)
        renderModeSettings(draft.layoutMode)
        ui.slider(card, getString(R.string.margin_left), draft.marginLeftDp, 0, 48) { change(draft.copy(marginLeftDp = it)) }
        ui.slider(card, getString(R.string.margin_top), draft.marginTopDp, 0, 48) { change(draft.copy(marginTopDp = it)) }
        ui.slider(card, getString(R.string.margin_right), draft.marginRightDp, 0, 48) { change(draft.copy(marginRightDp = it)) }
        ui.slider(card, getString(R.string.margin_bottom), draft.marginBottomDp, 0, 48) { change(draft.copy(marginBottomDp = it)) }
        ui.slider(card, getString(R.string.section_gap), draft.sectionGapDp, 0, 32) { change(draft.copy(sectionGapDp = it)) }
        body.addView(card)
    }
    private fun nameDaysPage() {
        val calendar = NameDayCalendar(ui, month, { names }, {
            names = it
            updateStatus()
        }, { month = it })
        body.addView(calendar.view)
        val actions = ui.card()
        actions.addView(ui.text(getString(R.string.backup_title), 18f, true))
        actions.addView(ui.text(getString(R.string.backup_hint), 13f))
        val row = ui.row()
        ui.addWeighted(row, ui.button(getString(R.string.import_action)) {
            try { importLauncher.launch(arrayOf("text/*", "application/octet-stream")) }
            catch (_: ActivityNotFoundException) { errorDialog(getString(R.string.no_file_picker)) }
        })
        ui.addWeighted(row, ui.button(getString(R.string.export_action)) {
            pendingExport = NameDayStore.serialize(names)
            try { exportLauncher.launch("name-days-${LocalDate.now()}.txt") }
            catch (_: ActivityNotFoundException) { pendingExport = null; errorDialog(getString(R.string.no_file_picker)) }
        })
        actions.addView(row)
        actions.addView(ui.button(getString(R.string.restore_calendar)) {
            MaterialAlertDialogBuilder(this).setTitle(getString(R.string.restore_title))
                .setMessage(getString(R.string.restore_message))
                .setNegativeButton(getString(R.string.cancel), null).setPositiveButton(getString(R.string.restore)) { _, _ ->
                    names = NameDayProvider.defaultNames
                    calendar.render()
                    updateStatus()
                }.show()
        })
        body.addView(actions)
    }
    private fun settingsPage() {
        val horizons = ui.card()
        horizons.addView(ui.text(getString(R.string.lookahead_title), 20f, true))
        ui.slider(horizons, getString(R.string.birthday_days), draft.birthdayDaysAhead, 1, 30) {
            change(draft.copy(birthdayDaysAhead = it))
        }
        ui.slider(horizons, getString(R.string.event_days), draft.eventDaysAhead, 1, 30) {
            change(draft.copy(eventDaysAhead = it))
        }
        body.addView(horizons)
        val permissions = ui.card()
        permissions.addView(ui.text(getString(R.string.permissions_title), 20f, true))
        listOf(getString(R.string.contacts_permission) to Manifest.permission.READ_CONTACTS,
            getString(R.string.calendar_permission) to Manifest.permission.READ_CALENDAR).forEach { (label, permission) ->
            val granted = ContextCompat.checkSelfPermission(this, permission) == PackageManager.PERMISSION_GRANTED
            permissions.addView(ui.text(getString(R.string.permission_status, label,
                getString(if (granted) R.string.granted else R.string.not_granted))))
            if (!granted) permissions.addView(ui.button(getString(R.string.grant_access)) {
                permissionLauncher.launch(arrayOf(permission))
            })
        }
        permissions.addView(ui.button(getString(R.string.system_permissions)) {
            startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName")))
        })
        body.addView(permissions)
        val help = ui.card()
        help.addView(ui.text(getString(R.string.home_title), 20f, true))
        help.addView(ui.text(getString(R.string.home_instructions)))
        help.addView(ui.text(getString(R.string.resize_instructions)))
        body.addView(help)
        body.addView(ui.button(getString(R.string.discard_changes)) {
            MaterialAlertDialogBuilder(this).setTitle(getString(R.string.discard_title))
                .setNegativeButton(getString(R.string.cancel), null).setPositiveButton(getString(R.string.discard)) { _, _ ->
                    draft = original
                    names = originalNames
                    renderPage()
                }.show()
        })
    }

    private companion object {
        const val PREVIEW_CELL_DP = 80
    }
    private fun importNames(uri: Uri) {
        backgroundTask({
            val raw = contentResolver.openInputStream(uri)?.use { stream ->
                val output = java.io.ByteArrayOutputStream()
                val buffer = ByteArray(8192)
                var total = 0
                while (true) {
                    val count = stream.read(buffer)
                    if (count < 0) break
                    total += count
                    if (total > 1_048_576) throw UiMessageException(R.string.file_too_large)
                    output.write(buffer, 0, count)
                }
                val decoder = Charsets.UTF_8.newDecoder().onMalformedInput(java.nio.charset.CodingErrorAction.REPORT)
                decoder.decode(java.nio.ByteBuffer.wrap(output.toByteArray())).toString()
            } ?: throw UiMessageException(R.string.file_read_error)
            NameDayStore.importFile(raw)
        }) { imported ->
            MaterialAlertDialogBuilder(this).setTitle(resources.getQuantityString(R.plurals.import_count, imported.size, imported.size))
                .setMessage(getString(R.string.import_message))
                .setNegativeButton(getString(R.string.cancel), null)
                .setNeutralButton(getString(R.string.replace_all)) { _, _ -> names = imported; renderPage() }
                .setPositiveButton(getString(R.string.merge)) { _, _ -> names = names + imported; renderPage() }.show()
        }
    }
    private fun save() {
        if (saving) return
        if (draft.visibility.values.none { it }) {
            errorDialog(getString(R.string.enable_section_save))
            return
        }
        saveButton.isEnabled = false
        saving = true
        window.setFlags(android.view.WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE,
            android.view.WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE)
        status.text = getString(R.string.saving)
        val config = draft
        val savedNames = names.toMap()
        backgroundTask({
            WidgetConfigStore.save(this, config)
            NameDayStore.save(this, savedNames)
            WidgetUpdater.refreshAll(this)
            if (appWidgetId != AppWidgetManager.INVALID_APPWIDGET_ID) {
                WidgetUpdater.refreshWidget(this, AppWidgetManager.getInstance(this), appWidgetId)
            }
        }) {
            original = config
            originalNames = savedNames
            setResult(RESULT_OK, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId))
            notice(getString(R.string.saved_notice))
            finish()
        }
    }
    private fun <T> backgroundTask(work: () -> T, completed: (T) -> Unit) {
        worker.execute {
            val result = runCatching(work)
            runOnUiThread {
                if (!isDestroyed && !isFinishing) {
                    saveButton.isEnabled = true
                    saving = false
                    window.clearFlags(android.view.WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE)
                    result.fold(completed) { error ->
                        errorDialog(when (error) {
                            is NameDayImportException -> error.displayMessage(this)
                            is UiMessageException -> getString(error.messageId)
                            is java.nio.charset.CharacterCodingException -> getString(R.string.invalid_utf8)
                            else -> getString(R.string.operation_failed_message)
                        })
                    }
                }
            }
        }
    }
    private fun errorDialog(message: String) {
        MaterialAlertDialogBuilder(this).setTitle(getString(R.string.operation_failed)).setMessage(message)
            .setPositiveButton(getString(R.string.ok), null).show()
    }
    private fun notice(message: String) { Toast.makeText(this, message, Toast.LENGTH_SHORT).show() }
}
