package com.tomika.dailywidget

import android.Manifest
import android.appwidget.AppWidgetManager
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.os.Bundle
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.CheckBox
import android.widget.EditText
import android.widget.SeekBar
import android.widget.Spinner
import android.widget.TextView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat

class WidgetConfigActivity : AppCompatActivity() {
    private var appWidgetId: Int = AppWidgetManager.INVALID_APPWIDGET_ID

    private val permissionLauncher = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        WidgetUpdater.refreshAll(this)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_widget_config)
        appWidgetId = intent?.extras?.getInt(
            AppWidgetManager.EXTRA_APPWIDGET_ID,
            AppWidgetManager.INVALID_APPWIDGET_ID
        ) ?: AppWidgetManager.INVALID_APPWIDGET_ID
        setResult(RESULT_CANCELED)

        val config = WidgetConfigStore.load(this)
        val sections = SectionType.entries

        val visibilityBoxes = mapOf(
            SectionType.DATE to findViewById<CheckBox>(R.id.chk_date),
            SectionType.NAME_DAY to findViewById<CheckBox>(R.id.chk_name_day),
            SectionType.BIRTHDAYS to findViewById<CheckBox>(R.id.chk_birthdays),
            SectionType.EVENTS to findViewById<CheckBox>(R.id.chk_events)
        )
        visibilityBoxes.forEach { (section, box) -> box.isChecked = config.visibility[section] == true }

        val orderSpinners = mapOf(
            SectionType.DATE to findViewById<Spinner>(R.id.order_date),
            SectionType.NAME_DAY to findViewById<Spinner>(R.id.order_name_day),
            SectionType.BIRTHDAYS to findViewById<Spinner>(R.id.order_birthdays),
            SectionType.EVENTS to findViewById<Spinner>(R.id.order_events)
        )
        val orderValues = (1..sections.size).map(Int::toString)
        val orderAdapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, orderValues)
        orderSpinners.forEach { (section, spinner) ->
            spinner.adapter = orderAdapter
            val index = config.sectionOrder.indexOf(section).coerceAtLeast(0)
            spinner.setSelection(index)
        }

        val styleSpinner = findViewById<Spinner>(R.id.spinner_style)
        styleSpinner.adapter = ArrayAdapter(
            this,
            android.R.layout.simple_spinner_dropdown_item,
            listOf("Normál", "Félkövér", "Dőlt", "Félkövér dőlt")
        )
        styleSpinner.setSelection(config.fontStyle.coerceIn(0, 3))

        val sizeSeek = findViewById<SeekBar>(R.id.seek_font_size)
        val sizeLabel = findViewById<TextView>(R.id.lbl_font_size)
        sizeSeek.progress = config.fontSizeSp - 10
        sizeLabel.text = getString(R.string.font_size_template, config.fontSizeSp)
        sizeSeek.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                sizeLabel.text = getString(R.string.font_size_template, progress + 10)
            }

            override fun onStartTrackingTouch(seekBar: SeekBar?) = Unit
            override fun onStopTrackingTouch(seekBar: SeekBar?) = Unit
        })

        val txtColor = findViewById<EditText>(R.id.input_text_color)
        val bgColor = findViewById<EditText>(R.id.input_bg_color)
        txtColor.setText(String.format("#%08X", config.textColor))
        bgColor.setText(String.format("#%08X", config.backgroundColor))

        val birthdayDays = findViewById<EditText>(R.id.input_birthday_days)
        val eventDays = findViewById<EditText>(R.id.input_event_days)
        birthdayDays.setText(config.birthdayDaysAhead.toString())
        eventDays.setText(config.eventDaysAhead.toString())

        val namesInput = findViewById<EditText>(R.id.input_name_days)
        namesInput.setText(NameDayStore.serialize(NameDayStore.load(this)))

        findViewById<Button>(R.id.btn_permissions).setOnClickListener {
            permissionLauncher.launch(arrayOf(Manifest.permission.READ_CONTACTS, Manifest.permission.READ_CALENDAR))
        }

        findViewById<Button>(R.id.btn_name_days_import).setOnClickListener {
            val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            val raw = clipboard.primaryClip?.getItemAt(0)?.coerceToText(this)?.toString().orEmpty()
            if (raw.isBlank()) return@setOnClickListener
            namesInput.setText(raw)
            val imported = NameDayStore.deserialize(raw)
            NameDayStore.save(this, imported.ifEmpty { NameDayProvider.defaultNames })
            namesInput.setText(NameDayStore.serialize(NameDayStore.load(this)))
            WidgetUpdater.refreshAll(this)
        }

        findViewById<Button>(R.id.btn_name_days_export).setOnClickListener {
            val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            clipboard.setPrimaryClip(ClipData.newPlainText("name_days", namesInput.text))
        }

        findViewById<TextView>(R.id.permissions_status).text = permissionSummary()

        findViewById<Button>(R.id.btn_save).setOnClickListener {
            val order = orderSpinners.entries
                .sortedBy { it.value.selectedItemPosition }
                .map { it.key }
            val saved = WidgetConfig(
                visibility = visibilityBoxes.mapValues { it.value.isChecked },
                sectionOrder = order,
                fontSizeSp = sizeSeek.progress + 10,
                fontStyle = styleSpinner.selectedItemPosition,
                textColor = parseColor(txtColor.text.toString(), config.textColor),
                backgroundColor = parseColor(bgColor.text.toString(), config.backgroundColor),
                birthdayDaysAhead = birthdayDays.text.toString().toIntOrNull()?.coerceIn(1, 30) ?: config.birthdayDaysAhead,
                eventDaysAhead = eventDays.text.toString().toIntOrNull()?.coerceIn(1, 30) ?: config.eventDaysAhead
            )
            WidgetConfigStore.save(this, saved)
            NameDayStore.save(this, NameDayStore.deserialize(namesInput.text.toString()).ifEmpty { NameDayProvider.defaultNames })
            WidgetUpdater.refreshAll(this)
            if (appWidgetId != AppWidgetManager.INVALID_APPWIDGET_ID) {
                val result = Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
                setResult(RESULT_OK, result)
            }
            finish()
        }
    }

    private fun parseColor(raw: String, fallback: Int): Int =
        try {
            Color.parseColor(raw)
        } catch (_: IllegalArgumentException) {
            fallback
        }

    private fun permissionSummary(): String {
        val contacts = ContextCompat.checkSelfPermission(this, Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED
        val calendar = ContextCompat.checkSelfPermission(this, Manifest.permission.READ_CALENDAR) == PackageManager.PERMISSION_GRANTED
        return getString(
            R.string.permissions_template,
            if (contacts) "igen" else "nem",
            if (calendar) "igen" else "nem"
        )
    }
}
