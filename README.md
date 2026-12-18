# Week Planner

Week Planner is a free, open-source, full-featured Android
calendar based on Fossify Calendar, enhanced with a classic
paper-style weekly planner inspired by Palm Pilot organizers.

It retains Fossify Calendar's existing calendar views,
recurring events, reminders, search, customization and CalDAV
compatibility through DAVx⁵, while adding a seven-day planner,
matching home-screen widget, customizable information panel
and optional weather.

**No advertisements. No donation nags.**

## Download

[Latest signed APK on GitHub](https://github.com/jamesh0317/WeekPlanner/releases/latest)
· [Project website](https://weekplanner.jadeinternet.net/)

Use the same signed release channel for updates. The website and GitHub Releases
distribute the exact same APK and SHA-256 checksums. Release APKs are built and
signed on the maintainer's Debian server, not on GitHub.

## Calendar synchronization

Week Planner uses Android's calendar provider. For CalDAV synchronization,
configure [DAVx⁵](https://www.davx5.com/) separately. The app does not create
a separate CalDAV synchronization service.

Optional weather is off by default. Manual location search and chosen city
coordinates are sent to [Open-Meteo](https://open-meteo.com/); forecasts are
cached locally. Weather data is attributed to Open-Meteo and geocoding to
[GeoNames](https://www.geonames.org/). No calendar contents are sent for
weather. See the [website privacy information](https://weekplanner.jadeinternet.net/#privacy)
and [Open-Meteo terms](https://open-meteo.com/en/terms) (free API for non-commercial use).

## Source and building

This independent fork is based on [Fossify Calendar](https://github.com/FossifyOrg/Calendar)
and [Fossify Commons](https://github.com/FossifyOrg/Commons). It is not an official
Fossify release. Original copyright notices, source and GPL licenses are preserved.

- [source/](source/) — corresponding Android source, including patched Commons.
- [build-kit/](build-kit/) — cumulative patches, pinned upstream commits and
  build instructions.
- [release.json](release.json) — checksums identifying the matching public APK
  and source archive.

The original upstream history is available in the linked upstream repositories;
this repository records release snapshots of the fork. Each release tag identifies
the matching snapshot. See [build instructions](build-kit/README.md) and
[contributing](CONTRIBUTING.md).

## License

GPL-3.0. See [LICENSE](LICENSE) and [Commons license](source/weekplanner-commons/LICENSE).
