# Changelog

**白い熊 天気** is 白い熊's fork of
[Breezy Weather](https://github.com/breezy-weather/breezy-weather). This file carries **both**
histories: our fork releases first, then upstream's own changelog below, unchanged.

Fork releases are named `<upstream version>+NNN` and each says which upstream release it is built on.
Our block sits above upstream's so their new versions land further down the file and a rebase never
has to merge the two histories by hand.

---

## 白い熊 天気 6.2.2+009 — 2026-09-28

Built on upstream **v6.2.2**. One fix: **background updates had silently stopped** — on 白い熊's phone
for 19 days — and nothing in the app would ever have started them again.

- **The job was not throttled; it did not exist.** The interval still read one hour thirty, the app
  was exempt from every battery restriction and Doze, yet the system's job scheduler held nothing for
  it. The weather was only ever refreshed by opening the app.
- **Upstream schedules the update in two places only.** `Migrations.upgrade`, which runs when the
  installed version is newer than the stored `last_version_code`, and the settings screens when a
  value changes. Nothing else puts the job back — and WorkManager cannot either: it re-registers a
  force-stopped job from its own database, and that database was empty.
- **Our backup is what emptied it.** "App settings" exported the whole preferences file,
  `last_version_code` included. Restored onto an app whose data had been cleared, before its first
  launch, it told the migration the current version had already been set up — so the one call that
  schedules the job was skipped, and stayed skipped until the next version bump.
- **The backup no longer carries install state.** `last_version_code` and the refresh timestamps
  (`weather_update_last_timestamp`, `weather_manual_update_last_*`, `language_update_last_timestamp`,
  `app_update_check_last_timestamp`) describe this install, not a choice. They are left out of new
  exports and skipped when an older archive still has them, so every existing backup is safe to
  restore.
- **Every start now checks the jobs are really there.** Each job the settings ask for — the
  background update and the today / tomorrow forecast notifications — is looked up in WorkManager,
  and only a missing one is scheduled. A job already enqueued is left alone, so opening the app never
  resets its timing. This also heals any install already affected: the first start of this build
  puts the job back.
- **A settings restore rebuilds the jobs,** so a restored interval or forecast time takes effect
  instead of waiting for the settings screen to be touched. If 応用管理 force-stops the app straight
  after the import, the start-up check catches it.

Both restore paths are covered — the Export/Import panel on the 白い熊 天気 UI page and the headless
保存復元 contract share one restore core.

## 白い熊 天気 6.2.2+008 — 2026-09-09

Built on upstream **v6.2.2**. One fix, in Export/Import: a restored archive brought every location
back drawing a **single** provider, throwing away the multi-source arrangement behind the charts.

- **The alternates were not mis-restored — they were never written down.** The export wrote only
  upstream's one-source-per-feature fields and never the fork's own two ordered lists,
  `forecastSources` (the hourly charts) and `dailyForecastSources` (the daily ones). A restored
  location came back with both empty, and an empty list means "only the identity source". The
  locations reappeared, each with a forecast, which is exactly why it looked like it had worked.
- **The two lists are exported the way the database holds them, and the asymmetry is deliberate.**
  The hourly list is normalised, since the identity source always has to lead it; the daily one goes
  in raw, because empty there means "follow the hourly list". Baking the hourly list into the daily
  slot would have restored today's rendering perfectly and severed that link for good — the daily
  charts would have stopped following an hourly list changed later.
- **A restore over a live install was erasing per-source handles.** The export asked for its
  locations without their parameters, and the restore hands whatever it carries to a repository call
  that deletes every parameter a location does not bring with it. So `accu.cityId`, `nws.gridX` and
  the rest were not merely absent from the archive; importing one **removed** them from the phone.
  They now ride along, small as they are, and `needsGeocodeRefresh` with them.
- **Old archives still restore, and that is the one thing to watch.** The zip format stays at
  version 1: the new keys are additive, an older build ignores them, and an archive written before
  this release simply has no lists to read — which yields an empty list, precisely what those
  locations already meant. The corollary matters more: **a backup taken with `6.2.2+007` or earlier
  does not contain the arrangement at all.** Export once from this build before relying on the round
  trip.

Both paths are fixed at once — the Export/Import panel on the 白い熊 天気 UI page and the headless
保存復元 contract share one export core and one restore core.

---

## 白い熊 天気 6.2.2+007 — 2026-09-05

Built on upstream **v6.2.2**. One fix, in the automation surface added in `6.2.1+062`: asking this
app to export could **kill it**, and only ever when nobody was watching.

- **A broadcast is a background start.** The receiver that answers `EXPORT_STATE` handed the work to
  a foreground service, as it must — a manifest receiver that overruns Android's broadcast window is
  ANR'd mid-write. But on Android 12 and later `startForegroundService()` is refused unless the app
  holds a foreground-start allowance, the call throws, and an exception escaping `onReceive` takes
  the whole process down. Every release since `6.2.1+062` carried this.
- **It could only fail when unobserved, which is why it lasted a month.** The allowance is granted by
  recent interaction. Open the app and run an export by hand and it works, every time. Leave it alone
  and let the 保存復元 batch call it — or restore onto a wiped phone, the case the contract exists
  for — and it dies. Testing it the obvious way is what hid it.
- **Now it answers instead of dying — but be clear what that buys.** The start is still refused; what
  changed is that the app reports `ERROR:startForegroundService() not allowed…` in about a tenth of a
  second instead of crashing and leaving the caller to wait out a timeout on an export that never
  began. Diagnosable rather than fixed: 自由作業盤 prints that line straight onto the failed row, so
  the reason is visible instead of being a silence. Catching without replying would have been the
  worse half of the fix, since a timeout is indistinguishable from an app that never implemented the
  contract at all.
- **Three places could be refused, not one.** The receiver's service start, and *both* services' own
  `startForeground()` — the export service and the data door's. A refusal in either service is worse
  than in the receiver: the data door has already answered `OK:<job id>`, so dying quietly there
  leaves the caller waiting on a job that no longer exists **and** holds open the file it lent us.
  That path now finishes the job, closes the descriptor and reports the refusal before stopping.
- **The order inside those services is load-bearing.** The notification must be posted before any
  early return, or the system kills the app for not starting in time — and the reply extras must be
  read before the notification, or a refusal has nothing to answer with. Both hold only in this
  order: read the extras, post the notification under a guard, then take the early returns. Reading
  extras returns from nothing, so it endangers neither rule.

`6.2.2+006` was an intermediate build, delivered but never released: it guarded the receiver alone.

---

## 白い熊 天気 6.2.2+005 — 2026-09-04

Built on upstream **v6.2.2**. The sister-app automation contract moves to **v2**: the app can now be
backed up *with its data* and restored onto a wiped phone, and the gate in front of that is an
identity check rather than a pasted secret.

- **App data now survives a clean phone.** A new `ContentProvider` at `shiroikuma.tenki.automation`
  answers `describe`, `export`, `import` and `cancel`, and moves the archive through a
  **file descriptor the caller opened** rather than a path. That is what lets 白い熊 応用管理 put
  this app's backup *inside* its own encrypted, checksummed archive instead of dropping a file beside
  it — a file it did not write is one it cannot encrypt or verify, and one it would rename out from
  under us while committing. Restoring the app is then: install the APK, stream the data back.
- **`import` exists only on that door, and nowhere else.** An import overwrites locations, sources
  and the API keys typed into them. The broadcast receiver next to it is exported with no permission,
  so an import action there would let any app on the phone wipe this one.
- **The caller is identified three ways, because two are not enough.** An **exact** package name —
  never a prefix, since package names are not a namespace anyone owns and any sideloaded app may call
  itself `shiroikuma.evil`; the uid **the kernel reports**, not the one the caller declares; and a
  **pinned signing certificate**, which is the only one of the three that still means anything on a
  freshly wiped phone, where a package that is not installed yet is a name free for the taking.
- **The automation switch now ships on, and the token became optional.** A pasted 48-character secret
  cannot survive a wipe, and the case this contract now exists to serve is a phone where nothing has
  been configured yet. 「Use authorization token?」 is a new row, off by default, for closing the app
  off deliberately; the token row is hidden unless it is on, so a secret is never left sitting under a
  switch that ignores it. **A token sent to the app while it is not asking for one is ignored, never
  refused** — tokens outlive the settings they were pasted for, and refusing them would turn one
  switch into half a batch mysteriously failing.
- **A restore now reaches disk before it reports success.** Both restore paths wrote through
  `apply()`, which queues the write; 応用管理 force-stops the app the instant an import reports
  success, deliberately, because a live process writes its cached preferences back out at shutdown and
  would silently undo the restore. That force-stop is a `SIGKILL`, so a queued write was simply lost
  and the app came back with some files restored and some not. Both paths now commit synchronously.
  The live setters are untouched and stay asynchronous — they run while you drag a slider.
- **Hardening, not a fix: the reply path no longer depends on an unrelated line.** On Android 11+ a
  reply broadcast's `setPackage` is filtered out unless the target is declared visible, and our
  `<queries>` block named neither automation caller. The replies *were* arriving — an inherited
  icon-pack query for a bare `android.intent.action.MAIN` makes every app with a launcher activity
  visible, and the watch-face forecast added in `6.2.2+002` was measured against what came back — so
  nothing was broken. But it was resting on a line that exists to find icon packs, which anyone
  tidying that block would have removed without suspecting what else went with it. Both callers are
  now named explicitly.

---

## 白い熊 天気 6.2.2+004 — 2026-09-03

Built on upstream **v6.2.2**. One fix, in the step that turns coordinates into a place name.

- **“1 updates failed” was the current position losing its whole refresh to a name lookup.** The
  notification that had been arriving regularly said one location had failed; the log behind it named
  現在地, the reverse-geocoding step, and Nominatim answering “server unavailable”. The cause was
  volume rather than Nominatim: the address was looked up again on **any** difference between the
  stored coordinates and the last known ones, so a single metre of GPS drift was enough to blank the
  stored address and send a request to the public OpenStreetMap instance — about **sixteen a day** at
  the default 1:30 refresh rate, on days the phone never left the flat. That instance is rate-limited
  to one request a second and answers 5xx under exactly that kind of load.
- **And a failed lookup cost more than the name.** The offline Natural Earth fallback carries country
  polygons and nothing else, and it deliberately keeps the “needs geocoding” flag set so the real
  lookup is retried later — which is also the flag the background job checks before fetching weather.
  So a lookup that blipped skipped the **forecast** for that location for the whole cycle, and left a
  bare country name standing where the city and district belong until the next success.
- **The address is now looked up again only when the position really moved** — more than a kilometre,
  or when the location has never been geocoded at all and so has no country code yet. Below that
  threshold the new coordinates are still taken, so the forecast is fetched where you actually are;
  only the address is kept. The app already treated anything under 5 km as the same place for
  forecast caching, so a kilometre is the conservative end of a line it had already drawn.
- **A retry that was already owed is still owed.** The pending-geocoding flag is carried through
  untouched on the short-move path, so a lookup left outstanding by an earlier failure is not
  silently cleared — it happens on the next cycle, as before.

The visible result is a negative one: on days you stay in one place, the failure notification should
stop appearing. When it does appear now, something genuinely went wrong on a move — and it is worth
reading.

## 白い熊 天気 6.2.2+003 — 2026-08-25

Built on upstream **v6.2.2**. Everything here is the watch-face feed growing from a single reading
into a real forecast.

- **The band was being told the same temperature twenty-four times.** The HUAWEI Band 11 Pro treats
  the current-weather push and the forecast as **one record**: if the forecast is invalid it silently
  discards the push as well, so the temperature, the place and the humidity never reach the screen
  either. And it refuses anything below **exactly 24 hourly entries and 8 daily** ones. 白い熊
  自由作業盤 had been meeting that count by repeating the one temperature this app gave it across every
  slot, which drew 21° for each of twenty-four hours and 21°/13° for each of eight days — a flat line
  is a lie with a chart around it. `QUERY_WEATHER` now answers with the series themselves.
- **24 hours and up to 15 days, and every element is a figure we actually hold.** The hourly arrays
  run from the hour now in progress; the daily ones start today. **A slot we do not hold arrives as an
  empty element** — never a repeat, never an interpolation — so a source that reports three-hourly
  comes back honestly sparse rather than quietly stretched into an hourly line it never claimed. All
  the arrays in a group are one length, so position `i` means the same hour, or the same day, in each
  of them.
- **The hours take their alignment from the data, not from our clock.** A half-hour timezone (India,
  Nepal) puts its forecast hours on the half hour, and flooring the current time to a whole UTC hour
  would miss every slot by thirty minutes. The first hour's own offset is what the grid is built on,
  and `hourly_start_epoch` states where slot zero sits so nothing has to be guessed at the other end.
- **A field the chosen source lacks is borrowed from the next source that has it.** This app holds
  several forecast sources per location, so an empty answer has to mean that *none* of them carries
  the field — not merely that the first one asked did not. The borrow walks the sources in the order
  白い熊 arranged them and is **per field, not per query**: a source that knows the temperature but not
  the UV index no longer costs us the UV index.
- **A borrowed series is re-indexed, never pasted in.** A whole array comes from one source or none of
  it — mixing two forecasts inside one series would put a different one at each position, which is the
  flat line's lie in another costume — and it is matched onto the existing hours and days by
  timestamp, so a source whose hours sit on a different offset lands on the right ones instead of
  shifting the whole series. Where it has nothing near a slot, that slot stays empty.
- **The reply says when a figure was borrowed.** Ten `<key>_source` extras name the provider a field
  actually came from, and stay blank whenever the chosen source supplied it. This knowingly crosses
  the coherence rule that `uv` and `wind_speed` share the reading `temperature` came from — a borrowed
  UV is by definition not that reading — which is exactly why the origin is stated rather than hidden.
- **Conditions stop at what we can genuinely tell apart.** The band understands sixteen words;
  upstream's weather codes are coarser. `heavy_rain` and `heavy_snow` are sent, decided by the app's
  own precipitation thresholds, and both thunder codes map to `thunderstorm`. `mostly_clear`,
  `overcast` and `drizzle` are **deliberately never sent**: nothing we hold distinguishes them from
  `clear`, `cloudy` and `rain`, and inventing a threshold would be the guess this contract exists to
  refuse. An unknown code sends an empty element so the band can fall back.
- **New single figures beside the series** — `uv` and `uv_max` (today's peak, stated by the daily entry
  where the source states one and otherwise the highest of today's hours), and `wind_speed` in km/h,
  converted from the metres per second the app stores.
- **`place_short`, because the band's line is short.** `プラハ, Jiráskova čtvrť` arrived on the wrist
  with its head bitten off. The short label is the custom name where 白い熊 kept it under a dozen
  characters and otherwise the bare city — the shortest true name of the place. `place` is untouched
  and the short one rides beside it.
- **`daily_start_epoch` and `utc_offset_seconds`, because the band recomputes the day's high** from
  the maximum of the hourly array rather than trusting the figure it is handed. Our twenty-four hours
  straddle two calendar days, so it needs to know where the boundary falls before taking that maximum.
  The day epoch is also the daily counterpart of `hourly_start_epoch`: the alignment can be checked
  rather than trusted.
- **Every existing key keeps its name and its meaning.** `temperature` is still one decimal,
  `temperature_kind` still says `observed` or `hourly`, and the tasks already built on them are
  untouched.

## 白い熊 天気 6.2.2+001 — 2026-08-24

Built on upstream **v6.2.2** — the first build on the new base, so what is listed here is what
upstream's release brings plus what the rebase cost us.

- **Rebased the whole fork onto Breezy Weather v6.2.2.** All 33 of our commits replay onto upstream's
  new release tag, and the build tail restarts at `+001`, so the number again reads as "our first
  build on this base". Nothing of ours was dropped to make the rebase easier: where upstream had
  restructured a file we patch, our change was ported to the new shape instead.
- **Upstream's hourly "feels like" tab now draws precipitation probability**, and it does so on top of
  our own rewrite of that chart rather than beside it — the tab still starts in the past, still
  refits its temperature scale to the hours actually on screen, and now carries their probability
  bars while doing it.
- **Upstream's animated sun turns dark in explicit dark mode.** It was drawn white regardless, which
  is why it looked wrong on a black sky. Our header paints its own ground, so this is upstream
  agreeing with a decision we had already made.
- **Three source fixes come with the base**: BMKG stops erroring on refresh (it now takes a second
  credential, a public token, beside its API key), the UK Met Office no longer shifts the day
  sequence for locations outside UTC, and NCEI's parsing error is gone.
- **Four translations had to be re-de-branded.** Kannada arrives new, and Danish, Portuguese and
  Vietnamese gained or reworded the content-provider permission strings — all four came back naming
  upstream's app, and all four now read 白い熊 天気. Where upstream had improved a translation we had
  only re-branded, their better wording was taken and the brand re-applied to it, rather than keeping
  our older text. The Hebrew store description is the same story in reverse: upstream finally
  translated the source list we had been carrying in English, so theirs is now used, with ČHMÚ put
  back into it.
- **The toolchain moved under us and is pinned to what upstream ships**: Gradle 9.7.1, Android Gradle
  Plugin 9.3.1, Kotlin 2.4.10, Compose Material 3 alpha25. Our black-yellow dialog and button
  wrappers, which sit directly on those Material 3 signatures, build and run against the new set.
- Verified rather than assumed after the rebase: the palette override still beats Android 12's
  Material You in the built APK (`md_theme_primary` reads our yellow with no system-colour variant),
  and this changelog still merges as a pure insertion above upstream's own history.

## 白い熊 天気 6.2.1+062 — 2026-08-23

Built on upstream **v6.2.1**.

- **白い熊's watch face is fed from this app instead of by hand.** The HUAWEI Band 11 Pro fetches
  nothing of its own — it draws whatever the phone last pushed to it — so its temperature was a
  number typed into a 白い熊 自由作業盤 task, and the face went stale whenever it was forgotten. Three
  new token-gated actions join the 保存復元 export on the same exported receiver, behind the same
  switch and the same token: `LIST_LOCATIONS` answers the saved locations, `LIST_PROVIDERS` answers
  that location's forecast sources so 白い熊 picks which one reaches the wrist, and `QUERY_WEATHER`
  answers one location-and-source's figures. The point of asking this app rather than letting
  自由作業盤 call a weather service itself is that nothing new sees 白い熊's coordinates: we already
  fetch weather, and we already hold the location.
- **Cache only, deliberately.** Every answer comes out of the database exactly as it was last stored
  — no network, no geocoding, no API quota — because a watch face updates constantly and has to keep
  working with the phone offline. Staleness is reported rather than repaired: each reply carries
  `age_minutes` and a `stale` flag that is the app's own judgement, the cache being older than the
  configured refresh interval.
- **A location is addressed as a location, not as a point on the globe.** Weather here is cached per
  saved location, so a bare latitude and longitude would mean either matching them back to one or
  fetching for somewhere that was never saved — which needs reverse geocoding plus the per-location
  source parameters that only exist once a location is properly added (NWS needs its grid ids,
  AccuWeather its city id), and would spend API quota on every single band update. Coordinates are
  still accepted, but only as a fallback that snaps to a saved location within 25 km and otherwise
  fails rather than quietly going out to the network.
- **The reply says which KIND of number it is holding, because the two are not the same.** An
  alternate forecast source caches daily and hourly arrays and no current conditions, so only a
  location's own forecast source can produce an observation — and not even that always, since plenty
  of sources report no current conditions at all and fall back to their own forecast hour like any
  alternate. `temperature_kind` therefore reads `observed` or `hourly` on every answer, and is never
  to be inferred from whether the chosen source happens to be the primary. Today's high and low come
  from the chosen source's own daily entry either way, so those are genuinely per-source in both
  cases.
- **A figure we do not have arrives empty, never as a zero**, since the band draws a real 0 °C if it
  is handed one and a wrong temperature on the wrist is worse than a blank. That rule governs a
  missing field inside a real reading; a reading that does not exist at all is an error instead, so
  asking for a source this location holds nothing from says so rather than returning a row of blanks
  for the caller to interpret.
- **`observed_at` means different things for the two kinds, and says so.** For an observation it is
  when the app last fetched current conditions; for a forecast hour it is that hour itself, which
  sits up to an hour in the *future* and is not a measurement time at all — so freshness is read from
  `age_minutes` and `stale`, never by subtracting it from now.
- **A refresh-before-answering flag is refused rather than half-served.** Going out to a source needs
  the foreground-service path the export already uses, because a network fetch inside a broadcast
  window is precisely the ANR that shaped the 保存復元 contract; `refresh=true` answers an explicit
  error, so nothing can quietly believe it forced a fetch.
- The reads are answered off the main thread under a timeout that keeps them inside the broadcast
  window, and the reply now carries its figures as named string extras beside the existing
  `OK:`/`ERROR:` status line that the export already used.
- The automation switch is relabelled from **Automation export** to just **Automation**, since it now
  gates reads as well as the export, and its note says so. It still defaults to off, and the token
  still lives outside every backup category.

## 白い熊 天気 6.2.1+060 — 2026-08-19

Built on upstream **v6.2.1**.

- **The Meteomap no longer shows a forecast ČHMÚ has already withdrawn.** Every frame was cached for
  a week, on the reasoning that a frame's URL names the minute it depicts and so can never change.
  That holds for a minute already gone; it does not hold for one still ahead. ČHMÚ rewrites those in
  place under the same URL — the +40 min nowcast frame `202608190530` came back with different bytes
  four minutes apart, then held, which is exactly the 180 s republish the radar declares. So the
  radar's nowcast tail froze at whatever it said when the map was opened, and the ALADIN forecast
  maps, whose timeline carries 48 of its 73 frames over from one day to the next, could show a
  superseded model run for up to a week. The week-long stamp now applies only to frames whose minute
  has passed.
- **The frames held in memory obey the same rule**, which is the half that actually mattered: that
  cache sits in front of the HTTP one and returned a decoded frame unconditionally, so no amount of
  care over `Cache-Control` would ever have been reached, and a map left open showed the run it
  opened on for as long as the process lived. A frame now carries when it stops standing for what
  ČHMÚ says — never, once its minute is behind us; otherwise the product's own refresh interval,
  180 s on the radar and an hour on the forecast products, which declare none and ride an hourly
  ALADIN timeline. It settles itself: a frame fetched while still a forecast expires, is fetched once
  more after its minute passes, and only then is kept for good.
- Re-opening the map still costs only the frames published since — the radar's 74 observed frames and
  every forecast hour already behind us come off the disk, as before. What is paid for is the six
  nowcast frames, about 126 KB, refreshed every three minutes while the radar is actually on screen.
- **Opening the app no longer waits for a refresh that the background job had already done.** A
  location was valid for exactly the background refresh interval, while the job that refreshes it is
  scheduled exactly one interval on — so the data fell out of validity at the very moment the job
  came due, and every minute the job ran late (under Doze, and worse under a vendor skin, most of
  them are) was a minute in which opening the app found nothing valid and refreshed in the foreground
  while you watched. Validity now carries a margin over the interval: half of it, capped at half an
  hour. At the default 1 hr 30 min setting the job has thirty minutes of slack before anyone waits,
  and at 1 hr the window is 1 hr 30 min. With background updates switched off there is no job to wait
  for and nothing to cover, so that case keeps its plain hour and a half.
- The refresh rate itself is unchanged, and stays at **1 hr 30 min** by default
  (Settings → Background updates → Refresh rate). Shortening it would have made the wait *more*
  likely rather than less, since validity was tied to it: a shorter interval shrinks the window by
  the same amount it shortens the wait between runs.

## 白い熊 天気 6.2.1+059 — 2026-08-16

Built on upstream **v6.2.1**.

- **The daily graph's "now" rule is placed by when the day actually peaks, not by the clock.** +057
  read a column as a plain 06:00-to-06:00 span, which lands noon on the day's knot and midnight on
  the night's — the centres of the two halves a daily forecast is made of. But a knot is its half's
  *extreme*, not its middle, and a summer maximum falls near the end of the 06:00–17:59 window rather
  than in the middle of it: on the 16th ČHMÚ had Prague topping out at 30° at 17:00, five hours past
  that span's noon, so at 13:50 the rule stood to the *right* of the peak and said the day's heat was
  already spent — while the hourly card on the same screen still had it four hours ahead.
- **The anchors now come off the forecast itself.** The day knot is placed on the hour the day half
  actually tops out and the night knot on the hour the night half bottoms out, both read from the
  source's own hourly temperatures over the windows those halves are defined by; the moment is
  interpolated between them, and out on the limbs between the neighbouring columns' knots, since the
  rise into a morning begins in the column before it. A flat afternoon anchors on the middle of its
  plateau — 30° at 17:00 and again at 18:00 is a peak at 17:30, not at 17:00.
- Where a source gives no hours, the sun places the knots instead: three-quarters of the way from
  sunrise to sunset for the high, since the ground goes on gaining heat well past solar noon, and the
  following sunrise for the low, since it goes on losing it until the sun is back. Failing even that,
  mid-afternoon and the small hours.
- Each stacked source anchors on its **own** hours, so every pane's rule crosses that pane's trace at
  the temperature that source has happening now; two sources an hour apart on when the peak comes get
  their rules an hour apart too, which is that disagreement, drawn.
- The small hours land differently as a result: +057 put them near the right-hand edge of
  *yesterday's* column, and with real anchors they sit around the middle of it, falling from
  yesterday's peak towards a low that is at dawn rather than at midnight. A column still takes its
  width from the next column's own midnight, so a day the clocks change on stays 23 or 25 hours wide.

---

## 白い熊 天気 6.2.1+057 — 2026-08-16

Built on upstream **v6.2.1**.

- **The daily graph marks now.** The hourly card has carried a dashed rule at the current moment ever
  since the trend charts were redrawn as meteograms; the daily card had nothing, so a trace running
  continuously across the week never said how far along today's rise or tonight's fall the week had
  already got. The daily columns now carry the same rule — same width, same dash, same strength —
  drawn through the plotting area and over the fill rather than under it, on every daily tab and on
  every stacked source at once.
- **It is placed on the axis the trace itself implies, not on the calendar's.** A day's column runs
  06:00 to 06:00, because that is what its two knots mean: a daily forecast's day half is 06:00–17:59
  and its night half 18:00–05:59 of the morning after, so their centres — noon and midnight — are
  exactly the quarter and three-quarter points the trace peaks and troughs at. Measuring the calendar
  day instead would put noon halfway down the fall, when noon is the top of the rise, and the rule
  would cross the curve at a temperature that is not happening. The visible consequence is
  deliberate: between midnight and 06:00 the rule sits near the right-hand edge of *yesterday's*
  column. That is where the trace is — the night we are in is the one that column falls through — so
  the rule still meets the curve at now.
- A column takes its width from the next column's own midnight rather than from a fixed twenty-four
  hours, so a day the clocks change on is 23 or 25 hours wide and the rule stays in step with it; and
  the rule is held half a stroke clear of both edges, since 06:00 lands on a column boundary every
  morning and a line drawn exactly there would be clipped down its middle.

---

## 白い熊 天気 6.2.1+056 — 2026-08-16

Built on upstream **v6.2.1**.

- **The stacked forecast charts stand on one column axis.** A source added today has no history, so
  its first column was the current hour while the source above it opened three hours earlier — the
  same x meant a different hour on each chart, which is the one thing a stack of them exists to
  avoid. Each card now takes the union of every selected source's hours, or of their local days, and
  hands a source the columns it does not reach as blanks: the hour label and the banding are there,
  the curve and the icon are not, so missing history reads as missing rather than as a chart that
  starts somewhere else. Only the range OUTSIDE a source's own hours is filled — MET Norway drops to
  six-hourly past its second day, and forcing its interior onto a neighbour's hourly grid would break
  its curve into dots. A blank column opens nothing when tapped, and the day handed to the details
  screen has the blanks in front of it subtracted again.
- **A swipe on one of a card's charts carries the others with it.** One shared axis lasts exactly
  until a chart is scrolled on its own. A drag, and the fling after it, now travels to the card's
  other charts; a programmatic scroll — the column each chart opens on, the restore-view button —
  does not, so opening a card no longer drags its neighbours along. **Scroll stacked graphs
  together** on the theming page turns it off.
- **The columns no longer hang out of the bottom of their own chart.** A column's height was a fixed
  dimension while the chart's height is a setting here, and the two only agreed at the one value the
  setting shipped with. Move the slider and every column stayed the size it always was, hanging out
  of the bottom of a shorter chart where the plotting floor, the coldest hours and their readings
  were drawn below the edge and clipped away — which reads as the curve disappearing at both ends,
  since the ends of a day are its cold end. A column now measures to the height of the chart hosting
  it, which is also what makes the two graph-height sliders do anything at all for the first time.
- **The temperature scale is fitted to the columns on the screen.** It was worked out once, when the
  card was built, from a window derived from the settings — right until the first pinch or the first
  swipe, after which the hours brought into view fell outside it and ran off the bottom. Each chart
  now reports which columns it is drawing, from where the columns actually are rather than from the
  layout manager's padded idea of visible, and the scale follows: wherever you scroll or pinch to,
  the warmest thing in view reaches the top of the pane and the coldest sits on the floor. The new
  scale is handed straight to the columns already drawn, so a scroll costs an invalidate instead of
  rebinding every column, text and icons and all.
- **The daily graph is sized by how many days you want across it.** A day column was a fixed width,
  so how much of the week fitted on the screen depended on the screen. **Days across the daily
  graph** on the theming page decides it instead — nine by default — and the column is the card's
  width divided by that. Every daily tab shares the width, so switching tabs still keeps its place.
- **Both graphs are shorter**: the hourly by a third, the daily by a fifth. A shipped default only
  applies to a setting nobody has ever written, so the store lets go of those two once on this
  upgrade; a height set deliberately before it is back to the new default, and anything set from here
  on stays.
- **A day a source publishes with only one of its halves is filled in rather than run flat.** ČHMÚ's
  national outlook files a night's minimum under the day it *precedes*, so its last day arrives with
  a maximum and no minimum — and a trace with nowhere to fall held the peak level to the end of the
  week, which read as an afternoon that never cooled off. The missing half now takes the day-to-night
  swing of the nearest days that have both, preferring the ones before it, so the curve comes down
  the way that source's own week comes down. It is drawn faded and carries no reading: the shape is
  ours, the figures stay theirs.
- **The daily trace ends at the night instead of running level to the column's edge.** With no day
  after the last one there is nothing for the fall to reach, and carrying the night's value across
  the remaining quarter of the column drew a fall that stopped falling.
- **A reading beside a column a source does not have no longer flies to the top of the chart.** A
  missing knot was treated as the very top of the view when the reading was placed, rather than as
  this column's own value, which is how the fill has always treated it.

---

## 白い熊 天気 6.2.1+050 — 2026-08-15

Built on upstream **v6.2.1**.

- **Every daily chart opens on today.** Only the longest one did. A list never scrolls past the end
  of its own content, so a source carrying few enough days to fit on the screen had nothing to scroll
  and opened on the day of history sitting in front of today, while Open-Meteo's sixteen days had
  room to spare and landed where it was told. Each chart now reserves as much empty room after its
  last column as the columns from today on leave unused, which is what gives the scroll somewhere to
  go — and it lands by putting today at the left edge outright rather than asking for it to be
  brought on screen, which leaves a column that is already visible exactly where it stands, as today
  on a short chart always is. The past stays one swipe to the left, and the hourly card lands the
  same way.
- **Restoring the default view no longer widens one chart and leaves its neighbours narrow.** The
  zoom is one stored level for the whole card, so the first chart to put it back found it already at
  the default — and every chart after it re-measured nothing, keeping the columns it was last drawn
  with beside one that had just widened. A pinch parted them the same way, re-measuring only the
  chart under the fingers. Both now re-measure every chart on the card.

---

## 白い熊 天気 6.2.1+048 — 2026-08-15

Built on upstream **v6.2.1**.

- **The Meteomap is no longer stuck an hour behind.** Frame URLs name the minute they depict and can
  never change, so they are cached for a week — but the same rewrite was landing on the *manifest*,
  which is the index of which frames exist and the one thing that does change (ČHMÚ marks it
  `max-age=60`). Once fetched, the radar froze at that hour for a week, across app updates, since
  the cache lives in `cacheDir`. The manifest is now exempt, and read straight off the network so a
  cache still holding the week-long entry is stepped over rather than waited out.
- **The map keeps up while you watch it.** The manifest is re-read on ČHMÚ's own published interval
  — 180 s for the radar — but only while the screen is in front. The playhead holds its frame by
  name rather than by number, so a newly published frame does not shuffle the map a step backwards;
  sitting on "now" follows the new now.
- **The timeline's hour labels sit on the hour.** They were placed every `frames/10` — forty minutes
  apart on the five-minute radar — and printed only the hour, so the axis read `06 06 07 08 08 09 10
  10 11`, naming one hour twice, missing another, and lining up with none of the rules above them.
- If a manifest cannot be fetched at all, the last one is kept rather than blanking the map, as the
  playback already does with a frame.

---

## 白い熊 天気 6.2.1+047 — 2026-08-15

Built on upstream **v6.2.1**.

- **The third countries' borders are the accent yellow now, at 4 dp** rather than a thin navy. The
  navy read as one more river on the device; the accent is the one colour on the map that is never
  weather and never water, so the frontiers stop competing with the Vltava.
- **They are drawn over the water, not under it.** At this weight a river crossing a boundary was
  notching it in blue.
- Round caps and joins on those runs — the geometry is coarse, and a miter joint spikes out of every
  sharp vertex.

---

## 白い熊 天気 6.2.1+046 — 2026-08-15

Built on upstream **v6.2.1**.

- **The third countries' borders are drawn only where they meet each other**, in a dark navy at
  2.7 dp. Their frontiers with Czechia are no longer in the data at all: that line is already drawn
  in the accent, and painting it twice only thickened it and put a halo round the country.
- **Those runs now reach the Czech border.** Cutting the coincident stretch left each one ending a
  few kilometres short. Both thresholds are measured rather than guessed — ends cut by the frontier
  sit 0.07–0.19° from it, ends cut by the edge of the map at 0.89° and beyond — so a cut end is
  pulled onto the frontier and an edge end is left alone.
- **The ground no longer spills off the map.** It is cut a little wider than the frame so its lines
  run off the edge rather than stopping short, but nothing clipped it back, so the rivers and
  borders were drawing over the tab row and across the timeline.

---

## 白い熊 天気 6.2.1+045 — 2026-08-15

Built on upstream **v6.2.1**.

- **The city reading and name are bigger, and both are sliders** on the 白い熊 天気 UI page —
  21 dp and 13 dp by default, up from 15 and 9.
- **The neighbouring borders are cased grey-black-grey**: three strokes of falling width leaving a
  dark band between two pale edges, the way an atlas draws an administrative boundary. In the accent
  they read as more of Czechia; in grey and black they read as a line somebody agreed on rather than
  as something the weather is doing.

---

## 白い熊 天気 6.2.1+044 — 2026-08-15

Built on upstream **v6.2.1**.

- **Each city label sits on its own dark plate.** Outlining alone was not enough — the numerals land
  on whatever the field is doing beneath them, and yellow on a yellow-orange heatwave stays hard to
  read however thickly it is outlined. Same trick the trend charts' readings already use.
- **The neighbouring borders are marked properly**: 1.5 dp at 92% rather than a 0.8 dp hairline at
  60%. They were being drawn all along — the data parses, the layer renders — but at that weight
  against a dimmed field they amounted to nothing, which is the same as not drawing them.

---

## 白い熊 天気 6.2.1+043 — 2026-08-15

Built on upstream **v6.2.1**.

- **Temperature labels at twelve towns** on the forecast map — Praha, Brno, Ostrava, Plzeň, Liberec,
  Olomouc, České Budějovice, Hradec Králové, Ústí nad Labem, Jihlava, Karlovy Vary and Zlín, chosen
  for even coverage rather than for population. They change as the playback runs.

  **The reading costs no request**: it is decoded out of the frame already on screen, at the pixel
  the town projects onto, by the same colour-to-value machinery that repaints the map. Checked
  against ČHMÚ's own point forecast for the same hour, all twelve agreed within half a degree.
  The sampling happens *before* the repaint, since our own ramp cannot be inverted.
- **Every label switches on and off** on the 白い熊 天気 UI page. The setting stores the ones turned
  **off**, so a town added in a later build appears without anybody having to enable it.
- **The neighbouring borders can actually be seen.** They have been drawn since +041, but in the
  accent at 30% alpha — invisible over a bright field. Now 60%.

---

## 白い熊 天気 6.2.1+042 — 2026-08-15

Built on upstream **v6.2.1**.

- **A long press on either of the weather screen's toolbar buttons** — the locations icon at the
  left, the overflow at the right — opens the 白い熊 天気 UI page, matching the settings cog on the
  locations screen. `Toolbar` builds both buttons itself and hands out no reference to them, so they
  are found among its children; the overflow does not exist until a menu item is visible, so the
  binding is repeated whenever that changes.

---

## 白い熊 天気 6.2.1+041 — 2026-08-15

Built on upstream **v6.2.1**. The Meteomap gets its bearings.

- **The map is no longer floating in a void.** Neighbouring countries are outlined faintly, and the
  rivers and lakes are picked out in blue — cut from **Natural Earth**, which is public domain, by
  `tools/chmi/build_meteomap_basemap.py` into a 37 KB bundled file. Still no tiles fetched from
  anyone.
- **Prague stands out**: filled and outlined brightest of everything on the map.
- **The national border is drawn apart from the districts** — traced from the union of the same ORP
  polygons — so the country reads as one shape with its internal detail kept quiet, instead of 206
  rings at one weight making a thicket.
- **The emblem is twice the size**, at 152 dp.
- **A clock over the map's top corner**, big, in the accent and outlined in black so it survives
  whatever the field is doing underneath. 24-hour by default, switchable on the 白い熊 天気 UI page.
- **A strip under the map**, in place of the plain slider: the location's own hourly forecast for
  that layer, filled column by column in the **layer's own colours** — a miniature of the field
  above. Day boundaries and hour marks are ruled through the chart **and** the track together, so a
  bump in the curve ties to a place on the slider and you can see at a glance which hour the
  temperature climbs or the rain arrives. Rain and radar plot blue.
- **Forecast is now the first tab**, and the radar is **1 Hour Radar** — it opens on the present and
  plays the nowcast hour first, only then looping round into the six hours of history behind it.

---

## 白い熊 天気 6.2.1+040 — 2026-08-15

Built on upstream **v6.2.1**. The app gets a map.

### Meteomap

An emblem **beside the temperature** on the weather screen — only for Czech locations, the maps
being ČHMÚ's — opens a full-screen animated map with two tabs.

- **Radar**: observed reflectivity at 5-minute steps, six hours back, with ČHMÚ's own **one-hour
  nowcast** running on past the present.
- **Forecast**: ALADIN hour by hour for three days — temperature, rain, snow, cloud cover, wind,
  humidity and sunshine, each its own layer.
- Time slider, play/pause, loop toggle and five speeds; pinch to zoom and drag to pan.

**The fields are repainted in our colours, and exactly.** ČHMÚ publishes the scale it painted each
field with, printed ticks included, so a pixel's colour is turned back into the reading it stands
for and then coloured again from the app's own palette. Temperature uses the very stops the hourly
meteogram uses — a colour on the map and a colour on the chart mean the same degree. Rain, snow and
radar are blue.

**The basemap is ours.** Czechia is drawn from the 206 ORP district boundaries the app already
carries for alert geocoding, so **no map tiles are fetched from anyone** and the country comes out in
the house black and yellow without asking. Weather beyond the border is drawn as well, only dimmed:
a shower crossing from Saxony matters long before it arrives, so clipping it away would hide the
thing worth watching.

The emblem is generated by `tools/chmi/emit_meteomap_icon.py` from those same boundaries — Czechia
in line-art with the sun over Bohemia and a storm over Moravia — so the icon and the map are the
same geometry rather than a hand copy of it. Both motifs are fit-checked against the path data that
actually ships: each is rasterised and shrunk until no pixel of it lands outside the border.

Data © ČHMÚ, CC BY 4.0. `docs/RADAR.md` said the app would never have a radar; for Czechia it now
does, and the page says so.

---

## 白い熊 天気 6.2.1+038 — 2026-08-15

Built on upstream **v6.2.1**.

- **A restore-default-view button at the top right of both trend cards.** It puts the columns back
  to the width the settings ask for and the chart back to the hour or the day it opens on — the
  pinch zoom and the scroll, nothing else. **It fetches nothing**, and it leaves the selected tab
  where you put it, that being a deliberate choice rather than part of the view.
- Its icon is four corner brackets rather than a circular arrow: in a weather app a circular arrow
  reads as "fetch the forecast again", which is precisely what this does not do.

---

## 白い熊 天気 6.2.1+037 — 2026-08-15

Built on upstream **v6.2.1**. Readings no longer run off the top of the chart, and both trend cards
pinch.

- **A reading can no longer be cut off at the top.** Two things were doing it. An hour hotter than
  the opening window's range was clamped to the very top of the drawable rather than to the top of
  the plotting area, leaving its numerals no room at all and slicing them against the edge; the
  clamp now stops at the margin that is reserved for exactly that reading. And the fallback that
  tucks a reading under the top edge measured the font's declared ascent, which a face whose digits
  overshoot their own metrics would exceed — it now measures the glyphs actually being drawn.
- **The degree readings are a quarter smaller** on both cards, which also buys back the headroom.
- **Both trend cards pinch-zoom.** Spreading two fingers widens the columns and fits fewer hours or
  days on the screen; pinching them together fits more. The columns are re-measured rather than the
  canvas scaled, so the labels, icons and readings keep their own size instead of blowing up with
  the chart. The hourly card refits its temperature scale to whatever the zoom now shows.
- The zoom is **remembered**, separately for the hourly and the daily card — a zoom held only by the
  chart would be lost the moment the card scrolled off the screen and came back.

---

## 白い熊 天気 6.2.1+036 — 2026-08-15

Built on upstream **v6.2.1**. The trend charts gain a past, and the hourly and daily cards stop
having to agree about their sources.

### Scroll back into what already happened

- **A month of history is kept**, where before a refresh carried forward only what was stored back
  to yesterday 00:00. Both trend cards can now be scrolled left through what the weather actually
  did. This accumulates from this build onwards — it cannot recover days that were never fetched.
- **The hourly card opens three hours back and scrolls both ways.** It plots the whole stored
  series rather than a clipped window; the configured hours of history now decide only where the
  card *lands*. The daily card already opened on today and simply has more behind it now.
- **Every hourly tab is a meteogram now.** Precipitation, wind, humidity, pressure, UV, cloud
  cover, visibility, feels-like and air quality were all still drawing upstream's "now to +24 h"
  with no history at all, while only temperature had been rebuilt. They now share one series and
  one column width, so switching tabs keeps your place instead of jumping to another hour.
- **The hourly graph opens on 3 + 20 hours** rather than 3 + 9.

### Hourly and daily pick their own forecast sources

- **"Weather sources" now has an Hourly forecast row and a Daily forecast row**, each with its own
  multi-select and its own drag order. A source can be in one and not the other — which is the
  point, since a source that is excellent hour by hour is not always the one you want deciding the
  week. ČHMÚ is exactly that case: local for three days, national beyond them.
- The **first hourly source stays the location's identity**, as before, so the duplicate-location
  check and the widgets are unaffected. The daily list carries no such obligation and may leave the
  identity source out entirely.
- A location that predates the split draws the same sources on both cards, and every source either
  list asks for is fetched once.

---

## 白い熊 天気 6.2.1+035 — 2026-08-15

Built on upstream **v6.2.1**. ČHMÚ becomes a forecast source.

### ČHMÚ forecasts

- **Hourly, three days, for your exact coordinates.** ALADIN hour by hour — temperature,
  precipitation in millimetres, snow, wind with gusts and direction, pressure, cloud cover and
  humidity — read from the API behind ČHMÚ's own web pages rather than from the nearest listed town.
  Anywhere in Czechia works; there is no table of municipalities to be on.
- **The hours already behind you are measured, not modelled.** The left half of the hourly meteogram
  is rebuilt from the ten-minute stream of the nearest station — the same one the current observation
  comes from — folded into whole hours: temperature, humidity, rain, wind and sunshine. The hour
  still running is left to the model, since averaging the few readings that have arrived would read
  as a dip. Pressure stays the model's, because the station reports its own rather than one reduced
  to sea level.
- **Daily: three local days, then the national outlook.** The near days are built from this
  location's own hourly series, so they carry its rain. Past that the tab is filled with ČHMÚ's
  nine-day outlook, which is **one forecast for the whole country** — identical in Prague and on
  Sněžka — and which publishes no precipitation at all. Read the later days as the national picture.
- **Stacks with Open-Meteo's ALADIN.** ČHMÚ now appears in the Forecast multi-select, so it can be
  drawn under the `chmi_aladin_*` models: the same model through a different pipe, and where the two
  disagree it is the post-processing that differs.
- **Weather icons.** ČHMÚ's icon vocabulary is read as the two-digit grammar it is — tens for cloud,
  ones for what is falling, plus a hundred for night — so a code they add later still lands somewhere
  sensible. The wording comes from 白い熊 天気's own shared set, so it reads in the app's language
  rather than in Czech.

There is still no precipitation *probability*: ČHMÚ publishes none for a single location anywhere,
only the amount.

---

## 白い熊 天気 6.2.1+034 — 2026-08-14

Built on upstream **v6.2.1**. Two things: a location can draw **several forecast sources at once**,
and the trend charts are rebuilt as meteograms.

### Several forecast sources per location

- **The Forecast row takes a list.** "Weather sources" → Forecast opens a multi-select panel:
  checkboxes over the usual grouped source list, plus an ordered section with drag handles and a
  remove button. The last remaining source cannot be unchecked. Current, normals and the rest keep
  their single-select rows.
- **The first source stays the location's identity.** It is what `formattedId` is built from, so the
  duplicate-location check, the widgets and the notification are unaffected; dragging a different
  source to the top is what changes it, exactly as picking a different source did before.
- **Every selected source is fetched.** `RefreshHelper` groups the extra sources alongside the
  primary one — a source already used for another feature gains FORECAST and stays a single call —
  and runs each through the same completion the primary gets, including the back-fill that keeps
  today alive late in the day. Air quality and pollen are folded into every source's arrays, so all
  chart tabs work whichever source drew the bars.
- **A source added mid-window fetches immediately.** The cache-validity check is keyed per feature,
  not per source, which would otherwise have made a newly added source wait for the primary's
  forecast cache to expire.
- **Cached per source** — migration 26 rebuilds `dailys` and `hourlys` with the source in their
  unique key, so two sources can hold the same date. Existing rows keep `source = ''` and read back
  as the primary, so the charts draw from cache on the first launch after the upgrade.
- **One chart per source**, stacked in the arranged order inside the existing card: title, subtitle
  and tab row stay single, and one tab selection drives every chart. The source name only appears
  when more than one is selected. The footer credits them all.

### Meteogram trend charts

- **Filled, and coloured by temperature.** The area under the curve is drawn in the colour of the
  temperature at each point, from a single scale now shared with the details screen
  (`TemperatureColorScale`) — cold starts below 16°.
- **No grid, no axis, no "Normal" rules.** Alternating bands delimit hours and days instead, running
  the full height of the column including the labels and icons, with a thicker divider at midnight
  and a dashed marker at now. A few hours of history are knocked back to the left of it.
- **Each source scales to its own data**, not to the monthly normals, which used to stretch every
  axis to 14–26° whatever the forecast was.
- **The hourly window is what fits the screen.** Columns share the host's width, so the opening
  window fills it exactly and the visible peak reaches the top; everything beyond scrolls, riding the
  pane edge with its reading intact rather than being clipped away.
- **Daily is one continuous trace.** The high and low curves are merged: it rises through each day
  and falls through each night, eased so the extremes round over into peaks and troughs.
- **Rain along the foot of both**, at hourly resolution, as narrow bars tiling edge to edge. Sources
  that report no probability — MET Norway, for one — fall back to millimetres with their own ceiling.
  It is drawn under the readings, so a wet night never buries the figures.
- **Readings on plates**, anchored to the curve's extreme across their own width so they never clip
  the line, lifted in lightness so a hot reading stays red and legible on black. Hourly labels are
  two rows, the meridiem under the numeral.
- **Settable** — graph heights, and the hourly window's hours back and ahead, are sliders on the
  白い熊 天気 page.

### Fixes

- The trend charts' polylines are smooth curves rather than straight segments.
- `TenkiWeatherThemeDelegate.getThemeColors` returned the background for indices 1 and 2, which are
  the charts' line colours — every temperature curve was being drawn black on black.
- The hourly card is above the daily one by default.

## 白い熊 天気 6.2.1+013 — 2026-08-10

Built on upstream **v6.2.1**. Adds Czechia's national weather service, which upstream had never
evaluated — `docs/COVERAGE.md` listed the agency and left the status column empty.

### New weather source — ČHMÚ (Czechia)

Český hydrometeorologický ústav, as a **Current**, **Air quality**, **Alert** and **Temperature
normals** source for Czech locations. All of it is open data under CC BY 4.0, keyless, so the source
is free-net and works in both flavors.

- **Warnings** — the SIVS bulletin *and* the separate drought bulletin, both CAP 1.2, filtered to the
  location's ORP district.
  - ČHMÚ packs every warning into one document as its own `<info>`, twice over in Czech and English,
    and emits an explicit "no warning in force" block for every hazard it is *not* warning about.
    Only `Moderate` and above is kept — exactly SIVS levels yellow, orange and red — which drops the
    negatives without matching on Czech prose.
  - The alert id is hashed from the event rather than taken from the CAP identifier, because ČHMÚ
    mints a new identifier every re-issue, which would otherwise make every warning look new on
    every refresh.
  - Each warning carries ČHMÚ's synoptic `situation` paragraph appended to its description.
- **ORP boundaries, bundled and answered offline** — the bulletins geocode by `CISORP` with no
  polygon, so the 206 districts ship as a simplified GeoJSON read once per location, never on a
  refresh.
  - `tools/chmi/build_orp_geojson.py` cuts it from ČÚZK RÚIAN. The land register numbers ORPs
    differently from the statistical office, and it is the statistical office's number ČHMÚ uses, so
    the mapping is derived by Czech alphabetical rank within each kraj — where `ch` is one letter and
    sorts after `h` — and then **proved against ČHMÚ's own bulletin**: the 206 derived codes must
    equal the set ČHMÚ geocodes with, and every spelled-out area must agree with its geocode list.
    The script writes nothing if either check fails.
  - That check caught two irregularities on its first run: Prague is `1100`, not `1101`, and
    Moravskoslezský is prefixed `81` though its NUTS 3 code is CZ080.
  - Simplified to about 80 m, the boundaries place 99.6% of ČHMÚ's own 758 station coordinates in the
    same district as the unsimplified geometry.
- **Current observations** — the nearest station reporting ten-minute temperature, around 300 of
  them, giving temperature, humidity and wind (with ČHMÚ's variable-direction flag).
  - Deepened with **sea-level pressure, dew point and cloud cover** from the hourly synoptic stream
    wherever one of the three dozen professional stations is within 50 km. Where the ten-minute
    station is itself professional it answers for both, so the dew point comes off the same
    thermometer as the temperature.
  - Pressure is taken **only** from the reading ČHMÚ already reduces to sea level; the station-level
    pressure the ten-minute network reports is ignored on purpose.
  - Visibility and present weather are published as ČHMÚ code numbers with no code list, so they are
    left out rather than guessed at.
  - The daily card is captioned with ČHMÚ's **regional text forecast**, written by the duty
    forecaster. Filenames carry their issue time and the directory has no index, so candidates are
    built from the publishing schedule and tried newest first.
- **Air quality** — all six pollutants Breezy Weather tracks, in µg/m³, from the national monitoring
  network. The nearest station's registration ids are resolved once, so a refresh costs an 18 KB file
  rather than the 1.5 MB catalogue. **Background stations are preferred** over the kerbside and
  industrial ones, so the reading is the air the town breathes rather than a traffic canyon.
- **Temperature normals** — 1991–2020, with ČHMÚ's mean daily maximum and mean daily minimum mapping
  straight onto the daytime and nighttime pair.
- **No forecast, deliberately.** ČHMÚ's own point forecasts are prose and its ALADIN output is GRIB2,
  neither of which a phone can use.

### Open-Meteo

- **ČHMÚ ALADIN** added to the weather-model picker, in all three variants — Czechia at 1 km, Central
  Europe at 2.3 km, and seamless, which chooses between them and carries on past the three days
  ALADIN runs for with ECMWF. This is the only route to a Czech forecast computed by the Czech
  service.

### Documentation

- `docs/SOURCES.md` gains a ČHMÚ section with its feature table and the reasoning behind what is
  omitted; `docs/COVERAGE.md` fills in the Czechia row; the store descriptions list ČHMÚ in every
  language.

---

## 白い熊 天気 6.2.1+009 — 2026-08-10

Built on upstream **v6.2.1**. First published release of the fork, so this is everything built on top
of stock.

### Major features

- **The 白い熊 天気 UI page** — one page carrying every knob that shapes the app's look: colours,
  fonts, sizes, roundness, border and divider widths, indent step, row padding, group spacing. Each
  write lands in preferences *and* in Compose state, so dragging a slider repaints the app underneath
  you; the page is themed by the values it edits, which makes the app its own preview. Reachable from
  Settings (first item) or by long-pressing the settings cog on the locations screen.
  - Colours from an RGBA picker over a live mix preview, with a one-click row of the colours already
    in use.
  - Fonts from a picker that renders every candidate — including `.ttf`/`.otf` files imported into
    app storage — in its own glyphs.
  - Every border, divider and roundness slider reaches **0 meaning "draw nothing"**, never "the
    Material default".
  - A master switch hands the app back to upstream's Material theme.
- **Export / Import** — a settable backup folder (red until set, yellow once it is), the newest
  archive found there, and a category checklist: UI, app settings, weather source configuration (API
  keys, hence its own tick), locations, imported fonts. Archives are named
  `shiroikuma-tenki_<yyyy-MM-dd_HH-mm-ss>.zip`, the shape every sister app uses. The SAF write is
  **atomic** — streamed to a `.part` document and renamed only once the archive is complete, deleted
  on any failure or cancel. There is exactly one export implementation.
- **Two hand-cut weather-icon packs** — the twelve weather codes re-drawn in the house yellow from
  one 256-unit geometry model: **traced** (stroke-only line-art, the default) and **full** (the same
  silhouettes, filled). A filled shape is stroked as well at the same width, so the two packs
  register pixel for pixel. Upstream's set stays selectable as **Breezy Weather**.
  - 130 drawables per pack: the animated icon and its layers, the widget/notification minis in light,
    grey and dark, the notification small icon, the launcher-shortcut badge and adaptive foreground.
  - Upstream's animators are borrowed by name and the layer split matches what each one moves, so the
    icons still breathe, drift and fall.
  - Composites are laid out **disjoint** — line-art has no fill to hide an overlap behind, so in
    partly-cloudy the sun sits clear of the cloud rather than behind it.
  - The "grey" mini carries a black halo under the yellow, for the unknown widget ground it lands on.
  - The astro card's sun and moon are flattened to the house yellow; the crescent and the rayed disc
    still tell them apart.
  - All emitted by `tools/icon/emit_weather_icons.py`, the only source, which sweeps whatever it no
    longer writes.

### UI & theming

- **`BreezyWeatherTheme` is the single wrapping point** — all 39 call sites go through it, so
  providing `LocalTenkiUi` and swapping the `ColorScheme` / `Typography` / `Shapes` there themes the
  whole Compose app and repaints it live.
- **The palette is overridden in all four places upstream defines it** — `values`, `values-night`,
  `values-v31` and `values-night-v31`. The `-v31` pair points at Android's Material You *system*
  colours and beats an unqualified override on Android 12+, which is why a partial override left the
  toolbar white and the chips blue. The built APK carries no dynamic-colour variant left.
- **The View world is painted by hand from the same knobs**, since `BreezyWeatherTheme` cannot reach
  an XML view: the locations card, the main weather cards, the trend tab buttons, the chips, the
  snackbar.
- **Yellow borders everywhere** — drop-in `AlertDialog` / `TextButton` / `Button` / `OutlinedButton` /
  `FilledTonalButton` carrying the house border, buttons as full pills. 20 screens opted in by
  changing one import; no call site moved. `AlertDialogNoPadding` borders its own surface, and
  View-world dialogs get a black-and-yellow background through `materialAlertDialogTheme`.
- **Card list items carry the border too**, which is what makes every settings and About row read as
  pressable. On the UI page every tappable row sits in a bordered box, the indent kept *outside* it so
  the nesting still reads at a glance.
- **Pure black cards** — elevation 0 with the ground set outright. Material lightens an elevated
  surface by compositing the surface tint over it; that tint was the grey. Compose's
  `getWidgetSurfaceColor` skips the tint too, so Compose and View cards are the same black.
- **Tag chips** are yellow-outlined pills, black with yellow text; the selected one **reverses** to a
  yellow ground with black text. The check icon is dropped — the reversal already says which is on.
- **Wind arrows and their markers take the accent** instead of the Beaufort green-to-red scale, since
  the strength is printed as a number beside every arrow. Air quality and UV keep upstream's scales
  **on purpose**: there the colour *is* the reading.
- **The animated header is recoloured, not deleted.** A hardware layer with a duotone colour filter
  maps each pixel's brightness onto the Background → Accent ramp at composite time, so upstream's
  drifting cloudscape, rain and meteor shower come out black-to-yellow with their shape and motion
  intact — every weather implementor at once, without touching upstream's drawing code. Alpha is left
  alone, so transparent parts stay transparent.
- **"Weather scene brightness"** — a new Header group on the UI page, 50 % by default. **0** takes the
  flat view instead, so nobody pays for an animation they cannot see.
- **The + button** on the locations screen is black with a yellow mark and a yellow outline.
- `colorSurfaceInverse` is treated as a **foreground**: upstream uses it as the bright text colour on
  the weather cards and only the snackbar uses it as a ground, so here it is the yellow, and the
  snackbar is repainted in code.

### Integrations

- **The 保存復元 sister-app backup-automation contract** — 白い熊 自由作業盤 can drive this app's
  export headlessly as part of the one-run batch.
  - `TenkiAutomationAuth`: master switch **default OFF**, a 24-byte `SecureRandom` token generated
    lazily, compared constant-time, kept in its own preferences file so it can never travel inside a
    backup.
  - `StateExportReceiver` (exported, token-gated), three actions: `LIST_CATEGORIES` answers instantly
    with id/label lines (fonts off by default); `EXPORT_STATE` validates `items` and hands off;
    `CANCEL_EXPORT` signals the run and replies nothing — a cancel with nothing running is a silent
    no-op.
  - The export runs in a **foreground `dataSync` service** with a partial wakelock, because
    `goAsync()` does not extend the broadcast window and overrunning it gets the process ANR'd
    mid-write.
  - Exactly one terminal reply per request, guarded by an `AtomicBoolean`; a process-local running
    flag released in a `finally` and never persisted; progress broadcasts carry the category id and
    **real counts**, never a percentage.
  - **`MANAGE_EXTERNAL_STORAGE` is deliberately not held** — a weather app has no business with
    All-Files-Access. The contract's `path` extra is honoured only if that grant happens to exist;
    otherwise the export lands in the SAF folder set on the UI page, and with neither the reply is
    `ERROR:no-directory` / `ERROR:no-storage-access`.

### Identity & de-branding

- **Launcher icon**: upstream's four-blade pinwheel redrawn as stroke-only line-art, pure `#FFFF00` on
  black. `tools/icon/emit_launcher.py` cuts every asset from one geometry model — the adaptive
  background and foreground (which doubles as the monochrome layer), the legacy webp set at five
  densities plus the round variants, and the 512 px store icon. The placeholder foreground left
  `drawable-v24`: the vector needs no v24 feature and `minSdk` is 23.
- **App label** `白い熊 天気`, and `MainActivity`'s launcher label follows the brand rather than
  upstream's per-locale `app_name` ("Weather" / "Météo" / …).
- **Every user-visible "Breezy Weather" in all 43 translated locales** is now 白い熊 天気 — the
  data-sharing permission label and description, the location-permission dialog, the freenet
  disclaimer.
- README, INSTALL, PRIVACY, HELP, CONTRIBUTE, `docs/`, the store metadata and the issue templates all
  carry our name and our repo.
- **Upstream's CI workflows are dropped.** After the link rewrite their `github.repository ==` guard
  would have named *our* repo while still running `-Pbreezy` — the one build flag the licence forbids
  us to ship.
- **User-Agent fix the rename made necessary**: it is built from the brand name, and an HTTP header
  value must be ASCII, so a Japanese brand made OkHttp throw on every request to Met.no, NWS or
  Nominatim. It now carries the brand's ASCII part, falling back to the `applicationId`.

### Packaging & build

- `applicationId` `shiroikuma.tenki`; the code namespace stays `org.breezyweather`, so rebasing onto a
  new upstream release never turns into a mass rename.
- **Upstream's own fork path is used rather than fought**: the build never passes `-Pbreezy`, so it
  takes `app/src/res_fork/` for the brand assets, the `app.*` links from `gradle.properties`, and
  `config-fork/` for AboutLibraries. Upstream's licence forbids redistributing a modified APK with the
  brand config enabled, and `LICENSE_ADDITIONAL` requires modified versions to be marked as different
  from the original — which is what this fork does.
- **Versioning**: `versionName = "<upstream>+NNN"` (counter zero-padded to three digits),
  `versionCode = <upstream code> * 10000 + N`, both derived from upstream's own two literals so a
  rebase brings the new base in by itself. `BUILD_NUMBER` resets to 1 on every upstream sync.
- **Tracked against upstream release tags, not the branch tip** — every base is a state upstream
  itself called finished.
- Release signing from a gitignored `keystore.properties`; `buildFork` assembles the signed `basic`
  release, copies the arm64-v8a split to `~/tmp/`, and bumps the build counter.

---

# Old changelogs

- [Changelog for v5.x](docs/CHANGELOG_5.x.md)
- [Changelog for v4.x](docs/CHANGELOG_4.x.md)


# Version 6.2.3 (not yet released)

**Improvements and fixes**
- Main screen settings - You can now reset blocks, daily trends, hourly trends to default order
- Main screen - Forecast charts - Add daily/hourly wind gusts
- Main screen - Forecast charts - Remove excessive margin at the top of some charts
- Main screen - Forecast charts - Make threshold lines draw on top of chart instead of behind
- Main screen - Forecast charts - Accessibility: texts will now take into account system font scale
- Main screen - Forecast charts - Fix missing Daily Wind tab when there is no precipitation in the whole period
- Main screen - Forecast charts - Fix last tab sometimes going beyond the block border
- Main screen - Nowcasting - The threshold description texts when font size is high will no longer overlap each other
- Main screen - Nowcasting - The nowcasting description text will no longer overlap with the chart
- Details - Conditions - Add a tooltip in case the text is truncated
- Live Wallpaper - Performance improvements (feedback appreciated!) (@Adenics)
- Notifications - Dismiss old today/tomorrow/nowcasting notifications if no longer relevant
- Widget - Clock + Daily (Vertical) - Temperature style - Now opens calendar when tapping on the date
- Widget - Text - Custom subtitle is no longer truncated at 1 line, when right-aligned
- Per-app language is now correctly remembered (@zbigniewfr)

**Sources**
- AEMET - Fix refresh issue
- AEMET - Supply a new bundled API key valid for 3 months
- BMKG - Should now work without any API key or token
- Bright Sky (DWD) - Fix missing hourly pressure
- Cyprus Department of Meteorology - Added as a new source for Cyprus (@sashkent3)
- Gadgetbridge - Add pressure, cloud cover, and dewpoint (@ThomasKuehne)
- Geosphere - Update to newer endpoint
- MET IE - Fix icons sometimes being wrongly shown as thunderstorms
- MET IE - Fix failure when only used as an alert source
- MET Norway - Add wind gusts
- NWS - Fix “Outdated data” error for some oversea territories when used as a current source
- Open-Meteo - Update selectable weather models
- PAGASA - No longer find a more distant station when one is outdated: will now consistently use the same station and report an outdated data error instead
- Pollen Information - Add missing pollens: ash, chestnut, linden, plantain, sorrel
- SMHI - Add precipitation probability and snow probability

**Technical**
- Default address lookup source for newly added current location is now Android Geocoder (when it is available) for standard versions of the app, to relieve a bit the load on the Nominatim source
- Remove support for Android 6
- Target Android 17.2
- Add pollen levels to datasharing lib
- Remove unused `READ_APP_SPECIFIC_LOCALES` permission

**Translations**
- Translations updated


# Version 6.2.2 (2026-08-23)

**Improvements and fixes**
- Main screen - Add precipitation probability to hourly feels like tab
- Main screen - Make the sun dark instead of bright when the user explicitly asked for dark mode

**Sources**
- BMKG - Fix refresh errors
- Met Office (UK) - Fix shifted day sequence in locations with a different timezone than UTC
- NCEI - Fix parsing error

**Technical**
- [Breezy Update Notifier] Fix broadcast when the location list is changed from the app

**Translations**
- Initial translation for Creoles and pidgins (English based) (En Oh)
- Initial translation for Hawaiian (En Oh)
- Initial translation for Kannada (Vinay)
- Initial translation for Urdu (haseebwt)
- Translations updated


# Version 6.2.1 (2026-06-07)

**Improvements and fixes**
- Cap temperature animation duration to 1 to 2 seconds
- Ensure pollutant and pollen concentrations are always positive to avoid a rare case of crash when some sources provide negative concentrations
- Notification widget - Daily - Fix reversed feels like setting

**Security**
- Enable Arm memory tagging (MTE) asynchronous mode

**Sources**
- AEMET - Fix current visibility and night wind speed units
- China - Use a server which is less likely to return invalid data when language is set to Chinese
- KNMI - Fix duplicate “Today” when migrating from another source
- KNMI - Fix precipitation probability being 100 times too low
- Recosanté - Removed source will no longer be available for choice in the source selection screens

**Translations**
- Translations updated


# Version 6.2.0 (2026-05-01)

**New features**
- Add ability to disable the weather condition background on main screen. You can find it in Settings > Main screen.

**Improvements and fixes**
- Fix failing to refresh some forecast sources in some cases when the source is not reporting total precipitation
- Forbid editing locations when weather is refreshing to avoid race condition
- Fix address lookup not working after changing a source on adding a new location with coordinates input manually (from `geo:` intent)
- Fix some notifications marked as sensitive (will now show on lockscreen)
- Fix notification-widget “Use feels like” option only available when using temperature in statusbar
- Fix notification-widget not always using feels like temperature when the option is enabled
- Fix crash when relative humidity is 0% and dewpoint is missing

**Sources**
- Atmo France - Use new geocoding services to fix refresh issue for some locations
- China - Fix nowcasting refresh silently failing
- ECCC - Fix missing alert title
- FMI - Added as a new forecast, current, air quality, alert, normals source for Finland (@chunshek). Users on devices with hardened memory allocator (`hardened_malloc`) enabled, such as GrapheneOS may want to disable the feature for the app if they find the refresh to be too slow.
- Gadgetbridge - Improved weather codes mapping
- Gadgetbridge - Will now send again longitude, latitude and if it is current location with allowed apps
- HKO - Add daily weather summary + add next hours summary + update existing ones (@chunshek)
- Infoplaza - Added as a new worldwide forecast, current, minutely and normals source (@SKBotNL)
- KNMI - Add textual representation of weather conditions (@willem640)
- Météo-France/OpenWeather - Improve total precipitation computing (@chunshek)
- MET Éireann - Fix all hours being shifted by 1 hour, and 23:00 missing or shifted by 1 day
- Nominatim - Improve address lookup, and add support for districts for a more detailed result
- NWS - Exclude test alerts
- Pirate Weather - Fix weather texts showing temperatures in the wrong unit (@chunshek)
- SMG - Fix missing current data (@chunshek)
- SMG - Add daily min/max humidity (@chunshek)
- SMG - Add/Update weekly/next hours summary + add daily summary (@chunshek)
- SMHI - Fix failure to refresh by migrating to new API (@4eUeP)


# Version 6.1.3 (2026-02-12)

**Hotfix**
- Fix `freenet` flavor being released unbranded


# Version 6.1.2 (2026-02-12)

**Improvements and fixes**
- Remove minus sign when a number is rounded to 0 on Android < 11

**Sources**
- NWS - Fix incorrect alert end date in some cases

**Translations**
- Initial translation for Azerbaijani (Elçin)
- Translations updated

**Technical**
- By default, the app will now compile unbranded. It has always been a requirement to change the name of the app when creating forks, but this has now been simplified. The aim is to avoid the confusion between our app and forks distributing modified releases we do not endorse.


# Version 6.1.1 (2026-02-01)

**Hotfix**
- Fix crash on Android 11-13


# Version 6.1.0 (2026-02-01)

**New features**
- Content provider: allows (with your permission) other apps to query your weather data. [Read the announcement](https://github.com/ShiroiKuma0/shiroikuma-tenki/discussions/2089)
- New broadcast: you can use `shiroikuma.tenki.ACTION_UPDATE_NOTIFIER` (or `shiroikuma.tenki.debug.ACTION_UPDATE_NOTIFIER` with the debug build) to be notified of updated locations (most common use case is coupled with the content provider)

**Improvements and fixes**
- Fix crash on some devices when current weather is snow (@Cactric)
- Fix overlap of texts on double line charts when the line “below” goes above the “above” line (for example, a min. night temperature higher than the max. day temperature)
- Fix sun showing up on main screen when yesterday moon is still up and sun has not yet risen
- Fix wind speed being cut on main screen on some devices with some languages
- Fix overlap of rise/set times in sun & moon blocks with some languages if using 12-hour format
- Remove minus sign when a number is rounded to 0 on Android >= 11
- Fix missing precipitation probability in Daily Feels like tab

**Weather sources**
- BMD - Fix refresh error with recently added locations. Affected locations will need to be removed and re-added
- CWA - Fix bulletin (@chunshek)
- CWA - Add support for typhoon warnings (@chunshek)
- Koninklijk Nederlands Meteorologisch Instituut - Added as a forecast, current, alert and normals source for Netherlands (@willem640)
- Icelandic Met Office - Fix refresh error (@chunshek)
- IMS - Add support for rain quantity (@ntzb)
- Open-Meteo - Fix day/night temperatures sometimes being shifted by 1 day
- Pirate Weather - Fix refresh error

**Translations**
- Translations updated


# Version 6.0.12 (2025-11-11)

**This is the last release for Android Lollipop (5.0/5.1) users**

**Improvements and fixes**
- Daily/hourly forecast - Ensure the maximum value is always at a minimum defined value to ensure data is put in perspective, and remove threshold lines that weren’t very useful and cluttering the interface (wind, precipitation, cloud cover)
- Make 24-hour charts and nowcasting charts less prone to swipe to next screen
- Main screen - Fix moon icon disappearing past midnight
- Main screen - Fix blocks not appearing after fade in animation was interrupted due to fast scrolling
- Main screen - Fix animations re-appearing when scrolling (@min7-i)
- Fix current air quality disappearing when refreshing too fast

**Weather sources**
- China - Fix refresh error for some users (@kmod-midori)
- MET Éireann - Migrate to new API
- Nominatim - Add missing preference to change server instance
- Open-Meteo - Allow individual selection of new weather models: ECMWF IFS HRES 9 km, NCEP NAM U.S. Conus, MeteoSwiss
- OpenWeather - Fix current condition not translated
- Pirate Weather - Add support for thunderstorm icon (@cloneofghosts)
- Pollen Information AT - Add support as a pollen source for some European countries (@phileix)

**Translations**
- Translations updated


# Version 6.0.11-rc (2025-09-03)

**Improvements and fixes**
- Fix crash when entering Appearance settings using 12-hour format with scheduled dark mode
- Current location - Fix details sometimes not saved to database (previous location details restored on restart of the app)
- Remove animations in the pressure block as it caused flickering
- Change default distance unit for Germany to kilometer, as per DWD usage
- Change default speed unit for Netherlands to meter per second, as per KNMI usage
- Fix threshold value for scattered cloud cover (@cloneofghosts)

**Translations**
- Translations updated


# Version 6.0.10-rc (2025-09-01)

**Improvements and fixes**
- Add instructions to pull to refresh instead of leaving a blank screen when weather failed to load initially (@Amitesh-exp)

**Weather sources**
- ECCC - Technical changes
- NCDR - Fix error when there is no alert (@chunshek)

**Translations**
- Translations updated


# Version 6.0.9-beta (2025-08-31)

**Improvements and fixes**
- Clarify which dark mode is currently used at system level in Appearance settings, which may help Xiaomi device owners detect a potential bug in the MIUI dark mode implementation
- Freenet - Improve wording of messages about non-free network services
- Freenet - Display the names of non-free network services in source lists to let the user know about the availability of other sources in the Standard flavor
- Android 11+ - Fix unneeded zeros sometimes showing in fractions

**Weather sources**
- IP.SB / Baidu IP Location - Don’t require Android location to be on

**Translations**
- Translations updated

**Technical**
- Fallback to latest known current data rather than current hour forecast when last successful refresh was less than 30 min ago


# Version 6.0.8-beta (2025-08-27)

**Improvements and fixes**
- Minor changes to weather blocks to improve accessibility (text size, color contrast, etc.)
- Widgets - Round temperature values
- Nowcasting block - Fix truncated start and end values

**Translations**
- Translations updated


# Version 6.0.7-beta (2025-08-26)

**Translations**
- Translations updated
- Add missing distance, speed and precipitation unit translations on Android < 7

**Technical**
- Added timezone deduction based on subdivision codes (@chunshek)

# Version 6.0.6-alpha (2025-08-24)

**Improvements and fixes**
- Fix crash on startup on Android 5.0, 5.1 and 6.0
- Fix crash on Android 7.0/7.1 when formatting some units
- Widgets - Fix crash on Android 9.0 to 11.0 with font size set to something other than 100%

**Weather sources**
- [HERE] Removed following recent restrictions on free API

**Translations**
- Translations updated


# Version 6.0.5-alpha (2025-08-23)

This version is still an experimental one, with a significant rewrite of the refresh process core, especially on current locations. Weather data for all locations will be reset due to a major technical change in the database. A simple refresh will bring it back.

**Removed features**
- Mean daytime/nighttime temperatures as threshold lines. Use a normals source instead
- [Met Office UK] Removed address lookup feature
- Pressure unit - Kilogram force per square centimeter

**Improvements and fixes**
- Main screen - Allow to move small blocks by drag & drop
- Main screen - The number of items displayed at once in daily/hourly forecast now depends on display size and font scale (previously always 5 in portrait, and 7 in landscape)
- Main screen - Show “Negligible” inside Pollen block if there is no pollen today instead of an empty block
- Main screen - Allow up to 5 blocks on a row depending on width display size and font scale
- Main screen - Move refresh time out of app bar when scrolling
- Main screen - Fix settings not applying immediately
- Main screen - Fix shooting stars getting stuck in the corner in landscape
- Details - Add a bottom margin at the end of each page, so that it doesn’t overlap with the floating button
- Details - Don’t animate charts when “Other element animations” is disabled
- Details - Air quality - Add individual charts for each pollutant
- Details - Humidity/Dewpoint/Cloud cover - Show min/max of the day
- Details - Pressure/Visibility - Fix sometimes wrong daily value
- Details - Fallback to current value on Today screen when daily value is missing
- Details - Add visibility and cloud cover scales
- Details - Fix top X-axis sometimes showing “-” for some sources
- Details - Charts are now slightly wider following the removal of start and end paddings by removing midnight labels
- Alerts - Add “Translate” and “Share” to text select actions
- Nowcasting chart/Precipitation notification - Fix slightly wrong ending time of precipitation report
- Settings - Improve the location-based dark mode preference to make it easier to understand
- Sources - Add a “Recommended” section to the Source selection screen
- Refresh - Fix a rare crash when Android fails to send us the current location
- Refresh - Add an error when air quality forecast times don’t match hourly forecast times (observed in India, for example)
- Refresh - Ensure range of (almost) all values provided by sources, so you no longer have to freak out when seeing -999° with PirateWeather or 1015° with Meteo AM
- Data sharing - Fix crash when sending too many locations (will now retry with less locations)
- Widgets - Improve UX of custom subtitle documentation (@codewithdipesh)
- Widgets - Improve line height on many widgets
- Widgets - Weekly - Spread day/night temperatures on 2 lines if necessary
- Widgets - Minor fixes
- Wallpaper - Due to some people running outdated versions of 白い熊 天気 just to see some gimmicks on their wallpaper, we bring back wallpaper animations behind a dangerous disabled-by-default option. We STRONGLY advise against enabling them.

**Weather sources**
- [AccuWeather] Restrict pollen to USA, Canada and Europe as it’s only available there (@chunshek)
- [China] Fix reversed color and severity for alerts (@chunshek)
- [EKUK] Fix failure to refresh air quality
- [FOSS Public Alert Server] Add support for this experimental source for alerts (@chunshek)
- [GeoSphere AT] Fix missing info in warnings
- [GeoSphere AT] Use the newer better endpoint for air quality
- [JMA] Added Thai translations (@chunshek)
- [LVGMC] Fix current observations (@chunshek)
- [NCDR] Added as alert source for Taiwan (@chunshek)
- [NCEI] Added support for normals (@chunshek)
- [Nominatim] Added as another location search
- [NSLC] Added as address lookup source for Taiwan (@chunshek)
- [NWS] Alerts - Updated terminology for Extreme Heat (@chunshek)
- [Open-Meteo] Restrict pollen to Europe as it’s only available there (@chunshek)
- [Pirate Weather] Add support for daily/hourly summaries
- [Veðurstofa Íslands] Added as forecast, current, alert and address lookup source for Iceland (@chunshek)
- [WMO SWIC] Avoid missing alerts which expired date was updated
- [ANAM-BF, DCCMS, DMN, DWR, EMI, GMet, IGEBU, INM, Mali-Météo, Météo Benin, Météo Tchad, Météo Togo, Mettelsat, MSD, Pirate Weather, SMA (Seychelles), SMA (Sudan), SSMS] Add to  ̀freenet` flavor (was missing despite being FOSS)

**Translations**
- Initial translation added for Íslenska (@chunshek)
- Translations updated
- Alternate calendar: add Hebrew calendar
- Alternate calendar: add more defaults based on regional preferences

**Technical**
- Current location process refactoring: coordinates, forced refresh when coordinates changed from more than 5 km
- Address lookup process refactoring to prepare for future ability to add a location manually by coordinates
- Experimental offline timezone deduction for address lookup sources missing the info or for Nominatim search service (@chunshek)
- Unit conversion/formatting refactoring. **Known temporary issue:** Some distance, speed and precipitation units are no longer translated on Android < 7


# Version 6.0.4-alpha (2025-07-23)

**Improvements and fixes**
- Main screen - Improvements to some cut off texts with different display sizes
- Main screen - Improve the “two blocks per row” threshold when using custom font scale
- Details - Fix precipitation probability details being expressed in precipitation unit instead of %
- Fix missing normals every other refresh

**Translations**
- Translations updated


# Version 6.0.3-alpha (2025-07-22)

**New features**
- Redesign of main screen in Material 3 Expressive
- New information previously not shown on main screen: current wind gusts, clock (block not enabled by default)
- Redesign background animations/colors to better adapt to the selected dark mode and avoid saturated colors with bad contrast

**Removed features**
- Main screen - Details in header
- Main screen - Details block
- Custom weather and time per location
- Details of each different “feels like”. Will now just display the source-preferred feels like value, or if not available, our own computed feels like

**Improvements and fixes**
- Fix nowcasting chart not honoring precipitation unit override
- Details - Fix feels like toggle not remembered through days
- Main screen - Fix tapping daily/hourly feels like forecast opening conditions with feels like toggle off
- Details - Display normals as deviation directly under daytime/nighttime temperature
- Improve display of precipitation details
- Details - Make tooltips persistent until you click outside the bounds of the tooltip
- Details - Show current air quality on Today page when no daily air quality is available

**Translations**
- Translations updated


# Version 6.0.2-alpha (2025-07-19)

**Improvements and fixes**
- Fix crash in some cases on old Android devices
- Fix notification icons not showing
- Make main screen top icons feel more intuitive

**Weather sources**
- [Météo-France] Better formatting for warnings


# Version 6.0.1-alpha (2025-07-17)

**New features**
- Twilight dates (dawn and dusk)

**Removed features**
- Sun & Moon data from sources. Will now always be computed by 白い熊 天気 for consistency

**Improvements and fixes**
- Details page - Fix floating action button not updating in real time (@min7-i)
- Details page - Charts - Fix area fill in Right to Left languages (@chunshek)
- Details page - Fix jumping of the chart when tapping on it
- Details page - Workaround missing top padding in the FAB menu for small device heights (@min7-i)
- Details page - Conditions - move long weather condition description to a dedicated Daily summary card (especially noticeable with AccuWeather source)
- Details page - Sun & Moon - Fix glitched charts (@chunshek)
- Main screen - Attempt to make horizontal swipes in daily/hourly trends less prone to switch to prev/next locations
- Main screen - Move “Settings” icon to location list to be able to display icons on main screen without a submenu.
- Main screen - Better animation for main screen current temperature when using Fahrenheit or Kelvin
- Main screen - Use Material 3 Expressive buttons for forecast buttons
- Main screen - Fix sun & moon direction in RtL languages
- Main screen - Fix air quality direction in RtL languages
- Main screen - Fix missing hourly visibility in some cases
- Settings - Material 3 Expressive theme
- Settings - Add shortcuts to daily/trend configuration from cards configuration
- Fix tint of “Open in another app” icon in landscape mode
- Improve the formatting of today/tomorrow notification
- Live wallpaper - Fix wallpaper animating when switching between apps
- Fix specific language for the app not remembered after reboot
- UV - Better computing of missing hourly UV from day UV (@chunshek)

**Translations**
- Translations updated
- Default units are now based on system region. It does not support Android 16 “Measurement system” preference yet, as there seems to be no way to access this value for now.
- Better number formatting on Android >= 7
- Better measure formatting on Android >= 7


# Version 6.0.0-alpha (2025-06-26)

**New features**
- Complete overhaul of the daily details page to offer a better visualization of the data, and more explanations about the different types of weather data
- Past hourly forecast can now be viewed in the details page

**Removed features**
- Main screen hourly forecast card will now only show the next 24 hours, as the rest of the forecast can now be seen with more readability in the daily details page.
- The dedicated pollen page accessed when tapping on the pollen card now no longer exists, and was replaced by the pollen page in daily details.
- Tapping on the main screen air quality card no longer show more details, but open the air quality page in daily details instead.
- Tapping on an hourly item in the main screen hourly forecast no longer opens a dialog, but now opens the day details page of the currently selected type of data

**Improvements and fixes**
- Redesigned main screen footer to support links to the sources, a link to the privacy policy, and icons for the sources for which it is mandatory
- Fix crash when using “Open in another app” when no app on the phone is able to open it

**Weather sources**
- [ECCC] Added UV index

**Translations**
- Translations updated
