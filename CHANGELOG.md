# Week Planner changelog

Changes specific to this independent GPL-3.0 fork. See the original
Fossify Calendar and Commons changelogs for upstream changes. Revisions
wp1–wp12 are based on Calendar 1.12.2; wp1 was the initial prototype.

## wp12

- Smaller appointment text in the weekly home-screen widget, with modest
  width-based scaling to keep narrow widgets readable. Day headings and the
  information panel retain their existing font sizes.
- Calculate event capacity using scaled font metrics and layout padding;
  reserve a row for the existing overflow count rather than displaying
  partial event rows when the widget is compact. The in-app calendar is unchanged.

## wp11

- About now opens the dedicated Week Planner privacy policy. No changes to
  calendar, synchronization, permissions, appearance or weather behavior.

## wp10

- Extended the widget’s contrast-aware accent colors to the in-app weekly
  planner: today’s date and outline, Go to today and weather attribution.
  Both views share the contrast calculation; the widget’s background
  handling and event colors are unchanged.

## wp9

- Improved weekly widget accent contrast for today’s date, Go to today and
  weather attribution. Accents adapt to the configured widget background
  and text color while retaining the app theme and existing event colors.

## wp8

- Default planner accent and launcher icon are Material Blue 700 (#1976D2);
  the fixed-color theme is the initial default rather than system wallpaper colors.
  Saved theme choices remain in effect.

- Choose the information panel's position in Settings → Week Planner:
  top right (default), top left, bottom right or bottom left.
- The app and weekly home-screen widget share the position. All seven
  equal-sized days remain in chronological order, starting on the chosen
  first day of the week. A blank panel can also be moved.
- The event list widget now opens Week Planner by default. Explicitly
  selected views are retained.
- Removed the nonfunctional app icon color setting and its Google Play
  warning when selecting a theme. Theme changes no longer switch launcher
  icon aliases; existing launcher icons and shortcuts are preserved.
- Added a dedicated Week Planner changelog and release-specific GitHub notes.

## wp7

- Updated the About website, source code and known-issues links to the
  Week Planner website and GitHub project.

## wp6

- Added independent information-panel settings for a live clock,
  current date, ISO week number and optional Open-Meteo weather.
- Added manual city/postal-code selection, Fahrenheit/Celsius,
  shared hourly weather caching and cached-reading labels.
- The weekly home-screen widget uses the same information preferences.

## wp5

- Moved the blank/Go to today panel to the top right in both views.

## wp4

- Moved the blank/Go to today panel to the top left in both views.

## wp3

- Replaced the summary with a simple optional Go to today shortcut.
- Added the matching resizable weekly home-screen widget.
- Made 24-hour time the default; improved the first-install calendar
  permission and CalDAV selection flow without overriding saved choices.
- Revised About links and retained upstream GPL attribution.

## wp2

- Made all seven day panels equal in size, with an optional weekly
  summary in the eighth panel.
- Added independent launcher branding and narrowly scoped recognition
  of Week Planner in Commons, avoiding inherited fake-app and support
  prompts.
- Added release signing checks and automated signed build/publication.

## wp1

- Initial seven-day, two-column, paper-style Week Planner view.
- Retained the existing event editor, calendar colors, week-start
  preference, swipe navigation and Android calendar synchronization.
