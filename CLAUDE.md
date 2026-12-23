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

- **Sections are the central abstraction.** `SectionType` (DATE, NAME_DAY, BIRTHDAYS, EVENTS) drives visibility, order, appearance and prefix/suffix. Adding a section means updating `WidgetDataProvider.sectionLines`, the localized label in `WidgetFormatting`, and preview samples in `WidgetConfigActivity.renderPreview`.
- **Rendering uses parcelable spans and weighted RemoteViews rows.** `WidgetLayout.panels` groups visible DATE and NAME_DAY at their first position, preserving their relative order. `WidgetLayout.rows` lays out those panels in row-major columns (auto, vertical, horizontal or grid). `WidgetText.panel` joins the date pair with individual spans and measures their combined width to choose spaces or a compact newline; section spacing does not separate the pair. `WidgetUpdater` uses exact launcher sizes on API 31+, portrait/landscape size bounds on older versions. The four margins are padding inside the widget; panel spacing is separate. Long text is ellipsized to the available row height. `WidgetText.styled` applies parcelable font/size/color spans. The live preview applies the same RemoteViews at independently selectable cell widths and heights, scaling the result down only when needed to fit the configuration screen.
- **All widget instances share one config.** `appWidgetId` is only used to return the configure-activity result; nothing is stored per-instance. `WidgetUpdater.refreshAll` re-renders every instance on save.
- **Two stores, one prefs file.** `WidgetConfigStore` (layout/appearance/lookahead and absolute/relative birthday date style) and `NameDayStore` (`name_days` key) both live in the `daily_widget_config` prefs. Keys are flat and derived from section names (`visible_DATE`, `order_DATE`, `family_DATE`, …).
- **Legacy-appearance migration is implicit.** Explicit per-section keys still override legacy global `font_size`/`font_style`/`text_color`. Without saved keys the defaults are bold DATE at 16 sp, italic NAME_DAY at 16 sp, normal BIRTHDAYS at 16 sp and normal EVENTS at 14 sp. The in-memory fallback also uses section defaults while honoring the global font/color fields. A draft-only reset action restores typography and empty labels while retaining colors. Existing colors become the light palette; dark text defaults to near-white. Dark/light backgrounds and per-section text colors are independent. Auto mode uses day/night-qualified `widget_daily.xml` to select between two pre-rendered palettes when the host reinflates; forced modes use `widget_fixed.xml`.
- **`NameDayStore.load` falls back to `NameDayProvider.defaultNames` only when the key is absent** — a saved empty map stays empty. `NameDayProvider` holds the 365-entry bundled Hungarian table (sourced from Wikipedia; see README for attribution and revisions), asserted complete by `NameDayStoreTest`.
- **Two name-day parsers with deliberately different strictness:** `deserialize` is lenient (prefs and saved state), while `importFile` throws a typed `NameDayImportException` on malformed/duplicate rows, invalid names or empty files. The UI localizes that error with its line number; the parser remains JVM-testable.

### Config activity

`WidgetConfigActivity` is a three-tab (Appearance / Name days / Settings) screen built in code with `ConfigUi`, `SectionAdapter` and `NameDayCalendar`. All user-facing text belongs in `res/values/strings.xml` (English fallback) and `res/values-hu/strings.xml` (Hungarian), including errors and accessibility labels. Month/day names use the resource configuration locale; bundled Hungarian personal names remain data. Both null and empty prefixes mean no prefix; all prefixes and suffixes default to empty. The date pattern is validated against a LocalDate; empty means the localized default. Locale changes refresh widgets.

On Appearance, a pinned preview panel stays outside the settings ScrollView, so layout/margin edits remain visible. `SectionListView` measures the entire section editor list with an unspecified height and delegates scrolling to the parent, independent of preview dimensions or section visibility.

Editing model: `draft`/`names` are mutated in memory and compared against `original`/`originalNames` for the dirty state; nothing is persisted until `save()`, which also blocks the window and refreshes widgets. `renderPage()` rebuilds the current tab from scratch — state that must survive activity recreation goes into `onSaveInstanceState` (`draft` is `Serializable` for this reason). All I/O (file import/export, save+refresh) runs on the single-thread `worker` executor via `backgroundTask`, which re-enables the save button and reports failures in a dialog.

File import/export uses `ActivityResultContracts.OpenDocument`/`CreateDocument` (SAF) — deliberately no storage permission; import is capped at 1 MB and decoded with a strict UTF-8 decoder.

`MainActivity` is only a launcher shim that forwards to `WidgetConfigActivity`.

## Testing conventions

`app/src/test` is plain JUnit 4 on the JVM with no Robolectric — anything needing a `Context` (stores, `RemoteViews`, the activity) belongs in `app/src/androidTest`. Instrumented tests that touch `SharedPreferences` use `InstrumentationRegistry.getInstrumentation().context` (the test APK) rather than `targetContext`, so a test run never clobbers real user settings; keep that distinction when adding store tests.
