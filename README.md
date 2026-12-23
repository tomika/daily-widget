# daily-widget

Android home screen widget showing:
- current date
- Hungarian name day
- upcoming birthdays from contacts
- upcoming calendar events

The configuration screen supports:
- drag-and-drop section order, visibility switches and accessible move actions
- individual font family, size and style for every section
- separate light/dark text and background palettes, with automatic or forced light/dark mode
- a bulk text-color picker for all sections in the selected palette
- editable section prefixes and suffixes, plus validated date formats
- exact-size live previews (1×1, 3×2, 6×1, 6×3), with a background color/opacity picker
- automatic, vertical, horizontal or configurable grid layout
- four independent content margins and panel spacing
- English and Hungarian UI, widget text, errors and accessibility labels
- birthday/event lookahead days
- monthly name day calendar, name/date search and per-day editing/reset
- UTF-8 file import/export through Android's system document picker (`MM-DD=Name1, Name2`)
- validated imports with a merge/replace confirmation
- explicit Save, discard confirmation, and draft restoration after activity recreation

The document picker grants access only to the selected file; no broad storage permission is needed.
Imported and edited name days are saved with the rest of the settings. Export includes the current draft.
All widget instances share these settings; tap any widget to reopen configuration.

Widgets can start at 1×1 and resize in both directions (cell sizes depend on the launcher).
Automatic layout balances rows against the available height and the minimum column width;
wide, short widgets place panels side by side. Date and name day share a compact block, on one line when their styled text fits, otherwise on consecutive lines. That block sits at the first of their positions; the pair keeps its relative order. Other panels run left to right, then down.
Appearance offers manual layout overrides, grid columns, margins and spacing below a pinned live preview. Small widgets
truncate long text; hide sections or reduce font sizes to fit more. The palette selector on
Appearance controls which colors you edit and preview, independently of the widget theme.
Prefixes and suffixes surround each entire panel, including multiline content; empty values
hide the labels. All prefixes and suffixes default to empty. Default fonts are bold date, italic name day and normal birthdays at 16 sp, with events at 14 sp. Saved custom styles remain available; the font/label reset button applies these defaults to an existing configuration. An empty date pattern
uses the language default; custom patterns use Java DateTimeFormatter date fields.

## Name day data

The bundled defaults are adapted from Wikipedia's
[Name days in Hungary](https://en.wikipedia.org/w/index.php?title=Name_days_in_Hungary&oldid=1372627499),
cross-checked against the verified Hungarian
[date-based name day list](https://hu.wikipedia.org/w/index.php?title=Magyar_n%C3%A9vnapok_list%C3%A1ja_d%C3%A1tum_szerint&oldid=29163865).
Wikipedia text is available under the
[Creative Commons Attribution-ShareAlike 4.0 License](https://creativecommons.org/licenses/by-sa/4.0/).
