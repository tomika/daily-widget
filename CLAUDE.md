# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## Project

Single-module Android app (`:app`, package `com.tomika.dailywidget`): a resizable home-screen widget showing the date, the Hungarian name day, upcoming contact birthdays, upcoming calendar events and the weather, plus a configuration activity. Kotlin only, no Compose, no DI framework. Data comes from `SharedPreferences`, `ContactsContract` and `CalendarContract`; only the optional weather uses the network.

## Working agreements

- When the user writes `RFC`, review the uncommitted changes and fix clear issues. Ask before proceeding whenever the right fix is unclear or a decision is needed. Then commit the changes, preferably one commit per feature or coherent change. Keep changes together when splitting them would be cumbersome.
- Commit messages: one short line in English, nothing more — no body and no trailer lines (e.g. no `Co-Authored-By`). The hook `.githooks/commit-msg` rejects a body and `Co-Authored-By`; turn it on once per clone with `git config core.hooksPath .githooks`, and do not bypass it with `--no-verify`. Git does not run it for `git revert`, so shorten that message with `git commit --amend`.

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

`install.bat` (debug build to the connected device) and `release.bat` (signed Play bundle in `release/`) are the user's scripts. `release.bat` only starts `tools/release.ps1`, which has to run in Windows PowerShell 5.1 (ASCII only). `version.properties` holds the last version name and whether it was released; the version code is calculated from the name, in the script and in `app/build.gradle.kts` alike. During a release the new version is passed as `-PreleaseVersion` and saved only after signing. The key passwords are kept encrypted (DPAPI) in the ignored `keystore.properties` and must not get into command lines, output or the environment of Gradle. Keep the `.bat` files in CRLF.

Configuration cache, parallel execution and the build cache are on; an unexpected `Configuration cache problems` failure usually means a task was given a non-serializable input, not that the cache should be disabled.

`ConfigPanelTest` and `WidgetRenderingTest` write screenshots (`canvas-*.png`, `settings*.png`, `names*.png`, `widgets-*.png`) to the app's external files dir on the device — pull them with `adb` when reviewing UI changes. Note that `connectedDebugAndroidTest` uninstalls the app afterwards, including its settings; `adb shell am instrument` does not.

## Architecture

Data flow for the widget: `DailyWidgetProvider` → `WidgetUpdater.refreshWidget` → `WidgetSettingsStore.load` + `WidgetDataLoader.load` → `WidgetStyle.layout(Scene)` → `WidgetPlan` → `PlanRenderer` → `RemoteViews`.

Everything in the `style` package is built around these parts:

- **`WidgetStyle`** is a base layout: id, label, palette option, `ElementSpec`s and a `layout` function. `WidgetStyles.all` is the registry. `ModularStyle` is one composition engine with three presets (`CALENDAR_SHEET`, `AGENDA`, `FLOATING`), which is why their parts can be mixed. `ClassicStyle` is the widget's original text layout. `NatureStyle` is a small style with a layout of its own; use it as the model for new ones.
- **`Setting` descriptors** (`Options.kt`, `OptionSets.kt`) say what can be adjusted. The canvas, the list of all settings, storage and defaults are all generated from them; `SettingControls` maps each descriptor type to a control. `Traits` marks a setting as advanced (only in the full list), shared between styles, conditionally visible, or resetting others when changed.
- **`WidgetSettings`** stores only values that differ from the defaults, keyed `styleId.settingId` or `shared.settingId`. Ids and enum codes are persisted, so they must stay stable. Defaults may depend on other values (a form decides its font size, the palette decides colors).
- **`WidgetDataSource`** returns raw data (dates, names, `Upcoming` items) — never formatted text — and declares its permission and sample data. Only sources requested by `WidgetStyle.sources` are queried.
- **`UpcomingLists`** draws birthdays, events, past name days and permission notes into any area; `ListOptions` holds its settings. Every style with a list should use them (`ClassicStyle`, which is one running text, does not).
- **`WeatherBlock`** does the same for the weather, with its settings in `WeatherOptions`: a row or columns per day (`draw`), icon and temperature only (`drawBrief`) or for one-cell heights (`drawCompact`). It must not push out the next upcoming item.
- **`WidgetPlan`** is a flat list of fills, icons, pictures and labels in dp plus the touch zones of the elements. It is free of Android classes, so layouts are tested on the JVM with a fake `TextMeasurer` and `WidgetTexts`.
- **`PlanRenderer`** is the only place that knows `RemoteViews`. A line break shares the spans of the text before it, otherwise Android 11 makes the lines taller than measured. Each item is a full-size view positioned by padding, because size setters need API 31. Corner radii are prepared shapes in 4 dp steps for the same reason.

**Adding a style:** write a `WidgetStyle` (or a new `ModularPreset`), add it to `WidgetStyles.all`, add its strings in both languages. The configuration, storage, preview and the generic tests pick it up. **Adding data:** write a `WidgetDataSource` and add it to an element. **A new kind of control** needs a `Setting` subclass and a branch in `SettingControls`.

**Touch effects.** `PlanBuilder.picture` with a `touchLabel` draws a clickable picture. Its drawable is an `<animated-selector>` whose transition from the pressed state is an `<animated-vector>`, so the launcher plays it without waking the app. The animation must end in the state of the still picture. The preview plays it through `WidgetPreview.play`. The branches of `NatureStyle` are generated: change `tools/generate_branch.py` and run it instead of editing the XML.

Other things to know:

- **All widget instances share one config.** `appWidgetId` is only used to return the configure-activity result; `WidgetUpdater.refreshAll` re-renders every instance on save.
- **Light and dark.** Colors are stored per mode. Auto mode parcels both palettes and the day/night-qualified `widget_daily.xml` selects one when the host reinflates; forced modes use `widget_fixed.xml`. On API 31+ every launcher size is sent, limited to six because of the binder limit. The root of these layouts has the id `@android:id/background`, by which launchers find the background of a widget.
- **Past and dismissed items.** `DataSources` decides what is still shown after it is over (`*.keep` settings) and marks it `past`. Styles only report where an item is drawn (`PlanBuilder.tap`); `Dismissal` decides from the settings whether a tap asks (`DismissActivity`), removes at once (`DismissReceiver`) or neither. `DismissedItems` keeps the ids in its own prefs file. Use `List<Upcoming>.fitting`, so that past items never push out upcoming ones.
- **Tapping.** Dismissing comes first; otherwise `Opening` opens the `Origin` of an item (calendar event or contact) or acts for a `WidgetPart` such as the date or the weather (`PlanBuilder.tapPart`), depending on the `tap.*` setting of that part (`TapOptions`). `TapMode.APP` starts the app stored in `tap.*.app`; an app that is gone counts as nothing. `TapMode.WEB` opens `tap.*.web`, which `WebAddress` limits to http and https. A part set to nothing gets a view that keeps the touch from the background. Name days have no origin. Nothing opens the settings unless the user chooses so; `reconfigurable` in `daily_widget_info.xml` offers them on long press.
- **Refreshing.** `WidgetData.nextChange` is the moment the content goes out of date; `RefreshAlarm` schedules an inexact alarm for it.
- **Weather.** `WeatherSource` only reads the cache of `WeatherStore`. Every refresh calls `WeatherJob.update`, which schedules a download when the cache is older than 55 minutes; the job stores it and refreshes the widgets. `WeatherService` talks to Open-Meteo: free without a key for non-commercial use, and the credit in the weather settings is required by its license. Send nothing but the searched name and the rounded coordinates. `DevicePlace.current` decides whose weather is shown: the found place if `weather.auto` is on and permitted, otherwise the picked one. The location is deliberately never used in the background (Google Play restricts it, and the user does not want it): only `WidgetConfigActivity` may look for the device, through `WidgetUpdater.followDevice` whenever it comes to the front, and jobs and refreshes use the last place. `backup_rules.xml` and `data_extraction_rules.xml` keep the location out of backups. `org.json` does not work in JVM tests, so parsing is tested on the device.
- **Migration.** `LegacySettings` turns preferences written before styles existed into `ClassicStyle` settings when no `style` key is present. Old keys are left in place. Without any saved settings the default is `CALENDAR_SHEET`.
- **The preview applies the real RemoteViews** with the application context: the inflater of an AppCompat activity substitutes views that reject `RemoteViews` calls.
- **`NameDayStore.load` falls back to `NameDayProvider.defaultNames` only when the key is absent** — a saved empty map stays empty. It shares the `daily_widget_config` prefs file under `name_days`. `NameDayProvider` holds the 365-entry bundled Hungarian table (sourced from Wikipedia; see README for attribution and revisions), asserted complete by `NameDayStoreTest`.
- **Two name-day parsers with deliberately different strictness:** `deserialize` is lenient (prefs and saved state), while `importFile` throws a typed `NameDayImportException` on malformed/duplicate rows, invalid names or empty files. The UI localizes that error with its line number; the parser remains JVM-testable.

### Config activity

`WidgetConfigActivity` is built in code with `ConfigUi` and has three screens over one draft: the live canvas (preview, style gallery, tabs per element; touching a part of the preview opens its tab), all settings (behind the gear) and the name day calendar. From 600 dp of width the preview stays next to every screen. Permissions are requested where their content is configured.

All user-facing text belongs in `res/values/strings.xml` (English fallback) and `res/values-hu/strings.xml` (Hungarian), including errors and accessibility labels. Month/day names use the resource configuration locale; bundled Hungarian personal names remain data. Locale changes refresh widgets.

Editing model: `draft`/`names` are compared against `original`/`originalNames` for the dirty state; nothing is persisted until `save()`, which also blocks the window and refreshes widgets. State that must survive activity recreation goes into `onSaveInstanceState` (`WidgetSettings` is `Serializable` for this reason). All I/O (file import/export, save+refresh) runs on the single-thread `worker` executor via `backgroundTask`, which reports failures in a dialog.

File import/export uses `ActivityResultContracts.OpenDocument`/`CreateDocument` (SAF) — deliberately no storage permission; import is capped at 1 MB and decoded with a strict UTF-8 decoder.

`MainActivity` is only a launcher shim that forwards to `WidgetConfigActivity`.

The privacy policy exists twice with the same text: `PRIVACY_POLICY.md` and `docs/privacy.html`. Change both together. GitHub Pages serves `docs`, and all settings link to that page (`PRIVACY_POLICY` in `WidgetConfigActivity`), so its address must stay.

## Testing conventions

`app/src/test` is plain JUnit 4 on the JVM with no Robolectric — anything needing a `Context` (stores, `RemoteViews`, the activity) belongs in `app/src/androidTest`. Instrumented tests that touch `SharedPreferences` use `InstrumentationRegistry.getInstrumentation().context` (the test APK) rather than `targetContext`, so a test run never clobbers real user settings; keep that distinction when adding store tests.

`ModularStyleTest.randomCombinationsNeverOverlapOrLeaveTheWidget` tries 20,000 seeded setting and size combinations; a failure message contains the exact settings to reproduce it.
