package com.tomika.dailywidget

import android.Manifest
import android.appwidget.AppWidgetManager
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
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
    private lateinit var ui: ConfigUi
    private lateinit var draft: WidgetConfig
    private lateinit var original: WidgetConfig
    private lateinit var names: Map<String, String>
    private lateinit var originalNames: Map<String, String>
    private lateinit var body: LinearLayout
    private lateinit var status: TextView
    private lateinit var saveButton: View
    private var preview: LinearLayout? = null
    private var adapter: SectionAdapter? = null
    private var selectedTab = 0
    private var month = LocalDate.now().monthValue
    private var appWidgetId = AppWidgetManager.INVALID_APPWIDGET_ID
    private var pendingExport: String? = null
    private var saving = false
    private val worker = Executors.newSingleThreadExecutor()

    private val permissionLauncher = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        if (selectedTab == 2) renderPage()
        notice("Az engedélyek állapota frissült.")
    }
    private val importLauncher = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) importNames(uri)
    }
    private val exportLauncher = registerForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) { uri ->
        val content = pendingExport
        pendingExport = null
        if (uri != null && content != null) backgroundTask({
            contentResolver.openOutputStream(uri, "wt")?.bufferedWriter(Charsets.UTF_8)?.use { it.write(content) }
                ?: error("A fájl nem írható.")
        }) { notice("A névnapok exportálása sikerült.") }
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
        heading.addView(ui.text("A te napod. A te widgeted.", 24f, true))
        heading.addView(ui.text("Minden widget közös beállításai", 12f))
        root.addView(heading)
        root.addView(TabLayout(this).apply {
            listOf("Megjelenés", "Névnapok", "Beállítások").forEach { addTab(newTab().setText(it)) }
            getTabAt(selectedTab)?.select()
            addOnTabSelectedListener(object : TabLayout.OnTabSelectedListener {
                override fun onTabSelected(tab: TabLayout.Tab) { selectedTab = tab.position; renderPage() }
                override fun onTabUnselected(tab: TabLayout.Tab) = Unit
                override fun onTabReselected(tab: TabLayout.Tab) = Unit
            })
        })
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
        saveButton = ui.button("Mentés") { save() }
        footer.addView(saveButton)
        root.addView(footer)
        setContentView(root)
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (saving) return
                if (!dirty()) finish()
                else MaterialAlertDialogBuilder(this@WidgetConfigActivity)
                    .setTitle("Mentetlen módosítások")
                    .setMessage("Elmented a változtatásokat kilépés előtt?")
                    .setPositiveButton("Mentés") { _, _ -> save() }
                    .setNegativeButton("Elvetés") { _, _ -> finish() }
                    .setNeutralButton("Folytatom", null).show()
            }
        })
        renderPage()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putSerializable("draft", draft)
        outState.putString("names", NameDayStore.serialize(names))
        outState.putInt("tab", selectedTab)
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
        status.text = if (dirty()) "Mentetlen változtatások" else "Minden módosítás mentve"
    }
    private fun change(config: WidgetConfig) {
        draft = config
        updateStatus()
        renderPreview()
    }
    private fun renderPage() {
        body.removeAllViews()
        preview = null
        adapter = null
        when (selectedTab) {
            0 -> appearancePage()
            1 -> nameDaysPage()
            2 -> settingsPage()
        }
        updateStatus()
    }
    private fun appearancePage() {
        body.addView(ui.text("Élő előnézet", 18f, true))
        body.addView(ui.text("Mintaadatokkal · a háttér a kezdőképernyőn a háttérképre kerül.", 12f))
        val backdrop = ui.card().apply { background = ui.rounded(Color.rgb(203, 213, 225)) }
        preview = ui.column().apply { setPadding(ui.dp(8), ui.dp(8), ui.dp(8), ui.dp(8)) }
        backdrop.addView(preview)
        body.addView(backdrop)
        body.addView(ui.button("Háttérszín és átlátszóság") {
            ui.pickColor("Widget háttere", draft.backgroundColor, true) { change(draft.copy(backgroundColor = it)) }
        })
        body.addView(ui.text("Szekciók", 22f, true))
        body.addView(ui.text("Húzd a ☰ fogantyút a sorrendhez. A címre koppintva külön állítható a betű és a szín.", 13f))
        val sectionAdapter = SectionAdapter(ui, { draft }, ::change, ::editAppearance)
        adapter = sectionAdapter
        val list = RecyclerView(this).apply {
            layoutManager = LinearLayoutManager(this@WidgetConfigActivity)
            isNestedScrollingEnabled = false
            adapter = sectionAdapter
        }
        sectionAdapter.touchHelper.attachToRecyclerView(list)
        body.addView(list, LinearLayout.LayoutParams(-1, -2))
        renderPreview()
    }
    private fun renderPreview() {
        val container = preview ?: return
        container.removeAllViews()
        container.setBackgroundColor(draft.backgroundColor)
        val today = LocalDate.now()
        val key = java.time.MonthDay.from(today).toString().removePrefix("--")
        val samples = mapOf(
            SectionType.DATE to today.format(DateTimeFormatter.ofPattern("yyyy. MMMM d., EEEE", Locale("hu"))),
            SectionType.NAME_DAY to "Névnap: ${names[key] ?: "Nincs névnap adat"}",
            SectionType.BIRTHDAYS to "Születésnapok\nHolnap · Anna\nPéntek · Péter",
            SectionType.EVENTS to "Naptáresemények\n14:00 · Családi ebéd"
        )
        draft.sectionOrder.filter { draft.visibility[it] == true }.forEach { section ->
            container.addView(ui.text("").apply {
                text = WidgetText.styled(samples.getValue(section), draft.appearance(section), resources.configuration.fontScale)
            })
        }
        if (container.childCount == 0) container.addView(ui.text("Kapcsolj be legalább egy szekciót."))
    }
    private fun editAppearance(section: SectionType) {
        var appearance = draft.appearance(section)
        val content = ui.column().apply { setPadding(ui.dp(24), 0, ui.dp(24), ui.dp(12)) }
        val sample = ui.text("").apply { setPadding(ui.dp(12), ui.dp(12), ui.dp(12), ui.dp(12)) }
        fun refresh() {
            sample.text = WidgetText.styled("Árvíztűrő tükörfúrógép\n${section.label}", appearance, resources.configuration.fontScale)
            sample.setBackgroundColor(androidx.core.graphics.ColorUtils.compositeColors(draft.backgroundColor, Color.LTGRAY))
        }
        refresh()
        content.addView(sample)
        ui.choice(content, "Betűtípus", fontLabels, fontFamilies.indexOf(appearance.family).coerceAtLeast(0)) {
            appearance = appearance.copy(family = fontFamilies[it]); refresh()
        }
        ui.choice(content, "Betűstílus", listOf("Normál", "Félkövér", "Dőlt", "Félkövér és dőlt"), appearance.style) {
            appearance = appearance.copy(style = it); refresh()
        }
        ui.slider(content, "Betűméret (sp)", appearance.sizeSp, 10, 40) {
            appearance = appearance.copy(sizeSp = it); refresh()
        }
        content.addView(ui.button("Szövegszín kiválasztása") {
            ui.pickColor("Szövegszín", appearance.color) { appearance = appearance.copy(color = it); refresh() }
        })
        MaterialAlertDialogBuilder(this).setTitle(section.label).setView(ui.scroll(content))
            .setNegativeButton("Mégse", null)
            .setPositiveButton("Alkalmaz") { _, _ ->
                change(draft.copy(appearances = draft.appearances + (section to appearance)))
                adapter?.notifyDataSetChanged()
            }.show()
    }
    private fun nameDaysPage() {
        val calendar = NameDayCalendar(ui, month, { names }, {
            names = it
            updateStatus()
        }, { month = it })
        body.addView(calendar.view)
        val actions = ui.card()
        actions.addView(ui.text("Biztonsági másolat és átvitel", 18f, true))
        actions.addView(ui.text("UTF-8 szövegfájl · MM-DD=Név1, Név2. A fájlhoz a rendszer fájlválasztójában adsz hozzáférést.", 13f))
        val row = ui.row()
        ui.addWeighted(row, ui.button("Importálás") {
            try { importLauncher.launch(arrayOf("text/*", "application/octet-stream")) }
            catch (_: ActivityNotFoundException) { errorDialog("Nincs elérhető fájlválasztó.") }
        })
        ui.addWeighted(row, ui.button("Exportálás") {
            pendingExport = NameDayStore.serialize(names)
            try { exportLauncher.launch("nevnapok-${LocalDate.now()}.txt") }
            catch (_: ActivityNotFoundException) { pendingExport = null; errorDialog("Nincs elérhető fájlválasztó.") }
        })
        actions.addView(row)
        actions.addView(ui.button("Teljes névnapnaptár visszaállítása") {
            MaterialAlertDialogBuilder(this).setTitle("Alapértelmezett névnapok?")
                .setMessage("A saját névnapmódosítások helyére a beépített adatbázis kerül. A Mentésig ez visszavonható.")
                .setNegativeButton("Mégse", null).setPositiveButton("Visszaállítás") { _, _ ->
                    names = NameDayProvider.defaultNames
                    calendar.render()
                    updateStatus()
                }.show()
        })
        body.addView(actions)
    }
    private fun settingsPage() {
        val horizons = ui.card()
        horizons.addView(ui.text("Mennyire nézzünk előre?", 20f, true))
        ui.slider(horizons, "Születésnapok · nap", draft.birthdayDaysAhead, 1, 30) {
            change(draft.copy(birthdayDaysAhead = it))
        }
        ui.slider(horizons, "Naptáresemények · nap", draft.eventDaysAhead, 1, 30) {
            change(draft.copy(eventDaysAhead = it))
        }
        body.addView(horizons)
        val permissions = ui.card()
        permissions.addView(ui.text("Adatok és engedélyek", 20f, true))
        listOf("Névjegyek · születésnapok" to Manifest.permission.READ_CONTACTS,
            "Naptár · közelgő események" to Manifest.permission.READ_CALENDAR).forEach { (label, permission) ->
            val granted = ContextCompat.checkSelfPermission(this, permission) == PackageManager.PERMISSION_GRANTED
            permissions.addView(ui.text("$label: ${if (granted) "engedélyezve" else "nincs hozzáférés"}"))
            if (!granted) permissions.addView(ui.button("Hozzáférés engedélyezése") {
                permissionLauncher.launch(arrayOf(permission))
            })
        }
        permissions.addView(ui.button("Rendszerengedélyek megnyitása") {
            startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName")))
        })
        body.addView(permissions)
        val help = ui.card()
        help.addView(ui.text("A kezdőképernyőn", 20f, true))
        help.addView(ui.text("Tartsd nyomva a kezdőképernyő egy üres részét, válaszd a Widgetek menüt, majd a Daily Widgetet. A widgetre koppintva újra megnyílnak a beállítások."))
        help.addView(ui.text("Az átméretezéssel több esemény fér el. A widget rendszeresen frissül, mentéskor pedig azonnal."))
        body.addView(help)
        body.addView(ui.button("Mentetlen változtatások elvetése") {
            MaterialAlertDialogBuilder(this).setTitle("Elveted a változtatásokat?")
                .setNegativeButton("Mégse", null).setPositiveButton("Elvetés") { _, _ ->
                    draft = original
                    names = originalNames
                    renderPage()
                }.show()
        })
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
                    require(total <= 1_048_576) { "A fájl túl nagy. Legfeljebb 1 MB importálható." }
                    output.write(buffer, 0, count)
                }
                val decoder = Charsets.UTF_8.newDecoder().onMalformedInput(java.nio.charset.CodingErrorAction.REPORT)
                decoder.decode(java.nio.ByteBuffer.wrap(output.toByteArray())).toString()
            } ?: error("A fájl nem olvasható.")
            NameDayStore.importFile(raw)
        }) { imported ->
            MaterialAlertDialogBuilder(this).setTitle("${imported.size} nap importálható")
                .setMessage("Az összefésülés csak a fájlban szereplő napokat írja felül. A teljes csere a többi napot törli. A módosítás a Mentés gombbal véglegesíthető.")
                .setNegativeButton("Mégse", null)
                .setNeutralButton("Teljes csere") { _, _ -> names = imported; renderPage() }
                .setPositiveButton("Összefésülés") { _, _ -> names = names + imported; renderPage() }.show()
        }
    }
    private fun save() {
        if (saving) return
        if (draft.visibility.values.none { it }) {
            errorDialog("Kapcsolj be legalább egy szekciót a Megjelenés lapon.")
            return
        }
        saveButton.isEnabled = false
        saving = true
        window.setFlags(android.view.WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE,
            android.view.WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE)
        status.text = "Mentés és frissítés…"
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
            notice("Beállítások mentve, widgetek frissítve.")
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
                    result.fold(completed) { errorDialog(it.localizedMessage ?: "A művelet nem sikerült.") }
                }
            }
        }
    }
    private fun errorDialog(message: String) {
        MaterialAlertDialogBuilder(this).setTitle("A művelet nem sikerült").setMessage(message)
            .setPositiveButton("Rendben", null).show()
    }
    private fun notice(message: String) { Toast.makeText(this, message, Toast.LENGTH_SHORT).show() }
}
