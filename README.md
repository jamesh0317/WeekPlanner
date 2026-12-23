# Week Planner

Week Planner is a free, open-source Android calendar based on Fossify Calendar.
It adds a paper-style weekly planner inspired by Palm-era organizers and Evolution while
retaining the existing calendar views, event editor, reminders, recurring
events, search and customization.

## Features

- Seven equal-sized day panels in two columns.
- A customizable information panel with a clock, date, week number, and optional weather.
- A matching resizable home-screen widget.
- Android calendar provider integration and compatibility with CalDAV synchronization through DAVx⁵.
- Light and dark themes, calendar colors, and configurable week start.
- No advertising or donation prompts.

## Download

- [Project website](https://weekplanner.jadeinternet.net/) — direct APK downloads, F-Droid repository, and Obtainium setup.
- [Latest GitHub release](https://github.com/jamesh0317/WeekPlanner/releases/latest) — signed APK, corresponding source archive, and checksums.
- [Changelog](CHANGELOG.md)

The website, GitHub Releases, and the project's F-Droid repository distribute
developer-signed APKs. Keep the same signing identity when updating an existing
installation.

## Google Play Beta Testers Wanted

Week Planner is preparing for its public Google Play release.
Android users willing to test the app for 14 days and provide
feedback are invited to participate.

Email [weekplanner@jadeinternet.net](mailto:weekplanner@jadeinternet.net?subject=Week%20Planner%20Beta%20Testing)
with the email address associated with your Google Play account.
Testing instructions will be provided.

## Privacy

Week Planner uses the Android calendar provider. Calendar synchronization is
handled by the configured Android account or synchronization application.
A separate Week Planner account is not required.

Optional weather uses Open-Meteo and GeoNames data. Location is selected
manually; device location permission is not required by the weather feature.
See the [privacy policy](https://weekplanner.jadeinternet.net/privacy.html)
and [Open-Meteo terms](https://open-meteo.com/en/terms).

## Source and contributions

- [Android source](source/) — Calendar and the patched Commons library.
- [Build instructions](build-kit/README.md) — development builds and release reproduction.
- [Contribution guidelines](CONTRIBUTING.md)
- [Issue tracker](https://github.com/jamesh0317/WeekPlanner/issues)

Release tags identify source snapshots associated with published APKs.
Documentation on the default branch may be updated between releases.
The matching downloadable source archive and SHA-256 checksums are available
with each release.

Week Planner is an independent fork of
[Fossify Calendar](https://github.com/FossifyOrg/Calendar) and
[Fossify Commons](https://github.com/FossifyOrg/Commons), not an official
Fossify release. Upstream documentation, copyright notices, and license files
are retained in the corresponding source trees.

## License

GPL-3.0. See [LICENSE](LICENSE) and the
[Commons license](source/weekplanner-commons/LICENSE).
