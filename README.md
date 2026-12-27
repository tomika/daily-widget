# daily-widget

Android home screen widget showing:
- current date
- Hungarian name day
- upcoming birthdays from contacts
- upcoming calendar events
- the weather of a chosen place (off by default)

## Styles

- **Calendar sheet** – a colored date block with the name day and a list of what is coming up
- **Agenda** – birthdays and events merged into one list by day
- **Floating text** – large serif text directly on the wallpaper
- **Blossoming branch** – the date on a slice of wood under a branch that comes alive when touched: petals or leaves fall,
  a butterfly flies or it snows, depending on the chosen season or the date
- **Classic** – the original text layout with automatic, vertical, horizontal or grid arrangement

Every style is a starting point: the shape of the date and the name day, the kind of list, fonts, sizes,
colors, opacity and rounding can be changed one by one, so parts of the styles can be combined.
Each style remembers its own changes and can be reset separately.

## Configuration

- live preview of the real widget at five sizes, in light and dark; tap a part of it to adjust that part
- all settings in one list behind the gear button, including margins, order, prefixes and date format
- separate light and dark colors, with automatic or forced mode
- birthday and event lookahead days
- how long name days, birthdays and events stay visible once they are over (by default birthdays for 2 days, the others not at all)
- removing an item from the widget by tapping it, set separately for past and upcoming items: never, after confirmation or at once
  (by default only past ones, after confirmation); the calendar and the contacts are not changed, and removed items can be brought back
- searchable name day calendar with per-day editing and reset
- UTF-8 file import/export through Android's system document picker (`MM-DD=Name1, Name2`), validated, with merge or replace
- English and Hungarian UI, widget text, errors and accessibility labels
- explicit Save, discard confirmation, and draft restoration after activity recreation

The document picker grants access only to the selected file; no broad storage permission is needed.
All widget instances share the same settings; change them from the app icon or, from Android 12 on, by holding the widget.
Tapping an event or the date opens the calendar and tapping a birthday opens the contact; what each part opens (its content, the calendar, any installed app, the settings or nothing; for the weather also a website) can be chosen separately.
The widget refreshes itself when an event ends and at midnight; to save power Android may delay this by about 10 minutes.
Widgets can start at 1×1 and resize in both directions. Smaller sizes show less, starting with what comes next.
An empty date pattern uses the language default; custom patterns use Java DateTimeFormatter date fields.
Settings saved by versions without styles are kept as the Classic style.

## Weather

Forecasts and the place search come from [Open-Meteo.com](https://open-meteo.com/), whose data is available under
[CC BY 4.0](https://creativecommons.org/licenses/by/4.0/). The service needs no key and is free for
[non-commercial use](https://open-meteo.com/en/terms) only.
The weather is off by default. The app sends the name typed into the place search and the coordinates of the chosen place,
rounded to about a kilometer. The forecast is downloaded about once an hour when there is
a connection, and the last one is used until then. Nothing else in the app uses the internet.

The place can also follow the device. This is a separate switch, off by default, and only then does the app ask for the approximate location.
The place is updated whenever the settings of the widget are opened; a visible widget is not enough, and the location is never used in the background.
Without access the place picked by hand is used. The name of the found place comes from the geocoder of the system (usually a Google service).
Only the last place is kept, on the device and outside of backups, until the switch is turned off.

## Building on Windows

Both scripts use the JDK of Android Studio unless `JAVA_HOME` is set.

- `install.bat` builds the debug version and installs it on the connected device over the existing one, keeping its settings.
  With several devices, name one: `install.bat SERIAL`. The app is installed for the main user of the device only.
- `release.bat` builds the signed bundle for Google Play into the `release` folder and raises the version by itself:
  1.2.3 is followed by 1.2.4, with `release.bat minor` by 1.3.0, with `release.bat major` by 2.0.0, and `release.bat 1.4.0` makes exactly that version.
  The version is kept in `version.properties` and only changes when the bundle is ready: commit that file after a release.
  The keystore, its alias and its password are asked for once and remembered in `keystore.properties`, which git ignores.
  Windows encrypts the password for the current user on the current computer; delete the file to enter everything again.

A device that has the app from Google Play does not accept the debug version over it, and the other way round, because their signatures differ.

## Name day data

The bundled defaults are adapted from Wikipedia's
[Name days in Hungary](https://en.wikipedia.org/w/index.php?title=Name_days_in_Hungary&oldid=1372627499),
cross-checked against the verified Hungarian
[date-based name day list](https://hu.wikipedia.org/w/index.php?title=Magyar_n%C3%A9vnapok_list%C3%A1ja_d%C3%A1tum_szerint&oldid=29163865).
Wikipedia text is available under the
[Creative Commons Attribution-ShareAlike 4.0 License](https://creativecommons.org/licenses/by-sa/4.0/).

## Privacy and license

The [privacy policy](PRIVACY_POLICY.md) is also published as [a web page](https://tomika.github.io/daily-widget/privacy.html), which the app links to.

The source code is under the [MIT License](LICENSE). The name day table in `NameDayProvider.kt` is adapted from Wikipedia
and stays under CC BY-SA 4.0, see above.
