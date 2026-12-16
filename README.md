<div align="center">

<img src="app/src/main/ic_launcher-playstore.png" width="120" alt="白い熊 天気 icon" />

# 白い熊 天気

**A feature-rich weather app in the house black-yellow.**

A fork of [Breezy Weather](https://github.com/breezy-weather/breezy-weather) — forecast, observations,
nowcasting, air quality, pollen and alerts from more than 50 weather sources — with **major
additions**: several forecast sources stacked side by side for the same place, meteogram-style trend
charts, an animated radar and forecast map drawn on a basemap of our own, a live theming page that
repaints the app as you drag a slider, a black-yellow repaint that reaches every surface upstream
draws, two hand-cut weather-icon packs, Czechia's national weather service, Kachelmannwetter as a
source, long-term climate averages and a year at a glance, the whole app in Japanese and Czech, headless backup
automation for the 保存復元 batch, app data that survives a wiped phone, and the weather feed behind
白い熊's watch face.

Installs **side-by-side** with Breezy Weather (app id `shiroikuma.tenki`).

**📥 Latest release: [`6.2.2+041`](https://github.com/ShiroiKuma0/shiroikuma-tenki/releases/latest)** — [all releases & APK downloads »](https://github.com/ShiroiKuma0/shiroikuma-tenki/releases)

</div>

---

## 📊 Several forecasts, one screen

Upstream lets a location pick **one** forecast source. Here the Forecast row opens a multi-select
panel with drag-to-reorder, and the hourly and daily cards draw **one chart per source**, stacked in
the order you arranged, under a single title and one shared tab row — switch to precipitation and
every source switches with you, so you are always comparing like with like.

Each source is fetched and cached in its own right, so a second opinion survives a cold start rather
than appearing only after a refresh. The first source in the list stays the location's identity: it
feeds the header, the widgets and the notification exactly as before.

The charts stand on **one column axis**, which is what makes them comparable at a glance. A source
added today has no history, so its first column would otherwise be the current hour while the source
above it opened three hours earlier — the same place on the screen meaning a different hour on each
chart. Each card takes the union of every selected source's hours, or of their local days, and hands
a source the columns it does not reach as **blanks**: hour label and banding, no curve and no icon,
so missing history reads as missing rather than as a chart that starts somewhere else. And a swipe on
any one of them **carries the others with it**, so the same column stays under your finger all the
way down the card.

---

## 📈 Meteogram trend charts

The trend cards are redrawn along meteogram lines. The area under the curve is **filled with the
colour of the temperature at that point** — one scale, shared with the details screen, that turns
cold below 16°. No gridlines, no axis, no reference rules: hours and days are delimited by alternating
bands instead, with a divider at midnight and a dashed rule at now on both charts.

Both charts open on a window of your choosing — so many hours behind and ahead, so many days across —
sized so exactly those columns fill the screen, on any screen. The **temperature scale follows what
is on the screen**: wherever you scroll or pinch to, the warmest thing in view reaches the top of the
pane and the coldest sits on the floor, so the shape of the day is never squashed by a peak you
cannot see. The daily chart merges the day and night curves into a single trace that rises through
each day and falls through each night, and always opens on today, whatever each source's week is long
enough to fill. Now is ruled on it as well, **placed by when that day's peak and trough actually
happen** rather than by the clock: the rule is anchored on the hour the source's own forecast tops out
and the hour it bottoms out, so on a summer afternoon that peaks at five it stands low on the rise at
two, where the calendar would already have put it past the top. Between midnight and dawn it therefore
sits in *yesterday's* column, falling towards a low at dawn — which is where that night is drawn. Where
a source publishes a day with only one of its halves — ČHMÚ's outlook files
each night's minimum under the day it precedes, so its last day arrives without one — the missing
half is filled in from the day-to-night swing of the days around it, drawn faded and without a
reading: the shape is ours, the figures stay theirs. Rain sits along the foot of both at hourly
resolution, and falls back to millimetres for sources that report no probability.

Both cards **keep a month of history** and plot it: a refresh no longer throws away the hours and
days it has already fetched, so the weather that actually happened stays one swipe to the left of now
— for every stacked source at once. Both cards **pinch to zoom**, widening the columns rather than
scaling the drawing, so labels and icons keep their size and fewer hours simply fit on the screen;
the level is remembered per card, and a button at the top right puts zoom and scroll back without
fetching anything.

Graph heights, the hourly window, the days across the daily graph, and whether the stacked charts
scroll together are all on the 白い熊 天気 page.

---

## 🎨 The 白い熊 天気 UI page

Every knob that shapes the app's look, on one page — colours, fonts, sizes, roundness, border and
divider widths, indent step, row padding, group spacing. It is not a settings screen that takes
effect on restart: each write lands in preferences *and* in Compose state, so dragging a slider
repaints the app underneath you. The page is themed by the very values it edits, which makes the app
its own preview.

Colours come from an RGBA picker with a one-click row of colours already in use; fonts from a picker
that renders every candidate — including `.ttf`/`.otf` files you import — in its own glyphs. The
border, divider and roundness sliders all reach **0 meaning "draw nothing"**, not "the Material
default".

The page follows the house page grammar: a search field that finds any item in English, Japanese or
Czech and flashes it, a chip index whose chips are dragged to reorder the sections, an *About this
app* block, and folding sections, each with an icon in its own colour. **Every colour the app
paints is a role** on the page — pill frames, switches, menus, dialogs, tabs, section icons — with
↺ per role and a reset for all. **App language** comes first: 日本語 and English pinned, then every
language the app is mostly translated into, each with its flag, applied at once to this app only.

Reach it from Settings (first item), by **long-pressing the settings cog** on the locations screen,
or by long-pressing the ≡ or the ⋮ on the main screen.

Under *Export / Import* sits the backup: a settable backup directory — red until it is set,
yellow once it is — the newest archive found there, and a category list (UI, app settings,
weather source configuration, locations, imported fonts). Exports are written atomically, `.part`
first and renamed only when the archive is complete, as `shiroikuma-tenki_<yyyy-MM-dd_HH-mm-ss>.zip`,
the same filename shape every sister app uses.

---

## 🌗 Black-yellow, all the way down

The repaint reaches past Compose. `BreezyWeatherTheme` is the single wrapping point every screen
goes through, so swapping the `ColorScheme`, `Shapes` and `Typography` there themes the whole Compose
app at once — but an XML view cannot be reached that way, so the locations card, the main weather
cards, the trend tab buttons, the chips and the snackbar are painted by hand from the *same* knobs.

Upstream defines its `md_theme_*` palette four times over — `values`, `values-night`, and again in
`values-v31` / `values-night-v31`, where it points at Android's Material You **system** colours. On
any phone running Android 12 or newer the qualified pair wins, so an override that only touches
`values` does nothing at all. All four are overridden here, and the built APK carries no
dynamic-colour variant left to beat us.

Cards sit at elevation 0 with their ground set outright, because Material lightens an elevated
surface by compositing a tint over it — that tint was the grey. Tag chips are yellow-outlined pills
that **reverse** to a yellow ground when selected, which is the only state difference a two-colour
palette can carry. Wind arrows take the accent rather than the Beaufort green-to-red scale, since the
number is printed beside every one of them. Air quality and UV keep upstream's scales on purpose:
there the colour **is** the reading.

The animated header is upstream's own weather scene — drifting cloudscape, rain, meteor shower —
recoloured rather than deleted. A hardware layer with a duotone filter maps every pixel's brightness
onto the Background → Accent ramp at composite time, so what upstream drew blue-to-white comes out
black-to-yellow with its shape and motion intact, for every weather implementor at once. How far a
bright pixel travels is a slider; 0 drops the scene entirely and takes the flat view instead.

---

## ⛅ Three weather-icon packs

The twelve weather codes, re-drawn in the house yellow, in two packs cut from one geometry model:
**traced** is stroke-only line-art like the launcher mark, **full** fills the same silhouettes.
Filling is one rule — a path that closes gets a fill — and a filled shape is stroked as well at the
same width, so its outer edge lands exactly where the traced one's does and the two packs register
pixel for pixel. Upstream's set stays, listed as **Breezy Weather**, so the whole change is one tap
away from being undone.

Each pack is complete: the animated icon and its layers, the widget and notification minis in light,
grey and dark, the notification small icon, and the launcher-shortcut badge and adaptive foreground —
130 drawables apiece, all emitted by `tools/icon/emit_weather_icons.py`, which is the only source.

The animators are upstream's, borrowed by name, and the layer split matches what each one moves, so
the icons still breathe, drift and fall. Line-art has no fill to hide an overlap behind, so the
composites are laid out disjoint: in partly-cloudy the sun sits clear of the cloud rather than behind
it, which upstream can get away with and line-art cannot.

---

## 🇨🇿 Czechia, from the Czech weather service

Upstream's coverage table lists Czechia's agency and nothing else — nobody had worked out what ČHMÚ
publishes. It turns out to be a lot, and the fork now reads five things from it: **forecasts**,
**current observations**, **air quality**, **warnings** and **temperature normals**, all of it open
data under CC BY 4.0.

The warnings are the interesting part. ČHMÚ geocodes them by ORP district and ships **no polygon**,
so knowing which of the 206 districts you are standing in is the whole problem. The boundaries are
bundled and answered offline, once per location — but the codes ČHMÚ uses are the statistical
office's, not the land register's, and nothing publishes the mapping between them. So it is derived,
by Czech alphabetical rank within each region (where `ch` is one letter and sorts after `h`), and
then **proved against ČHMÚ's own bulletin** before a single byte is written. That check paid for
itself immediately: Prague is 1100 rather than 1101, and Moravskoslezský is prefixed 81 though its
NUTS 3 code says 080.

Current conditions come from the nearest station of the observing network, deepened with sea-level
pressure, dew point and cloud cover wherever one of the three dozen professional stations is close
enough — and captioned with the duty forecaster's own regional text forecast. Air quality prefers
background stations over the kerbside ones, so you get the air the town is breathing rather than a
traffic canyon.

The forecast looked impossible at first: ČHMÚ's own point forecasts read as prose and its ALADIN
output ships as GRIB2. But `chmi.cz` is a shell that renders empty and fills itself from an
undocumented JSON API — so the numbers behind its web pages are numbers after all, and the fork reads
them straight, for **your exact coordinates** rather than for the nearest listed town.

Three days of it, hour by hour. The half of the meteogram that is already past is then **overwritten
with what the nearest station actually measured**, out of the very ten-minute stream the current
observation comes from — so the curve to the left of *now* is history rather than a model's memory of
what it expected. Beyond three days the daily tab falls back to ČHMÚ's nine-day outlook, which is one
forecast for the entire country and is labelled as such rather than passed off as local.

The same model still reaches the app the other way too — **ČHMÚ ALADIN** is selectable in the
Open-Meteo source at 1 km — and the two are worth stacking, since where they disagree it is the
post-processing talking.

---

## 📅 Long-term averages and the year at a glance

Two linked cards under the daily forecast. The averages card draws the average day of the year —
high and low, precipitation with its chance of a wet day, sunshine, wind — a year back and a year
ahead, from Open-Meteo's ERA5 history: the official 1991–2020 normal, the newest thirty years, the
last ten, or **any period you add** (fixed years back to 1940, or the latest so many). The year card
draws the chosen period five ways — lines, a band with the rain beneath, a month table, a ring with
a hand you turn to any day, and a calendar heat map — each pinched taller or shorter on its own.
The two cards share the chosen period: pick it in either, the other follows.

## 🌦️ Kachelmannwetter as a source

Kachelmannwetter's forecast — 72 hours and 14 days, worldwide — read from the place's public page
in a hidden browser view, from the same numbers its own charts draw. When the site's browser check
gets in the way, the refresh dialog says so, and a button opens the page to pass it by hand.

---

## 🗺️ The Meteomap — weather in motion, on a map we draw

Upstream ships no radar at all, and its own documentation tells you to bookmark somebody else's
website. For Czechia there is now a full-screen animated map instead, opened from a line-art emblem
beside the temperature: **ALADIN hour by hour for three days** — temperature, rain, snow, cloud,
wind, humidity and sunshine, each its own layer — and **an hour of radar**, five-minute observation
with ČHMÚ's own nowcast running on past the present. Time slider, play/pause, loop, five speeds;
pinch to zoom, drag to pan.

**The fields are repainted in our colours, and exactly.** ČHMÚ publishes the scale it painted each
field with, printed ticks included — so every pixel's colour is turned back into the reading it
stands for, and coloured again from the app's own palette. Temperature uses the very stops the hourly
meteogram uses: a colour on the map and a colour on the chart mean the same degree. Rain, snow and
radar are blue. The same machinery reads the map's own numbers back out at **twelve towns**, so the
temperature labels that follow the playback cost no request of their own — checked against ČHMÚ's
point forecasts, all twelve agreed within half a degree.

**The ground under the weather is ours.** Czechia comes from the 206 ORP district boundaries the app
already carries for alert geocoding; the rivers, lakes and inter-country frontiers are cut from
public-domain Natural Earth into a 35 KB bundled file. **No map tiles are fetched from anyone**, so
there are no third-party terms and the country arrives in the house black and yellow without being
asked. Weather beyond the border is drawn too, only dimmed — a shower crossing from Saxony matters
long before it arrives, and clipping it away would hide the thing worth watching.

Under the slider runs a miniature of the field above: the location's own hourly forecast for that
layer, filled column by column in the layer's own colours, with day boundaries and hour marks ruled
through the chart **and** the track together — so a bump in the curve ties to a place on the slider.

Data © ČHMÚ, CC BY 4.0.

---

## 🤖 On the 保存復元 batch

The app implements the sister-app backup-automation contract, so 白い熊 自由作業盤 can drive its
export headlessly as part of the one-run batch across every app: an intent in, the export run in a
foreground service (never in the receiver, which would be ANR'd mid-write), progress reported with
real counts rather than a percentage, and one terminal reply carrying the path, the byte count and
the human size.

**And 白い熊 応用管理 can now back the app up *with its data*, and put it back on a wiped phone.**
That is the point of the second door: a `ContentProvider` that hands the archive through a file
descriptor the caller opened, so the bytes land inside 応用管理's own encrypted, checksummed backup
instead of beside it. Restoring an app then means installing the APK and streaming the data back,
which is as close to root-level backup as a phone without root gets.

The two doors are protected differently, on purpose. The batch's export **writes only where it was
told to and reports what it did**, so it needs no caller check and the switch now ships **on** — a
phone that has just been wiped has nobody to turn it on, and a gate that only works once the phone is
set up is no gate for setting one up. The data door is the dangerous half, because there the caller
says where this app's data goes, so it identifies who is asking three ways: an **exact** package name
(never a prefix — any sideloaded app may call itself `shiroikuma.evil`), the uid the kernel reports
rather than the one the caller declares, and a **pinned signing certificate**, which is what still
holds on a clean phone where a missing package's name is free for anyone to take.

「Use authorization token?」 remains, defaulting to off, for closing this app off deliberately. A token
sent to the app while it is not asking for one is **ignored, never refused** — tokens outlive the
settings they were pasted for, and refusing them would turn one switch into half a batch failing. All
three rows sit in the Export/Import section of the UI page, where backup lives.

---

## ⌚ Weather on 白い熊's wrist

白い熊's HUAWEI Band 11 Pro draws whatever the phone last pushed to it, and that number used to be
typed in by hand — so the face went stale whenever it was forgotten. The app now answers 白い熊
自由作業盤 directly: which locations it holds, which forecast sources each of those carries, and one
location-and-source's figures. No second app has to phone a weather service, and nothing new sees
白い熊's coordinates, because this app already had them.

Every answer comes out of the cache exactly as it was last stored — no network, no geocoding, no API
quota — because a watch face updates constantly and has to keep working with the phone offline.
Staleness is reported rather than repaired.

The reply is shaped to be honest rather than convenient. An alternate forecast source carries
forecast arrays alone, so only a location's own source can produce a real observation — and not even
that always, since plenty of sources report no current conditions at all. Every answer says which of
the two kinds it is holding, and a figure the source simply does not have arrives **empty rather than
as a zero**: a band draws a real 0 °C if you hand it one, and a wrong temperature on the wrist is
worse than a blank one.

The band wants a **forecast**, not a reading, and it is strict about it: it treats the current-weather
push and the forecast as one record, and refuses the whole thing below exactly 24 hourly and 8 daily
entries — so a short forecast takes the temperature and the place down with it. The reply therefore
carries the series themselves: 24 hours from the one now in progress, up to 15 days from today,
conditions, UV and wind beside them. **A slot we do not hold is an empty element, never a repeat and
never an interpolation.** Padding a single temperature out to 24 hours satisfies the count and draws a
flat line, which is a lie with a chart around it; a source that reports three-hourly comes back
honestly sparse instead. The hour grid takes its alignment from the data rather than from our clock,
because a half-hour timezone puts its hours on the half hour.

And because this app holds **several sources per location**, an empty answer has to mean that none of
them has it. A field the chosen source does not carry is borrowed from the next source cached against
that location — per field, not per query, so a source that knows the temperature but not the UV index
no longer costs the UV index. A whole array is borrowed or none of it, re-indexed onto the same hours
and days so position by position it still means what it did, and the reply **names the source it
borrowed from**. A borrowed figure is never passed off as the chosen source's own.

---

## 🖤 The house look

The launcher icon is upstream's four-blade pinwheel redrawn as stroke-only line-art, pure `#FFFF00`
on black — the same treatment every sister app's icon gets. The adaptive icon, the round icon, the
monochrome (Material You) layer and the whole legacy mipmap set are all cut from one geometry model
by `tools/icon/emit_launcher.py`, so the mark is identical at every density and re-runnable byte for
byte.

The app carries our name everywhere it used to carry upstream's: launcher label, About screen,
notification channels, the data-sharing permission dialog, and every link out of the app.

---

## 🍴 How this fork is built

Breezy Weather is unusually fork-friendly, and this fork uses that path rather than fighting it:

- Upstream gates its own branding behind a `-Pbreezy` Gradle property. **We never pass it**, so the
  build automatically takes `app/src/res_fork/` (our icon and brand name) instead of
  `app/src/res_breezy/`, reads the `app.*` links from `gradle.properties` instead of the `breezy.*`
  ones, and takes its AboutLibraries config from `config-fork/`.
- Upstream's licence forbids redistributing a modified APK with the brand config enabled, and
  `LICENSE_ADDITIONAL` requires modified versions to be marked as different from the original — which
  is exactly what this fork does.
- The code namespace stays `org.breezyweather`. Only the `applicationId` differs, so rebasing onto a
  new upstream release never turns into a mass rename.

| | |
| --- | --- |
| Upstream | [breezy-weather/breezy-weather](https://github.com/breezy-weather/breezy-weather) (LGPL-3.0) |
| Tracked by | upstream **release tags** — `main` mirrors the newest tag, `custom` carries our work |
| App id | `shiroikuma.tenki` |
| Flavor | `basic` (upstream's "standard" — all sources), arm64-v8a |
| Version | `<upstream version>+NNN`, e.g. `6.2.2+001`; `versionCode = <upstream code> * 10000 + N` |

---

## 🔧 Building

```bash
JAVA_HOME=/usr/lib/jvm/java-21-openjdk-amd64 ./gradlew buildFork
```

`buildFork` assembles the signed `basic` release, copies the arm64-v8a split to `~/tmp/` as
`shiroikuma-tenki_<version>_arm64-v8a.apk`, and bumps the build counter. Release signing reads a
gitignored `keystore.properties` at the repo root.

---

## 📄 License

LGPL-3.0, inherited from upstream — see [`LICENSE`](LICENSE) and
[`LICENSE_ADDITIONAL`](LICENSE_ADDITIONAL). The trademarks, logos and brand of the Breezy Weather
project are **not** covered by that licence and are not used here: this app has its own name, its own
icon and its own signing key. All credit for the weather app itself goes to the Breezy Weather
contributors.
