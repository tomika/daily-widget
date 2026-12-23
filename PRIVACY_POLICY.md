# Privacy Policy — Daily Widget

*[Magyar változat lent / Hungarian version below](#adatvédelmi-szabályzat--daily-widget)*

Effective date: December 23, 2026

This privacy policy applies to the Daily Widget Android application (package name: `com.tomika.dailywidget`, referred to below as "the app").

## In short

The app contains no advertising, analytics, or crash-reporting services, and its developer receives no data about you. Your contacts and calendar never leave your device.

The app uses the internet for one purpose only: the **weather, which is off by default**. If you switch it on, the app sends the approximate coordinates of the place to a weather service. It only uses the location of your device if you separately ask for it and allow it.

## What data the app accesses, and why

To render the home screen widget, the app may request the following system permissions. All of them are optional:

- **Contacts (READ_CONTACTS)** — used only so the widget can display upcoming birthdays based on the contacts stored on your phone.
- **Calendar (READ_CALENDAR)** — used only so the widget can display upcoming calendar events.
- **Approximate location (ACCESS_COARSE_LOCATION)** — used only if you switch on automatic detection of the place, so the widget can show the weather of the place where you are.
- **Location in the background (ACCESS_BACKGROUND_LOCATION)** — a separate choice. If you allow it, the app also reads the approximate location **when it is closed or not in use**, about once an hour, so that the weather on the widget follows you. Without it, the place is only updated when you open the app.

The names, birthdays and events are **requested directly from the system on every widget refresh, processed in memory, and never sent anywhere**. The app does not save them. If you dismiss an item from the widget, the app remembers its technical identifier and date on your device, so that it stays hidden.

Every permission can be revoked at any time in the system Settings app. Without access to the contacts or the calendar, the widget does not show birthdays or events. Without access to the location, the app uses the place you picked by hand.

If you choose an app to be started from the widget, the app reads the list of apps that have a launcher icon. The list is only used to show you the choices; only your choice is saved.

## Weather

This section only applies if you switch on the weather.

- **Open-Meteo** (open-meteo.com) supplies the forecasts and the place search. The app sends it the coordinates of the chosen or detected place, rounded to about one kilometer, and the time zone of the device; for a search, also the name you typed and the language of the app. As with any internet connection, the service sees the IP address of your device. The app sends no name, account, or device identifier. See the [terms and privacy information of Open-Meteo](https://open-meteo.com/en/terms).
- **The location service of the system** (usually provided by Google) turns the detected coordinates into the name of a place. The rounded coordinates are passed to it for this purpose.
- The connections are encrypted (HTTPS).

If you set a website to be opened from the widget, it opens in your browser, where the privacy policy of that website applies.

## What data the app stores

The app saves the following **only on your own device**, using Android's `SharedPreferences` mechanism, inaccessible to any third party:

- widget display settings (layout, font, size, color, margins, order, etc.);
- the name-day list you may have edited or imported;
- the place you picked for the weather, the app and the website you chose to open from the widget;
- the identifiers of dismissed items;
- if you use the weather, the last forecast, and with automatic detection the last detected place. No history of places is kept, and the detected place is deleted when you switch automatic detection off and save.

If Android's automatic system backup is enabled on your phone, the settings and the name-day list may be included in your regular device backup tied to your Google account — that is a feature of the Android operating system itself, not data transmission performed by the app. The detected place, the forecast and the dismissed items are excluded from the backup.

## File import/export

To import or export the name-day list from/to a file, the app uses Android's built-in document picker (Storage Access Framework). This grants access only to the single file you explicitly choose — the app does not request or receive broad storage access and cannot reach any other files on your device.

## Data sharing with third parties

Apart from the requests described under [Weather](#weather), the app **shares no data** with any third party. It contains no advertising framework, analytics, or tracking service (e.g. Google Analytics, Firebase, ad SDKs).

## Children's privacy

The app does not knowingly collect data from children. It has no accounts, and nothing is sent unless the weather is switched on.

## Data deletion

The app stores its data on your device only. Uninstalling the app deletes all of it; a copy of the settings may remain in the system backup of your Google account, which you can delete there. The developer holds no data that could be deleted. Requests already sent to the weather service are handled according to its own terms.

## Changes to this policy

This privacy policy may be updated from time to time, for example when the app's features change. The date of the last update is shown at the top of this document. The version published at this location is always the currently effective one.

## Contact

For questions about this privacy policy or the app, the developer can be reached at:

**116955+tomika@users.noreply.github.com**

---

# Adatvédelmi szabályzat — Daily Widget

*[English version above](#privacy-policy--daily-widget)*

Hatályos: 2026. december 23.

Ez az adatvédelmi szabályzat a Daily Widget (csomagnév: `com.tomika.dailywidget`, a továbbiakban: "az alkalmazás") Android alkalmazásra vonatkozik.

## Röviden

Az alkalmazás nem tartalmaz hirdetést, analitikát vagy hibakövető (crash reporting) szolgáltatást, és a fejlesztője semmilyen adatot nem kap rólad. A névjegyeid és a naptárad soha nem hagyják el az eszközödet.

Az alkalmazás egyetlen célra használja az internetet: az **időjáráshoz, amely alapból ki van kapcsolva**. Ha bekapcsolod, az alkalmazás elküldi a hely hozzávetőleges koordinátáit egy időjárás-szolgáltatónak. Az eszközöd helyét csak akkor használja, ha ezt külön kéred és engedélyezed.

## Milyen adatokhoz fér hozzá az alkalmazás, és miért

Az alkalmazás a home screen widget megjelenítéséhez az alábbi rendszerengedélyeket kérheti. Mindegyik megadása önkéntes:

- **Névjegyek (READ_CONTACTS)** — kizárólag azért, hogy a widgeten megjeleníthesse a közelgő születésnapokat a telefonon tárolt névjegyek alapján.
- **Naptár (READ_CALENDAR)** — kizárólag azért, hogy a widgeten megjeleníthesse a közelgő naptári eseményeket.
- **Hozzávetőleges hely (ACCESS_COARSE_LOCATION)** — kizárólag akkor, ha bekapcsolod a település automatikus felismerését, hogy a widget annak a helynek az időjárását mutassa, ahol vagy.
- **Hely a háttérben (ACCESS_BACKGROUND_LOCATION)** — külön választható. Ha engedélyezed, az alkalmazás **bezárva vagy használaton kívül is** lekéri a hozzávetőleges helyet, nagyjából óránként, hogy a widgeten az időjárás kövessen téged. Enélkül a hely csak az alkalmazás megnyitásakor frissül.

A neveket, születésnapokat és eseményeket az alkalmazás **minden widget-frissítéskor közvetlenül a rendszertől kéri le, futás közben dolgozza fel, és sehova nem küldi el**. Nem is menti el őket. Ha egy elemet eltüntetsz a widgetről, az alkalmazás az eszközödön megjegyzi annak technikai azonosítóját és dátumát, hogy rejtve maradjon.

Bármelyik engedély bármikor visszavonható a rendszer Beállítások alkalmazásában. A névjegyekhez vagy a naptárhoz való hozzáférés nélkül a widget nem mutat születésnapokat, illetve eseményeket. Helyhozzáférés nélkül az alkalmazás a kézzel választott települést használja.

Ha a widgetről indítandó alkalmazást választasz, az alkalmazás lekéri az ikonnal rendelkező alkalmazások listáját. A listát csak a választék megjelenítésére használja, és csak a választásodat menti el.

## Időjárás

Ez a szakasz csak akkor érvényes, ha bekapcsolod az időjárást.

- Az előrejelzést és a településkeresést az **Open-Meteo** (open-meteo.com) adja. Az alkalmazás elküldi neki a választott vagy felismert hely nagyjából egy kilométerre kerekített koordinátáit és az eszköz időzónáját, kereséskor pedig a beírt nevet és az alkalmazás nyelvét is. Mint minden internetes kapcsolatnál, a szolgáltató látja az eszközöd IP-címét. Nevet, fiókot vagy eszközazonosítót az alkalmazás nem küld. Lásd az [Open-Meteo feltételeit és adatvédelmi tájékoztatóját](https://open-meteo.com/en/terms).
- A felismert koordinátákhoz a település nevét **a rendszer helyszolgáltatása** (általában a Google-é) adja meg. Ehhez megkapja a kerekített koordinátákat.
- A kapcsolat titkosított (HTTPS).

Ha a widgetről megnyitandó weboldalt adsz meg, az a böngésződben nyílik meg, és ott az adott weboldal adatvédelmi szabályai érvényesek.

## Milyen adatokat tárol az alkalmazás

Az alkalmazás a következőket menti el **kizárólag a saját eszközödön**, az Android `SharedPreferences` mechanizmusával, harmadik fél számára hozzáférhetetlen módon:

- a widget megjelenítési beállításai (elrendezés, betűtípus, méret, szín, margók, sorrend stb.);
- az esetlegesen általad szerkesztett vagy importált névnap-lista;
- az időjáráshoz választott település, valamint a widgetről megnyitandó alkalmazás és weboldal;
- az eltüntetett elemek azonosítói;
- ha használod az időjárást, az utolsó előrejelzés, automatikus felismerésnél pedig az utolsó felismert hely. A korábbi helyekről nem készül napló, és a felismert hely törlődik, ha kikapcsolod az automatikus felismerést, és mentesz.

Ha az Android rendszer-mentés (automatikus biztonsági mentés) engedélyezve van a telefonodon, a beállítások és a névnap-lista bekerülhetnek a Google-fiókodhoz kötött rendszeres eszközmentésbe — ez a Google Android operációs rendszerének funkciója, nem az alkalmazás saját adattovábbítása. A felismert hely, az előrejelzés és az eltüntetett elemek nem kerülnek bele a mentésbe.

## Fájl importálás/exportálás

A névnap-lista fájlból történő importálásához/exportálásához az alkalmazás az Android beépített dokumentumválasztóját (Storage Access Framework) használja. Ez kizárólag a te magad által kiválasztott fájlhoz ad hozzáférést — az alkalmazás nem kér és nem kap általános tárhely-hozzáférési engedélyt, és nem fér hozzá más fájlokhoz az eszközödön.

## Adatmegosztás harmadik felekkel

Az [Időjárás](#időjárás) alatt leírt kéréseken kívül az alkalmazás **nem oszt meg semmilyen adatot** harmadik féllel. Nincs beépített hirdetési keretrendszer, analitikai vagy nyomkövető szolgáltatás (pl. Google Analytics, Firebase, hirdetési SDK).

## Gyermekek adatainak védelme

Az alkalmazás nem gyűjt tudatosan adatot gyermekektől. Nincsenek benne felhasználói fiókok, és semmit nem küld el, amíg az időjárás nincs bekapcsolva.

## Adatok törlése

Az alkalmazás csak az eszközödön tárol adatot. Az eltávolítása (uninstall) mindet törli; a beállítások másolata megmaradhat a Google-fiókod rendszermentésében, amelyet ott törölhetsz. A fejlesztőnél nincs törölhető adat. Az időjárás-szolgáltatónak már elküldött kéréseket a szolgáltató a saját feltételei szerint kezeli.

## A szabályzat módosítása

Ezt az adatvédelmi szabályzatot időről időre frissíthetjük, például az alkalmazás funkcióinak változása esetén. A módosítás dátumát a dokumentum tetején jelezzük. A mindenkor hatályos verzió ezen az oldalon érhető el.

## Kapcsolat

Az adatvédelmi szabályzattal vagy az alkalmazással kapcsolatos kérdés esetén az alábbi e-mail címen érhető el a fejlesztő:

**116955+tomika@users.noreply.github.com**
