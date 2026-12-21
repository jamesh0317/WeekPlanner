# Building Week Planner

This directory contains the patches, upstream version information, and build
tools used to produce Week Planner's signed APKs. The complete corresponding
source is available in the adjacent [source directory](../source/) and in each
release's downloadable source archive.

## Requirements

- JDK 21
- Android SDK platform 36 and build-tools 36 or later
- Accepted Android SDK licenses
- Git, Bash, and standard GNU utilities
- Network access for Gradle dependencies and, when rebuilding from upstream,
  the pinned Fossify Git references

The Gradle wrapper selects the Gradle version required by the source.
Builds are normally performed on Linux. Other platforms may require equivalent
environment setup.

## Build from the corresponding source

From the repository root (or the root of an extracted source archive):

```bash
export JAVA_HOME=/usr/lib/jvm/java-21-openjdk-amd64
export ANDROID_HOME="$HOME/Android/Sdk"
export ANDROID_SDK_ROOT="$ANDROID_HOME"
export PATH="$JAVA_HOME/bin:$PATH"
cd source
./gradlew --no-daemon :app:testFossDebugUnitTest :app:assembleFossDebug
```

Adjust the JDK and SDK paths to match the local installation. The debug APK is
written under `app/build/outputs/apk/foss/debug/`. Its application ID is
`net.jadeinternet.weekplanner.debug`, separate from the signed release.

The patched Commons library is included in the source tree and configured as
a Gradle included build. No separately installed Commons artifact is required.

## Build from upstream patches

`UPSTREAM.txt` records the Calendar and Commons versions and commit identifiers
used for the release. The cumulative patches are:

- `weekplanner.patch` — Calendar modifications
- `commons.patch` — Commons modifications
- `planner-revision` — local release revision

From the build-kit directory:

```bash
TYPE=debug TAG="$(awk '$1 == "Calendar" {print $2}' UPSTREAM.txt)" \
    ./build-weekplanner.sh --build-only
```

The script fetches upstream tags into dedicated source caches, checks that the
patches apply, and builds an isolated source tree. It runs unit tests and
checks APK alignment, signature, application ID, and version before retaining
the candidate. The build-only mode does not publish a website or send mail.

Common environment overrides:

| Variable | Purpose |
| --- | --- |
| `JAVA_HOME` | JDK installation |
| `WEEKPLANNER_SDK` | Android SDK installation |
| `REPO`, `COMMONS_REPO` | Upstream Git caches |
| `BUILD_ROOT` | Retained build output |
| `LOG_DIR` | Build logs |
| `TAG` | Calendar release tag (use the value in UPSTREAM.txt) |
| `TYPE` | `debug` or `release` |
| `SIGNING_ENV` | Private signing configuration for release builds |

## Release signing

Release APKs use application ID `net.jadeinternet.weekplanner`. Independent
builders must use their own signing key. A release signed with a different key
cannot replace an existing official installation without uninstalling it first.
Export important local calendar data before removing an installation.

For a new independent key, for example:

```bash
mkdir -p "$HOME/keys"
umask 077
keytool -genkeypair -keystore "$HOME/keys/weekplanner-release.p12" \
    -storetype PKCS12 -alias weekplanner -keyalg RSA -keysize 3072 -validity 10000
cp signing.env.example "$HOME/.weekplanner-signing.env"
chmod 600 "$HOME/.weekplanner-signing.env"
```

Set the keystore path, alias, and passwords in the private environment file.
For PKCS12, use the same store and key password. Never commit the private key
or signing credentials to a repository or include them in an archive.

```bash
TAG="$(awk '$1 == "Calendar" {print $2}' UPSTREAM.txt)" \
    ./build-weekplanner.sh --build-only
```

The release build embeds the fingerprint of its signing certificate and checks
it at startup. The build script verifies the APK against the selected
certificate. Android's package signature enforcement remains the primary
protection against unauthorized in-place updates.

The version name is the upstream Calendar version followed by
`-wp<revision>`. The Android version code is the upstream version code
multiplied by 1000 plus the local revision (1–999).

## Testing

Run the included unit tests and verify changes on an Android device.
For planner and widget changes, test:

- All four information-panel positions and several week-start settings.
- Narrow, wide, short, and tall widgets, including busy days and overflow.
- Light and dark themes, custom calendar colors, and Android font scaling.
- Event editing, reminders, calendar permissions, and existing synchronization.
- Optional information-panel settings and weather enable/disable behavior.

The launcher controls widget placement and refresh timing. Behavior can vary
by device and launcher.

## Publication

The included script supports a separate maintainer publication mode, which
updates the website and retains an APK, corresponding GPL source archive,
and checksums. Publication requires a configured web root and signing
environment. The published script contains deployment defaults for the project;
independent builders should use build-only mode unless operating their own
distribution infrastructure. In particular, configure independent mail
settings or set `SEND_MAIL=0` before using publication mode.

Current and historical releases are available on the
[project release page](https://github.com/jamesh0317/WeekPlanner/releases).
See the exact release tag and archive when reproducing a specific version.

## Upstream updates

Review new Fossify releases, update pinned commits and rebase both patches
as necessary. Incompatible patches or a different required Commons version
must be resolved before building. Never force incompatible patches onto
changed upstream source. Increment the local revision for a release containing
local application changes and preserve the existing package ID and signing
identity when distributing updates.

See the [project changelog](../CHANGELOG.md) for differences from upstream.
