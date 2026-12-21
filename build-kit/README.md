# Week Planner — revision 12

An independent GPL-3.0 fork of Fossify Calendar, built from Calendar 1.12.2
(`0a936ec8c43b669ffb0a8c29b0d08347066a75ae`) and Fossify Commons 7.1.3
(`227e7d3cdea2343679eb0863bb597fc7a9200b4d`). The original source, copyright
notices and licenses are included. Week Planner is not an official Fossify
application.

## Changes

Revision 12 adjusts the weekly home-screen widget only. Appointment and
overflow rows now use smaller text (typically 11–12sp), with modest width-based
scaling and respect for smaller existing font preferences. The day/date
headings and information panel keep their existing sizing. The row capacity
uses scaled font metrics and the layout's insets rather than a fixed estimate,
reserving space for the overflow count where needed. The in-app calendar,
theme, permissions, signing identity and privacy policy are unchanged.
Version 1.12.2-wp12 has Android version code 25012.

Revision 11 changes the About privacy policy link to the dedicated public
privacy.html page. Version 1.12.2-wp11 has Android version code 25011.
No other app features, permissions, signing configuration or build automation
are changed. Install the privacy policy webpage before distributing this revision.

Revision 10 applies the contrast-aware accent color to the in-app planner
(today’s date and outline, Go to today, and weather attribution). Widget
contrast behavior remains the same as revision 9, with both views now
sharing a contrast calculation. No theme settings, calendar event colors,
branding, layout, or synchronization changes. Release 1.12.2-wp10 has
Android version code 25010.


Revision 9 improves weekly widget accent text contrast without changing app
branding, calendar event colors, saved widget foreground/background colors,
layout or settings. The widget estimates its background from the configured
tint (the launcher wallpaper itself is not available to the widget).
Release 1.12.2-wp9 has Android version code 25009.


Revision 8 adds a shared information-panel position setting for all four
corners, defaults the event list widget to Week Planner, removes the
nonfunctional launcher icon color control and inherited Google Play icon
warning. Existing settings, signing identity and calendar data are retained.
The default accent and launcher icon use Material Blue 700 (#1976D2),
with a fixed-color theme for installations with no saved theme preference.
Revision 8 had release version code 25008. See [the fork changelog](source/WEEKPLANNER_CHANGELOG.md).

* Seven identically sized day panels in two columns and four rows. The
  information panel defaults to top-right and may occupy any of the four
  corners. The seven days follow in chronological order, starting on the
  selected first day of week. The app and widget share one preference.
* Settings → Week Planner: independent switches for Go to today, a live
  clock (using the app's 12/24-hour preference), current date, current ISO
  week number, and current weather. Clock and date default to on, week
  number and weather to off. Disable every item to restore a blank panel.
* Resizable Week Planner home-screen widget: matching information panel
  and current seven-day week, calendar colors, compact events, overflow
  count, and date/event tap actions. Native Android TextClock refreshes the
  time and date without per-minute background jobs. The widget follows
  the same information settings as the app.
* Optional weather: choose a city or postal code manually; select a search
  result and choose Fahrenheit or Celsius (default based on locale).
  The app and widget share one local cache, valid for one hour. Background
  refresh is best-effort: Android may defer jobs during battery restrictions
  or connectivity loss. Older readings are marked cached; failed requests
  do not erase the last good reading. Changing city clears the old reading.
  Search and weather refresh are opt-in; no device location permission,
  weather account, or API key. Weather uses
  [Open-Meteo](https://open-meteo.com/en/license) and geocoding from
  [GeoNames](https://www.geonames.org/). The free API is for non-commercial
  use under [Open-Meteo's terms](https://open-meteo.com/en/terms).
  Searches send the entered text and forecasts send the selected coordinates
  to Open-Meteo; no calendar content is sent by this weather feature.
  Turn weather off to stop scheduled weather requests. To remove the saved
  city and reading, enable weather, open Weather location, and choose Clear.
* 24-hour time is the default when no explicit preference has been saved.
  On a new install, Calendar access is offered immediately and the available
  Android calendars are preselected in the confirmation picker. CalDAV sync
  is enabled after the user grants access and confirms a nonempty selection.
  Existing sync choices and explicitly saved time preferences are preserved.
* About links point to Week Planner's site and https://github.com/jamesh0317/WeekPlanner, with explicit Fossify Calendar
  and Commons GPL attribution and original contributor and license sections.
  Fossify social, donation, rating and more-apps links are omitted for the fork.
* Existing swipe navigation, date picker, event/task editing, dark mode,
  week-start preference, and existing calendar accounts remain. No new
  calendar account or calendar synchronization service is added.
* Distinct independent adaptive launcher icon (seven filled panels and one
  outlined panel) and Week Planner name. Existing launcher aliases are kept
  for upgrade compatibility, but the app icon color control is hidden.
* Commons 7.1.3 includes package-name checks which show a fake-version dialog
  when the application ID is not Fossify's, and limit later customization.
  The narrowly scoped Commons patch recognizes only the two Week Planner
  IDs. It also exempts those IDs from the drawable-based startup check and
  automatic support prompts. Fossify attribution, source and license links remain.
* Release build embeds the SHA-256 fingerprint of the actual signing
  certificate and checks it at normal launcher startup. Debug builds use the
  ordinary Android debug signing model. This is not DRM or protection against
  a malicious party modifying and rebuilding source; Android's package
  signature enforcement and the trusted download channel remain essential.
* Stable application IDs: `net.jadeinternet.weekplanner` (release) and
  `net.jadeinternet.weekplanner.debug` (debug). Version name for this release
  is 1.12.2-wp12; code is 25012. Future versionCode = upstream code × 1000 +
  local patch revision (1–999). Increase the number in planner-revision for every patch-only
  update.

## First signed build on your Debian build server

The easiest path is to extract the build kit into a persistent directory
(such as ~/Scripts/weekplanner), leaving both patches and this README next
to build-weekplanner.sh. The supplied script fetches official Git tags into
dedicated source-cache repositories, archives a clean commit without
resetting your checkout, checks and applies both patches, compiles the
patched Commons library as an included Gradle build, runs the planner unit
tests, builds the foss flavor, verifies signing, alignment, package identity
and version, and retains the APK and matching GPL source.

Use your existing Android SDK with platform 36, build-tools 36 or later,
accepted SDK licenses, JDK 21, Git and standard Debian utilities. The script
uses $HOME/Android/Sdk by default regardless of inherited ANDROID_HOME or
ANDROID_SDK_ROOT; set WEEKPLANNER_SDK to use a different location. Gradle's
wrapper downloads the version chosen by upstream. First builds may be slow.

Create a dedicated persistent key (skip this if you already have a
dedicated Week Planner signing alias). Keep a secure offline backup.

```bash
mkdir -p "$HOME/keys"
umask 077
keytool -genkeypair -keystore "$HOME/keys/weekplanner-release.p12" \
    -storetype PKCS12 -alias weekplanner -keyalg RSA -keysize 3072 -validity 10000
cp signing.env.example "$HOME/.weekplanner-signing.env"
chmod 600 "$HOME/.weekplanner-signing.env"
nano "$HOME/.weekplanner-signing.env"
```

For PKCS12 use the same strong password for both password variables.
Do not copy passwords into the script, the source archive, a webpage or
chat. Gradle signs the release itself; no subsequent sign/realign is
performed. The script checks the APK certificate against keytool's export of
the configured certificate. If changing keys, Android will not allow an
in-place update to a release signed by a different key.

Test a build without publication:

```bash
./build-weekplanner.sh --build-only
# Optional: TAG=1.12.2 TYPE=debug ./build-weekplanner.sh --build-only
```

Look under ~/weekplanner-builds/ for the saved candidate APK, signature
report, SHA256SUMS and exact source archive. The build-only mode never
writes to /var/www or sends mail. Testing the candidate on a phone is
important before enabling automatic updates.

For a full source-only build from this archive (after configuring the
signing environment above):

```bash
source "$HOME/.weekplanner-signing.env"
cd source
./gradlew --no-daemon :app:testFossDebugUnitTest :app:assembleFossRelease
```

The included source contains the patched Commons source in
source/weekplanner-commons. No Maven Central modification or globally
installed local Maven artifact is needed. Release APK output is in
app/build/outputs/apk/foss/release/. A debug build instead uses
`:app:assembleFossDebug`.

## Phone transition

The first version was a locally debug-signed APK with ID
net.jadeinternet.weekplanner.debug. The signed production application has a
different ID, so it can be installed **alongside** the original; no uninstall
is required to test it. Android does not migrate private app data across
the two IDs. Before uninstalling the old app, export any local-only events
and settings using Fossify's existing export tools, and verify synced
calendars in DAVx⁵ and the new client. Avoid duplicate notifications if both
apps remain installed and synced. The fork has no new VTODO sync support;
server-side tasks are not imported via DAVx⁵ by upstream Fossify.

## Enable the usual publish and email workflow after phone testing

Configure a writable web root and your virtual host / reverse proxy for
https://weekplanner.jadeinternet.net/ (or set BASE_URL and OUT_ROOT).
The script uses the following overridable defaults:

| Setting | Default |
| --- | --- |
| REPO | ~/src/FossifyCalendar |
| COMMONS_REPO | ~/src/FossifyCommons |
| BUILD_ROOT | ~/weekplanner-builds |
| LOG_DIR | ~/weekplanner-build-logs |
| OUT_ROOT | /var/www/weekplanner |
| BASE_URL | https://weekplanner.jadeinternet.net |
| SIGNING_ENV | ~/.weekplanner-signing.env |
| MAIL_ACCOUNT | zoho-cabin-ajc |
| SEND_MAIL | 1 (only with --publish) |

The script uses the From/To addresses from the provided AntennaPod script
and existing msmtp configuration. Edit or override MAIL_FROM, MAIL_TO,
MAIL_ACCOUNT as needed. Set SEND_MAIL=0 to publish without mail. No Isso
configuration is assumed for the new host. Once the same-host /isso/ endpoint
and Week Planner host have been configured in your existing Isso service,
set ENABLE_ISSO=1 to add the comment section and /weekplanner/index.html ID.
The Commons About links assume https://weekplanner.jadeinternet.net/; edit
commons.patch if you choose a different permanent host.

```bash
./build-weekplanner.sh --publish
```

The published release directory includes a verified APK, exact corresponding
source and SHA256SUMS. The script builds an index page and updates latest.apk,
then records state and sends a notification. If a build, test, patch or
signature check fails beforehand, it does not replace the existing release.
Public files are replaced via same-directory atomic renames; directory,
APK, index and state are separate filesystem operations, not a database
transaction. Inspect the release directory if the server crashes during
publication. Unchanged upstream+patch+signer combinations are skipped.
The release cannot silently switch signing certificates or publish an equal
or lower Android versionCode. `--force` bypasses state skipping but does not
bypass signature or version protections.

The default picks the latest numeric three-part upstream tag (not prerelease
tags), and the pinned Commons tag. You may pin Calendar with TAG=1.12.2
during the first test. If a new upstream tag changes Commons or a patch no
longer applies, the script stops BEFORE building or publishing. Rebase both
patches deliberately and update the Commons pin as required. Do not force
patches onto a changed source tree. For a patch-only change, update
planner-revision in the build kit so the installed app can update.

## Validation status

Revision 10 was patch-validated against the pinned upstream and compared to
revision 9. The Android SDK is not available in the preparation environment;
compile and test the existing widget and the new in-app accent before
publishing.

Revision 9 was patch-validated against the pinned upstream source. The
updated Android APK has not been compiled or tested in the preparation
environment; the existing build script runs the Android build and unit tests.
Check the weekly widget over dark, light and translucent backgrounds on
a physical phone before publishing. Today’s heading, Go to today and the
weather credit should be readable; custom text and event colors must remain
unchanged. If the wallpaper still interferes, increase widget background
opacity.


Revision 1's full Android build and date tests passed. Revision 8 patches
were checked against the pinned upstream Calendar and reconstructed Commons
source, and the resulting source matched the supplied source exactly. Shell
syntax, all 709 XML documents, widget corner order and IDs, and setting
resources passed static checks. A local simulated GitHub wp7-to-wp8 release
verified the new changelog and release notes, assets and unchanged-version skip.
A new Android compilation and on-device tests, particularly
the widget sizing/refresh and first-install calendar permission flow, are
still required; the original temporary JDK/SDK/Gradle dependency cache is
no longer available here. The updater performs compilation and unit tests
on the build server.

The build/publish shell workflow was additionally exercised with local mock
Gradle and APK verification tools: build-only isolation, publication of
APK/source/page/state, unchanged-version skip, same-version replacement
refusal, and debug-publication refusal passed. These are workflow tests,
not an Android compilation or APK signature test of revision 8.


## wp8 validation on a phone

After installing over the existing signed wp7 release, check the About website, source, and known issues links, and then check that the
calendar data and seven equal day panels remain intact. Try the five switches
individually and all off, both 12/24-hour formats, a city search and selection,
both weather units, then airplane mode after a successful reading. Resize
the weekly widget and check that it uses the same preferences. Verify that
switching the city removes the previous cached reading and disabling weather
removes it from both views. The weather API and background scheduling require
a real-device check. The build script runs date and weather helper unit tests;
the packaged source was patch- and XML-validated, not compiled on an Android
SDK in the preparation environment.


For wp8, select each of the four Information panel position choices and
check that the main view and existing weekly widget match. Try Sunday and
Monday week starts, disable all information switches, move the blank panel,
and restart the app. Check that the Event List Widget opens Week Planner
unless an explicit other view was saved. Change the theme and verify that
there is no icon-color setting or Google Play warning, and the launcher
icon remains available. Export/import settings to test the new preference.

## Updating an existing customized build/publication setup

Copy the contents of the wp12 overlay into the existing patch directory
(for James's server, ~/weekplanner). Do not replace the active customized
~/Scripts/build-weekplanner.sh, the GitHub or F-Droid helpers, or the private
signing environment. Stop the build timer while testing, run the existing
active builder with --build-only and publish only after testing.

This overlay has been patch-validated against the pinned upstream source.
A real Android build and phone test are still required for wp12. On your phone, resize the existing weekly widget to
a narrow width and a large width, then shorten and expand it vertically.
Check busy days, long event titles, the overflow count, and tapping events.
Verify all four panel positions, day headings, weather/clock/date and
light/dark widget settings remain unchanged. Test with increased Android
font size as well. If there is too little room for even one complete row,
the day heading remains usable to open that day.
