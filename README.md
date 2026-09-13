# daily-widget

Android home screen widget showing:
- current date
- Hungarian name day
- upcoming birthdays from contacts
- upcoming calendar events

The configuration screen supports:
- drag-and-drop section order, visibility switches and accessible move actions
- individual font family, size, style and color for every section
- live sample preview and background color/opacity picker
- birthday/event lookahead days
- monthly name day calendar, name/date search and per-day editing/reset
- UTF-8 file import/export through Android's system document picker (`MM-DD=Name1, Name2`)
- validated imports with a merge/replace confirmation
- explicit Save, discard confirmation, and draft restoration after activity recreation

The document picker grants access only to the selected file; no broad storage permission is needed.
Imported and edited name days are saved with the rest of the settings. Export includes the current draft.
All widget instances share these settings; tap any widget to reopen configuration.

## Name day data

The bundled defaults are adapted from Wikipedia's
[Name days in Hungary](https://en.wikipedia.org/w/index.php?title=Name_days_in_Hungary&oldid=1372627499),
cross-checked against the verified Hungarian
[date-based name day list](https://hu.wikipedia.org/w/index.php?title=Magyar_n%C3%A9vnapok_list%C3%A1ja_d%C3%A1tum_szerint&oldid=29163865).
Wikipedia text is available under the
[Creative Commons Attribution-ShareAlike 4.0 License](https://creativecommons.org/licenses/by-sa/4.0/).
