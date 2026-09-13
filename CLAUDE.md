# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## Project

Single-module Android app (`:app`, package `com.tomika.dailywidget`): a resizable home-screen widget showing the date, the Hungarian name day, upcoming contact birthdays and upcoming calendar events, plus a configuration activity. Kotlin only, no Compose, no DI framework, no network access — all data comes from `SharedPreferences`, `ContactsContract` and `CalendarContract`.

## Build & test

`java` is not on PATH in this environment; Gradle needs JDK 21 (`gradle/gradle-daemon-jvm.properties` pins `toolchainVersion=21`). Prefix commands with the Android Studio JBR:

```bash
export JAVA_HOME="C:/Program Files/Android/Android Studio/jbr"
```

```bash
./gradlew testDebugUnitTest      # JVM unit tests (app/src/test)
./gradlew testDebugUnitTest --tests "com.tomika.dailywidget.NameDayImportTest"          # single class
./gradlew testDebugUnitTest --tests "*NameDayImportTest.importsBomWindowsLinesAndLeapDay"  # single test
./gradlew assembleDebug          # build APK
./gradlew installDebug           # install on a connected device/emulator
./gradlew connectedDebugAndroidTest   # instrumented tests (app/src/androidTest), needs a device
./gradlew lint                   # Android Lint; there is no ktlint/detekt setup
```

Configuration cache, parallel execution and the build cache are on; an unexpected `Configuration cache problems` failure usually means a task was given a non-serializable input, not that the cache should be disabled.

`ConfigPanelTest` writes screenshots (`appearance.png`, `calendar.png`, `settings.png`) to the app's external files dir on the device — pull them with `adb` when reviewing UI changes.

## Architecture

Data flow for the widget: `DailyWidgetProvider` (AppWidgetProvider, also reacts to resize via `onAppWidgetOptionsChanged`) → `WidgetUpdater.refreshWidget` → `WidgetConfigStore.load` + `WidgetDataProvider.sectionLines` → `WidgetUpdater.createViews` → `RemoteViews`.

- **Sections are the central abstraction.** `SectionType` (DATE, NAME_DAY, BIRTHDAYS, EVENTS) drives everything: visibility, order, and per-section appearance. Adding a section means touching `SectionType`, `WidgetDataProvider.sectionLines`, `SectionType.label` in `ConfigUi.kt`, and the sample map in `WidgetConfigActivity.renderPreview`.
- **Per-section styling goes through spans, not layouts.** `widget_daily.xml` is just an empty `LinearLayout` container; `WidgetUpdater` calls `removeAllViews` then inflates one `widget_section.xml` `RemoteViews` per visible section, and `WidgetText.styled` applies `TypefaceSpan`/`StyleSpan`/`AbsoluteSizeSpan`/`ForegroundColorSpan`. These spans must survive parceling into the launcher process — `WidgetRenderingTest` asserts exactly that, so don't swap in non-parcelable spans or `RemoteViews` setters that RemoteViews doesn't allow. The same `WidgetText.styled` renders the in-app live preview, which is why preview and widget look identical.
- **All widget instances share one config.** `appWidgetId` is only used to return the configure-activity result; nothing is stored per-instance. `WidgetUpdater.refreshAll` re-renders every instance on save.
- **Two stores, one prefs file.** `WidgetConfigStore` (layout/appearance/lookahead) and `NameDayStore` (`name_days` key) both live in the `daily_widget_config` prefs. Keys are flat and derived from section names (`visible_DATE`, `order_DATE`, `family_DATE`, …).
- **Legacy-appearance migration is implicit.** Per-section keys fall back to the old global `font_size`/`font_style`/`text_color` values in `WidgetConfigStore.load`, and `WidgetConfig.appearance()` falls back again in memory. Keep both fallbacks when changing `SectionAppearance`.
- **`NameDayStore.load` falls back to `NameDayProvider.defaultNames` only when the key is absent** — a saved empty map stays empty. `NameDayProvider` holds the 365-entry bundled Hungarian table (sourced from Wikipedia; see README for attribution and revisions), asserted complete by `NameDayStoreTest`.
- **Two name-day parsers with deliberately different strictness:** `deserialize` is lenient (skips bad lines; used for prefs and saved-instance-state round-trips) while `importFile` is strict (throws `IllegalArgumentException` with a Hungarian, line-numbered message on malformed rows, duplicate dates, `=` in names, >500 chars or an empty result; used for user file import). Don't collapse them.

### Config activity

`WidgetConfigActivity` is a three-tab (Megjelenés / Névnapok / Beállítások) screen with **no layout XML** — every view is created in code by the `ConfigUi` helper (`card()`, `slider()`, `choice()`, `pickColor()`, …), with `SectionAdapter` (drag-and-drop RecyclerView + accessible move popup) and `NameDayCalendar` (month grid, search, per-day edit dialog) as the two large sub-views. `res/values/strings.xml` is mostly stale from an earlier XML-based screen; current UI text is hardcoded Hungarian in the Kotlin sources — match that language and tone when adding UI.

Editing model: `draft`/`names` are mutated in memory and compared against `original`/`originalNames` for the dirty state; nothing is persisted until `save()`, which also blocks the window and refreshes widgets. `renderPage()` rebuilds the current tab from scratch — state that must survive activity recreation goes into `onSaveInstanceState` (`draft` is `Serializable` for this reason). All I/O (file import/export, save+refresh) runs on the single-thread `worker` executor via `backgroundTask`, which re-enables the save button and reports failures in a dialog.

File import/export uses `ActivityResultContracts.OpenDocument`/`CreateDocument` (SAF) — deliberately no storage permission; import is capped at 1 MB and decoded with a strict UTF-8 decoder.

`MainActivity` is only a launcher shim that forwards to `WidgetConfigActivity`.

## Testing conventions

`app/src/test` is plain JUnit 4 on the JVM with no Robolectric — anything needing a `Context` (stores, `RemoteViews`, the activity) belongs in `app/src/androidTest`. Instrumented tests that touch `SharedPreferences` use `InstrumentationRegistry.getInstrumentation().context` (the test APK) rather than `targetContext`, so a test run never clobbers real user settings; keep that distinction when adding store tests.
