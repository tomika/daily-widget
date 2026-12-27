package com.tomika.dailywidget

import android.appwidget.AppWidgetManager
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.graphics.Insets
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.tomika.dailywidget.style.ElementSpec
import com.tomika.dailywidget.style.Elements
import com.tomika.dailywidget.style.Place
import com.tomika.dailywidget.style.SharedOptions
import com.tomika.dailywidget.style.WidgetDataLoader
import com.tomika.dailywidget.style.WidgetSettings
import com.tomika.dailywidget.style.WidgetSettingsStore
import com.tomika.dailywidget.style.WidgetStyle
import com.tomika.dailywidget.style.WidgetStyles
import com.tomika.dailywidget.style.WidgetTheme
import com.tomika.dailywidget.style.permitted
import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import java.nio.charset.CodingErrorAction
import java.time.LocalDate
import java.util.concurrent.Executors
import kotlin.concurrent.thread

/**
 * Three screens share one draft: the live canvas, the list of all settings and the name day calendar.
 * Nothing is stored until [save].
 */
class WidgetConfigActivity : AppCompatActivity() {
    private class UiMessageException(val messageId: Int) : IllegalArgumentException()
    private enum class Screen { CANVAS, ALL, NAMES }

    private lateinit var ui: ConfigUi
    private lateinit var controls: SettingControls
    private lateinit var draft: WidgetSettings
    private lateinit var original: WidgetSettings
    private lateinit var names: Map<String, String>
    private lateinit var originalNames: Map<String, String>
    private lateinit var root: LinearLayout
    private var screen = Screen.CANVAS
    private var parent = Screen.CANVAS
    private var element = Elements.STYLE
    /** Its pictures play their animation in the next preview. */
    private var touched: String? = null
    private var expanded: String? = null
    private var dark = false
    private var size = 0
    private var month = LocalDate.now().monthValue
    private var appWidgetId = AppWidgetManager.INVALID_APPWIDGET_ID
    private var pendingExport: String? = null
    /** Found for the draft; stored together with it. */
    private var located: Place? = null
    private var locating = false
    private var locateFailed = false
    private var saving = false
    private var bars = Insets.NONE
    private val worker = Executors.newSingleThreadExecutor()

    // Views of the current screen that change without rebuilding it.
    private var stage: View? = null
    private var previewArea: FrameLayout? = null
    private var sheet: LinearLayout? = null
    private var sheetScroll: ScrollView? = null

    private val permissionLauncher = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        // After a permanent refusal the system no longer asks, so only its settings page can help.
        if (!granted) startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName")))
    }
    /** Asked for when the automatic place is switched on; the row that is left after a refusal leads further. */
    private val locationLauncher = registerForActivityResult(ActivityResultContracts.RequestPermission()) { refreshControls() }
    private val importLauncher = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) importNames(uri)
    }
    private val exportLauncher = registerForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) { uri ->
        val content = pendingExport
        pendingExport = null
        if (uri != null && content != null) backgroundTask({
            contentResolver.openOutputStream(uri, "wt")?.bufferedWriter(Charsets.UTF_8)?.use { it.write(content) }
                ?: throw UiMessageException(R.string.file_write_error)
        }) { notice(R.string.export_success) }
    }

    /** The location is only used while this screen is open, so every return to it brings the place up to date. */
    override fun onStart() {
        super.onStart()
        if (!WeatherJob.shown(original) || !DevicePlace.active(this, original.resolve())) return
        val context = applicationContext
        val before = located ?: DevicePlace.last(context)
        thread {
            val place = runCatching { WidgetUpdater.followDevice(context) }.getOrNull()
            // Otherwise saving would bring back a place that was found before the journey.
            if (place != null && place != before) runOnUiThread {
                located = place
                if (!isDestroyed) refreshControls()
            }
        }
    }

    @Suppress("DEPRECATION")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        ui = ConfigUi(this)
        original = WidgetSettingsStore.load(this)
        originalNames = NameDayStore.load(this)
        draft = savedInstanceState?.getSerializable("draft") as? WidgetSettings ?: original
        names = savedInstanceState?.getString("names")?.let(NameDayStore::deserialize) ?: originalNames
        dark = when (draft.resolve()[SharedOptions.theme]) {
            WidgetTheme.AUTO -> resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES
            else -> draft.resolve()[SharedOptions.theme] == WidgetTheme.DARK
        }
        savedInstanceState?.let {
            screen = Screen.valueOf(it.getString("screen", screen.name))
            parent = Screen.valueOf(it.getString("parent", parent.name))
            element = it.getString("element", element)
            expanded = it.getString("expanded")
            dark = it.getBoolean("dark")
            size = it.getInt("size")
            month = it.getInt("month")
            pendingExport = it.getString("export")
        }
        appWidgetId = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
        setResult(RESULT_CANCELED)
        controls = SettingControls(ui, { draft }, { dark }, ::devicePlace) { settings, structural ->
            val follows = settings.resolve()[SharedOptions.weatherAuto]
            if (follows && !draft.resolve()[SharedOptions.weatherAuto] && !DevicePlace.permitted(this)) locationLauncher.launch(DevicePlace.PERMISSION)
            draft = settings
            // Forcing a mode also previews it.
            when (settings.resolve()[SharedOptions.theme]) {
                WidgetTheme.LIGHT -> dark = false
                WidgetTheme.DARK -> dark = true
                WidgetTheme.AUTO -> Unit
            }
            renderPreview()
            if (structural) refreshControls()
        }
        root = LinearLayout(this)
        root.setBackgroundColor(ui.color(R.color.ui_ground))
        ViewCompat.setOnApplyWindowInsetsListener(root) { view, insets ->
            bars = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.ime() or
                WindowInsetsCompat.Type.displayCutout())
            view.setPadding(bars.left, 0, bars.right, bars.bottom)
            applyTopInset()
            insets
        }
        WindowCompat.setDecorFitsSystemWindows(window, false)
        @Suppress("DEPRECATION")
        window.statusBarColor = Color.TRANSPARENT
        setContentView(root)
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() = back()
        })
        render()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putSerializable("draft", draft)
        outState.putString("names", NameDayStore.serialize(names))
        outState.putString("screen", screen.name)
        outState.putString("parent", parent.name)
        outState.putString("element", element)
        outState.putString("expanded", expanded)
        outState.putBoolean("dark", dark)
        outState.putInt("size", size)
        outState.putInt("month", month)
        outState.putString("export", pendingExport)
        super.onSaveInstanceState(outState)
    }

    private val wide get() = resources.configuration.screenWidthDp >= 600

    /** On phones the wallpaper of the canvas reaches behind the status bar. */
    private fun applyTopInset() {
        val behind = !wide && screen == Screen.CANVAS
        root.setPadding(root.paddingLeft, if (behind) 0 else bars.top, root.paddingRight, root.paddingBottom)
        stage?.let {
            it.setPadding(0, if (behind) bars.top else 0, 0, 0)
            if (!wide) it.layoutParams = it.layoutParams.apply { height = ui.dp(stageHeight()) + bars.top }
        }
        val night = resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES
        WindowCompat.getInsetsController(window, root).isAppearanceLightStatusBars = !behind && !night
    }
    private fun stageHeight() = (resources.configuration.screenHeightDp * .4f).toInt().coerceIn(250, 360)

    private var paused = false
    override fun onPause() { super.onPause(); paused = true }
    override fun onResume() {
        super.onResume()
        // Permissions may have changed in the system settings.
        if (paused) refreshControls()
        paused = false
    }

    override fun onDestroy() {
        worker.shutdown()
        super.onDestroy()
    }

    private fun refreshControls() = when (screen) {
        Screen.CANVAS -> renderSheet()
        Screen.ALL -> render(keepScroll = true)
        Screen.NAMES -> Unit
    }

    private fun dirty() = draft != original || names != originalNames

    private fun back() {
        when {
            saving -> Unit
            screen == Screen.NAMES -> show(parent)
            screen == Screen.ALL -> show(Screen.CANVAS)
            !dirty() -> finish()
            else -> MaterialAlertDialogBuilder(this).setTitle(R.string.unsaved_title).setMessage(R.string.save_before_exit)
                .setPositiveButton(R.string.save) { _, _ -> save() }
                .setNegativeButton(R.string.discard) { _, _ -> finish() }
                .setNeutralButton(R.string.continue_editing, null).show()
        }
    }

    private fun show(target: Screen) {
        if (target == Screen.NAMES) parent = screen
        screen = target
        render()
    }

    // region Screens

    /** On wide windows the preview stays visible next to every screen; on phones only above the canvas controls. */
    private fun render(keepScroll: Boolean = false) {
        val offset = if (keepScroll) sheetScroll?.scrollY ?: 0 else 0
        root.removeAllViews()
        stage = null
        previewArea = null
        sheet = null
        sheetScroll = null
        root.orientation = if (wide) LinearLayout.HORIZONTAL else LinearLayout.VERTICAL
        if (wide || screen == Screen.CANVAS) {
            stage = createStage().also {
                root.addView(it, if (wide) LinearLayout.LayoutParams(0, MATCH_PARENT, 1f)
                    else LinearLayout.LayoutParams(MATCH_PARENT, ui.dp(stageHeight())))
            }
        }
        val panel = ui.column()
        root.addView(panel, when {
            wide -> LinearLayout.LayoutParams(ui.dp((resources.configuration.screenWidthDp * .5f).toInt().coerceAtMost(440)), MATCH_PARENT)
            else -> LinearLayout.LayoutParams(MATCH_PARENT, 0, 1f)
        })
        when (screen) {
            Screen.CANVAS -> canvas(panel)
            Screen.ALL -> allSettings(panel)
            Screen.NAMES -> nameDays(panel)
        }
        applyTopInset()
        if (offset > 0) sheetScroll?.let { it.post { it.scrollTo(0, offset) } }
    }

    private fun header(title: String) = ui.row(4).apply {
        setPadding(ui.dp(8), ui.dp(10), ui.dp(16), ui.dp(8))
        addView(ui.iconButton(R.drawable.ic_back, ui.string(R.string.back), null) { back() })
        addView(ui.heading(title), ui.weighted())
        // On wide windows the preview next to the screen has the same button.
        if (!wide) addView(ui.primary(ui.string(R.string.save)) { save() })
    }

    private fun createStage(): View = ui.column().apply {
        background = WallpaperDrawable()
        val white = 0xFFFFFFFF.toInt()
        val ink = 0xFF1B1C1F.toInt()
        addView(ui.row(8).apply {
            setPadding(ui.dp(12), ui.dp(10), ui.dp(12), ui.dp(6))
            addView(ui.iconButton(R.drawable.ic_close, ui.string(R.string.close), white, ink) {
                // Leaves the configuration, whichever screen is open next to the preview.
                screen = Screen.CANVAS
                back()
                if (!isFinishing) render()
            })
            addView(ui.heading(ui.string(R.string.config_heading), 18f).apply { setTextColor(white) }, ui.weighted())
            addView(ui.iconButton(R.drawable.ic_settings, ui.string(R.string.all_settings), white, ink) { show(Screen.ALL) })
            addView(ui.primary(ui.string(R.string.save)) { save() })
        })
        previewArea = FrameLayout(context).also {
            it.setPadding(ui.dp(12), 0, ui.dp(12), 0)
            addView(it, LinearLayout.LayoutParams(MATCH_PARENT, 0, 1f))
            // The space left for the widget is only known after layout.
            it.addOnLayoutChangeListener { _, l, t, r, b, ol, ot, or, ob ->
                if (r - l != or - ol || b - t != ob - ot) it.post(::renderPreview)
            }
        }
        val chips = ui.row(6)
        SIZES.forEachIndexed { index, (columns, rows) ->
            val chosen = index == size
            chips.addView(ui.button(ui.string(R.string.preview_cells, columns, rows)) {
                size = index
                render(keepScroll = true)
            }.apply {
                background = ui.rounded(if (chosen) ink else white, 24)
                setTextColor(if (chosen) white else ink)
                isSelected = chosen
                setPadding(ui.dp(13), 0, ui.dp(13), 0)
                minWidth = 0
                minimumWidth = 0
            })
        }
        addView(ui.row(8).apply {
            setPadding(ui.dp(12), ui.dp(6), ui.dp(12), ui.dp(if (wide) 16 else 34))
            addView(ui.sideways(chips), ui.weighted())
            addView(ui.iconButton(R.drawable.ic_moon, ui.string(R.string.preview_dark), if (dark) ink else white, if (dark) white else ink) {
                dark = !dark
                render(keepScroll = true)
            }.apply { isSelected = dark })
        })
    }

    private fun renderPreview() {
        val area = previewArea ?: return
        if (area.height == 0) return
        val (columns, rows) = SIZES[size]
        val width = columns * CELL_WIDTH - CELL_GAP
        val height = rows * CELL_HEIGHT - CELL_GAP
        area.removeAllViews()
        val widget = WidgetPreview(this, draft, WidgetDataLoader.sample(this, draft, names), width, height, dark, element) { select(it) }
        area.addView(ScaledPreviewLayout(this, width, height, (area.height / resources.displayMetrics.density).toInt()).apply { addView(widget) },
            FrameLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT, Gravity.CENTER))
        touched?.let(widget::play)
        touched = null
    }

    private fun select(id: String) {
        element = id
        touched = id
        show(Screen.CANVAS)
    }

    private fun canvas(panel: LinearLayout) {
        val elements = draft.style.elements
        if (elements.none { it.id == element }) element = Elements.STYLE
        val tabs = ui.row()
        elements.forEach { spec ->
            val chosen = spec.id == element
            tabs.addView(ui.column().apply {
                ui.pressable(this)
                isSelected = chosen
                isFocusable = true
                contentDescription = ui.string(spec.label)
                addView(ui.text(ui.string(spec.tab), 14f, chosen, if (chosen) R.color.ui_accent else R.color.ui_sub).apply {
                    gravity = Gravity.CENTER
                    minHeight = ui.dp(45)
                    maxLines = 1
                }, MATCH_PARENT, WRAP_CONTENT)
                // Unlike a plain View, an empty FrameLayout does not claim all the available width.
                addView(FrameLayout(context).apply { if (chosen) background = ui.rounded(ui.color(R.color.ui_accent), 2) }, MATCH_PARENT, ui.dp(3))
                setPadding(ui.dp(7), 0, ui.dp(7), 0)
                setOnClickListener { select(spec.id) }
            }, LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT, 1f))
        }
        val sheetPanel = ui.column().apply {
            if (!wide) background = ui.rounded(ui.color(R.color.ui_ground), 24)
            addView(ui.sideways(tabs).apply { isFillViewport = true; setPadding(ui.dp(6), ui.dp(6), ui.dp(6), 0) }, MATCH_PARENT, WRAP_CONTENT)
            addView(line())
            sheet = ui.page(8).apply { setPadding(ui.dp(20), ui.dp(12), ui.dp(20), ui.dp(24)) }
            sheetScroll = ui.scroll(requireNotNull(sheet))
            addView(sheetScroll, LinearLayout.LayoutParams(MATCH_PARENT, 0, 1f))
        }
        // The rounded sheet covers the lower edge of the wallpaper.
        panel.addView(sheetPanel, LinearLayout.LayoutParams(MATCH_PARENT, 0, 1f))
        if (!wide) {
            (panel.layoutParams as LinearLayout.LayoutParams).topMargin = -ui.dp(24)
            panel.translationZ = 1f
        }
        renderSheet()
    }

    private fun line() = View(this).apply {
        setBackgroundColor(ui.color(R.color.ui_line))
        layoutParams = LinearLayout.LayoutParams(MATCH_PARENT, ui.dp(1))
    }

    private fun renderSheet() {
        val body = sheet ?: return
        val spec = draft.style.elements.first { it.id == element }
        body.removeAllViews()
        if (element == Elements.STYLE) body.addView(styles())
        else body.addView(ui.row().apply {
            minimumHeight = ui.dp(48)
            addView(ui.heading(ui.string(spec.label)), ui.weighted())
            controls.toggle(spec)?.let(::addView)
        })
        permissionRow(spec)?.let(body::addView)
        controls.add(body, spec, advanced = false)
        if (element == Elements.STYLE) resetButton()?.let(body::addView)
        if (element == Elements.WEATHER) body.addView(weatherSource())
        if (element == Elements.NAME_DAY) body.addView(ui.button(ui.string(R.string.edit_name_days)) { show(Screen.NAMES) })
    }

    /** The license of the forecasts asks for this credit. */
    private fun weatherSource() = ui.caption(ui.string(R.string.weather_source)).apply {
        ui.pressable(this)
        minHeight = ui.dp(48)
        gravity = Gravity.CENTER_VERTICAL
        setOnClickListener { openPage("https://open-meteo.com/") }
    }

    private fun openPage(address: String) {
        try { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(address))) }
        catch (_: ActivityNotFoundException) { notice(R.string.open_failed) }
    }

    private fun styles(): View {
        val row = ui.row(12)
        val data = WidgetDataLoader.sample(this, draft, names)
        WidgetStyles.all.forEach { style ->
            val chosen = style == draft.style
            val name = ui.string(style.label)
            val state = ui.string(if (draft.modified(style)) R.string.style_modified else R.string.style_original)
            row.addView(ui.column(2).apply {
                gravity = Gravity.CENTER_HORIZONTAL
                ui.pressable(this, 18)
                isSelected = chosen
                isFocusable = true
                contentDescription = "$name, $state"
                setPadding(ui.dp(3), ui.dp(3), ui.dp(3), ui.dp(3))
                addView(FrameLayout(context).apply {
                    background = ui.rounded(ui.color(R.color.ui_accent), 17).takeIf { chosen }
                    setPadding(ui.dp(3), ui.dp(3), ui.dp(3), ui.dp(3))
                    addView(FrameLayout(context).apply {
                        background = ui.rounded(0xFF6A4577.toInt(), 14)
                        val preview = WidgetPreview(context, draft.copy(styleId = style.id), data, 340, 160, dark)
                        addView(ScaledPreviewLayout(context, 340, 160, 48).apply { addView(preview) },
                            FrameLayout.LayoutParams(ui.dp(102), WRAP_CONTENT, Gravity.CENTER))
                    }, ui.dp(112), ui.dp(66))
                })
                addView(ui.text(name, 14f, chosen, if (chosen) R.color.ui_accent else R.color.ui_ink))
                addView(ui.text(state, 13f, tint = R.color.ui_sub))
                setOnClickListener { choose(style) }
            })
        }
        return ui.sideways(row).apply {
            clipToPadding = false
            setPadding(ui.dp(20), 0, ui.dp(20), 0)
            // The gallery reaches the edges of the screen, which shows that it can be scrolled.
            layoutParams = LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { setMargins(-ui.dp(20), 0, -ui.dp(20), 0) }
            post {
                val chosen = row.getChildAt(WidgetStyles.all.indexOf(draft.style)) ?: return@post
                scrollTo(chosen.left - (width - chosen.width) / 2, 0)
            }
        }
    }

    private fun choose(style: WidgetStyle) {
        draft = draft.copy(styleId = style.id)
        render(keepScroll = screen == Screen.ALL)
    }

    private fun resetButton(): View? = if (!draft.modified(draft.style)) null else ui.button(ui.string(R.string.reset_style)) {
        MaterialAlertDialogBuilder(this).setTitle(R.string.reset_style).setMessage(R.string.reset_style_message)
            .setNegativeButton(R.string.cancel, null).setPositiveButton(R.string.restore) { _, _ ->
                draft = draft.reset(draft.style)
                render()
            }.show()
    }

    /** Offers the permission right where its content is configured. */
    private fun permissionRow(spec: ElementSpec): View? {
        if (spec.id == Elements.WEATHER) return if (!draft.resolve()[SharedOptions.weatherAuto] || DevicePlace.permitted(this)) null
            else locationRow(R.string.location_missing) { permissionLauncher.launch(DevicePlace.PERMISSION) }
        val source = spec.source ?: return null
        val permission = source.permission ?: return null
        return if (source.permitted(this)) null else accessRow(R.string.access_missing) { permissionLauncher.launch(permission) }
    }

    /** Explains more than the other rows, so its button has a line of its own. */
    private fun locationRow(text: Int, request: () -> Unit) = ui.column(8).apply {
        background = ui.rounded(ui.color(R.color.ui_tint), 14)
        setPadding(ui.dp(14), ui.dp(12), ui.dp(14), ui.dp(12))
        addView(ui.text(ui.string(text), 15f))
        addView(ui.primary(ui.string(R.string.grant_access)) { request() }, MATCH_PARENT, WRAP_CONTENT)
    }

    private fun accessRow(text: Int, request: () -> Unit) = ui.row(8).apply {
        background = ui.rounded(ui.color(R.color.ui_tint), 14)
        setPadding(ui.dp(14), ui.dp(6), ui.dp(6), ui.dp(6))
        addView(ui.text(ui.string(text), 15f), ui.weighted())
        addView(ui.primary(ui.string(R.string.grant_access)) { request() })
    }

    /** The found place; null while the place is picked by hand, also for want of the permission. */
    private fun devicePlace(): View? {
        if (!DevicePlace.active(this, draft.resolve())) return null
        val place = located ?: DevicePlace.last(this)
        if (place == Place.NONE && !locating && !locateFailed) locate()
        return ui.column(8).apply {
            val label = ui.string(R.string.place)
            val name = when {
                locating -> ui.string(R.string.place_locating)
                place == Place.NONE -> ui.string(R.string.place_retry)
                else -> place.name.ifEmpty { "${place.latitude}, ${place.longitude}" }
            }
            addView(ui.labelled(label, ui.button(name) { locate() }.apply {
                contentDescription = "$label: $name"
                isEnabled = !locating
            }), MATCH_PARENT, WRAP_CONTENT)
            if (locateFailed) addView(ui.caption(ui.string(R.string.location_failed)))
            addView(ui.caption(ui.string(R.string.location_hint)))
        }
    }

    /** Has a thread of its own, because it may take long and must not hold up saving. */
    private fun locate() {
        if (locating) return
        locating = true
        locateFailed = false
        val context = applicationContext
        thread {
            val place = runCatching { WidgetUpdater.followDevice(context) }.getOrNull()
            runOnUiThread {
                locating = false
                locateFailed = place == null
                located = place ?: located
                if (!isDestroyed) refreshControls()
            }
        }
        root.post(::refreshControls)
    }

    private fun allSettings(panel: LinearLayout) {
        panel.addView(header(ui.string(R.string.all_settings)))
        panel.addView(line())
        val list = ui.page().apply { setPadding(ui.dp(20), ui.dp(8), ui.dp(20), ui.dp(28)) }
        fun group(label: Int) = list.addView(ui.text(ui.string(label), 14f, true, R.color.ui_accent).apply {
            setPadding(0, ui.dp(14), 0, ui.dp(4))
            ViewCompat.setAccessibilityHeading(this, true)
        })
        fun element(spec: ElementSpec) {
            val open = expanded == spec.id
            val summary = if (spec.id == Elements.STYLE) ui.string(draft.style.label) else controls.summary(spec)
            list.addView(ui.row(8).apply {
                addView(entry(ui.string(spec.label), summary, if (open) R.drawable.ic_up else R.drawable.ic_expand) {
                    expanded = if (open) null else spec.id
                    render(keepScroll = true)
                }, ui.weighted())
                controls.toggle(spec)?.let(::addView)
            })
            if (open) {
                list.addView(ui.page(8).apply {
                    setPadding(0, ui.dp(4), 0, ui.dp(16))
                    if (spec.id == Elements.STYLE) addView(styles())
                    permissionRow(spec)?.let(::addView)
                    controls.add(this, spec, advanced = true)
                    if (spec.id == Elements.STYLE) resetButton()?.let(::addView)
                    if (spec.id == Elements.WEATHER) addView(weatherSource())
                    if (spec.id == Elements.TAP) addView(ui.caption(ui.string(R.string.tap_explanation)))
                    if (spec.id == Elements.DISMISS) {
                        addView(ui.caption(ui.string(R.string.dismiss_explanation)))
                        restoreButton()?.let(::addView)
                    }
                })
            }
            list.addView(line())
        }
        group(R.string.group_look)
        draft.style.elements.forEach(::element)
        group(R.string.group_behavior)
        element(SharedOptions.tapping)
        element(SharedOptions.dismissal)
        group(R.string.group_data)
        list.addView(entry(ui.string(R.string.name_days), ui.string(R.string.name_days_hint), R.drawable.ic_next) { show(Screen.NAMES) })
        draft.style.elements.filter { it.source?.permission != null }.forEach { spec ->
            val source = requireNotNull(spec.source)
            val allowed = source.permitted(this)
            list.addView(ui.row(8).apply {
                minimumHeight = ui.dp(60)
                addView(ui.column().apply {
                    addView(ui.text(ui.string(if (spec.id == Elements.BIRTHDAYS) R.string.contacts else R.string.calendar), bold = true))
                    addView(ui.text(ui.string(if (allowed) R.string.access_granted else R.string.access_missing), 14f,
                        tint = if (allowed) R.color.ui_sub else R.color.ui_warning))
                }, ui.weighted())
                if (!allowed) addView(ui.button(ui.string(R.string.grant_access)) {
                    permissionLauncher.launch(requireNotNull(source.permission))
                })
            })
        }
        // Google Play asks for this link inside the app too.
        list.addView(entry(ui.string(R.string.privacy_policy), ui.string(R.string.privacy_policy_hint), R.drawable.ic_next) { openPage(PRIVACY_POLICY) })
        group(R.string.home_title)
        list.addView(ui.caption(ui.string(R.string.home_instructions)))
        list.addView(ui.caption(ui.string(R.string.resize_instructions)).apply { setPadding(0, ui.dp(8), 0, ui.dp(16)) })
        if (dirty()) list.addView(ui.button(ui.string(R.string.discard_changes)) {
            MaterialAlertDialogBuilder(this).setTitle(R.string.discard_title).setNegativeButton(R.string.cancel, null)
                .setPositiveButton(R.string.discard) { _, _ ->
                    draft = original
                    names = originalNames
                    render()
                }.show()
        })
        sheetScroll = ui.scroll(list)
        panel.addView(sheetScroll, LinearLayout.LayoutParams(MATCH_PARENT, 0, 1f))
    }

    /** Works at once, because dismissing is not part of the draft either. */
    private fun restoreButton(): View? {
        val count = DismissedItems.load(this).size
        return if (count == 0) null else ui.button(ui.string(R.string.restore_dismissed, count)) {
            backgroundTask({
                DismissedItems.clear(this)
                WidgetUpdater.refreshAll(this)
            }) {
                notice(R.string.restored_notice)
                render(keepScroll = true)
            }
        }
    }

    private fun entry(title: String, detail: String, icon: Int, action: () -> Unit) = ui.row(12).apply {
        minimumHeight = ui.dp(64)
        ui.pressable(this)
        isFocusable = true
        addView(ui.column().apply {
            addView(ui.text(title, bold = true))
            addView(ui.caption(detail))
        }, ui.weighted())
        addView(ui.icon(icon, 20))
        setOnClickListener { action() }
    }

    private fun nameDays(panel: LinearLayout) {
        panel.addView(header(ui.string(R.string.name_days)))
        val calendar = NameDayCalendar(ui, month, { names }, {
            names = it
            renderPreview()
        }, { month = it })
        panel.addView(calendar.view, LinearLayout.LayoutParams(MATCH_PARENT, 0, 1f))
        panel.addView(line())
        panel.addView(ui.row(8).apply {
            setPadding(ui.dp(16), ui.dp(8), ui.dp(16), ui.dp(12))
            fun action(label: Int, run: () -> Unit) = addView(ui.button(ui.string(label), action = run).apply {
                setPadding(ui.dp(4), 0, ui.dp(4), 0)
            }, ui.weighted())
            action(R.string.import_action) {
                try { importLauncher.launch(arrayOf("text/*", "application/octet-stream")) }
                catch (_: ActivityNotFoundException) { errorDialog(getString(R.string.no_file_picker)) }
            }
            action(R.string.export_action) {
                pendingExport = NameDayStore.serialize(names)
                try { exportLauncher.launch("name-days-${LocalDate.now()}.txt") }
                catch (_: ActivityNotFoundException) { pendingExport = null; errorDialog(getString(R.string.no_file_picker)) }
            }
            action(R.string.restore) {
                MaterialAlertDialogBuilder(this@WidgetConfigActivity).setTitle(R.string.restore_title).setMessage(R.string.restore_message)
                    .setNegativeButton(R.string.cancel, null).setPositiveButton(R.string.restore) { _, _ ->
                        names = NameDayProvider.defaultNames
                        calendar.render()
                        renderPreview()
                    }.show()
            }
        })
    }

    // endregion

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
                val decoder = Charsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT)
                decoder.decode(ByteBuffer.wrap(output.toByteArray())).toString()
            } ?: throw UiMessageException(R.string.file_read_error)
            NameDayStore.importFile(raw)
        }) { imported ->
            MaterialAlertDialogBuilder(this).setTitle(resources.getQuantityString(R.plurals.import_count, imported.size, imported.size))
                .setMessage(R.string.import_message)
                .setNegativeButton(R.string.cancel, null)
                .setNeutralButton(R.string.replace_all) { _, _ -> names = imported; render() }
                .setPositiveButton(R.string.merge) { _, _ -> names = names + imported; render() }.show()
        }
    }

    private fun save() {
        if (saving) return
        val values = draft.resolve()
        if (draft.style.elements.mapNotNull { it.toggle }.none { values[it] }) {
            errorDialog(getString(R.string.enable_element))
            return
        }
        saving = true
        window.setFlags(WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE, WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE)
        val settings = draft
        val savedNames = names.toMap()
        val place = located
        backgroundTask({
            WidgetSettingsStore.save(this, settings)
            NameDayStore.save(this, savedNames)
            if (settings.resolve()[SharedOptions.weatherAuto]) place?.let { DevicePlace.save(this, it) } else DevicePlace.forget(this)
            // A download that failed before starts over with the new settings.
            WeatherJob.cancel(this)
            WidgetUpdater.refreshAll(this)
            if (appWidgetId != AppWidgetManager.INVALID_APPWIDGET_ID) {
                WidgetUpdater.refreshWidget(this, AppWidgetManager.getInstance(this), appWidgetId)
            }
        }) {
            original = settings
            originalNames = savedNames
            setResult(RESULT_OK, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId))
            notice(R.string.saved_notice)
            finish()
        }
    }

    private fun <T> backgroundTask(work: () -> T, completed: (T) -> Unit) {
        worker.execute {
            val result = runCatching(work)
            runOnUiThread {
                if (!isDestroyed && !isFinishing) {
                    saving = false
                    window.clearFlags(WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE)
                    result.fold(completed) { error ->
                        errorDialog(when (error) {
                            is NameDayImportException -> error.displayMessage(this)
                            is UiMessageException -> getString(error.messageId)
                            is CharacterCodingException -> getString(R.string.invalid_utf8)
                            else -> getString(R.string.operation_failed_message)
                        })
                    }
                }
            }
        }
    }

    private fun errorDialog(message: String) {
        MaterialAlertDialogBuilder(this).setTitle(R.string.operation_failed).setMessage(message)
            .setPositiveButton(R.string.ok, null).show()
    }
    private fun notice(message: Int) { Toast.makeText(this, message, Toast.LENGTH_SHORT).show() }

    private companion object {
        /** Columns and rows of the previewed launcher sizes. */
        val SIZES = listOf(4 to 2, 4 to 3, 4 to 1, 2 to 2, 1 to 1)
        const val CELL_WIDTH = 88
        const val CELL_HEIGHT = 90
        const val CELL_GAP = 12
        const val PRIVACY_POLICY = "https://tomika.github.io/daily-widget/privacy.html"
    }
}
