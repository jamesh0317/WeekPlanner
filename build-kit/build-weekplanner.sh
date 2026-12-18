#!/usr/bin/env bash
# Build Week Planner from verified Fossify tags + two local GPL patches.
# Build-only by default; --publish enables website and email.
set -Eeuo pipefail
umask 077
shopt -s nullglob
here=$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")" && pwd)
PUBLISH=0
FORCE=0
for arg in "$@"; do
    case "$arg" in
        --publish) PUBLISH=1 ;;
        --build-only) PUBLISH=0 ;;
        --force) FORCE=1 ;;
        *) echo "Usage: $0 [--build-only|--publish] [--force]" >&2; exit 2 ;;
    esac
done

TYPE=${TYPE:-release}
REPO=${REPO:-$HOME/src/FossifyCalendar}
COMMONS_REPO=${COMMONS_REPO:-$HOME/src/FossifyCommons}
OUT_ROOT=${OUT_ROOT:-/var/www/weekplanner}
BUILD_ROOT=${BUILD_ROOT:-$HOME/weekplanner-builds}
LOG_DIR=${LOG_DIR:-$HOME/weekplanner-build-logs}
BASE_URL=${BASE_URL:-https://weekplanner.jadeinternet.net}
BASE_URL=${BASE_URL%/}
MAIL_FROM=${MAIL_FROM:-cabin@auntjoemammascabin.org}
MAIL_TO=${MAIL_TO:-james@auntjoemammascabin.org}
MAIL_ACCOUNT=${MAIL_ACCOUNT:-zoho-cabin-ajc}
SEND_MAIL=${SEND_MAIL:-1}
ENABLE_ISSO=${ENABLE_ISSO:-0}
SIGNING_ENV=${SIGNING_ENV:-$HOME/.weekplanner-signing.env}
CALENDAR_URL=https://github.com/FossifyOrg/Calendar.git
COMMONS_URL=https://github.com/FossifyOrg/Commons.git
COMMONS_TAG=7.1.3
COMMONS_COMMIT=227e7d3cdea2343679eb0863bb597fc7a9200b4d
APP_ID=net.jadeinternet.weekplanner
export ANDROID_HOME="${WEEKPLANNER_SDK:-$HOME/Android/Sdk}"
export ANDROID_SDK_ROOT="$ANDROID_HOME"
export JAVA_HOME=${JAVA_HOME:-/usr/lib/jvm/java-21-openjdk-amd64}
export PATH="$JAVA_HOME/bin:$ANDROID_HOME/platform-tools:$PATH"

die(){ printf '[!] %s\n' "$*" >&2; exit 1; }
note(){ printf '[*] %s\n' "$*"; }
section(){ printf '\n==== %s ====\n' "$*"; }
[[ $TYPE == release || $TYPE == debug ]] || die 'TYPE must be release or debug'
[[ $PUBLISH == 0 || $TYPE == release ]] || die 'Publishing debug APKs is disabled'
[[ $ENABLE_ISSO == 0 || $ENABLE_ISSO == 1 ]] || die "ENABLE_ISSO must be 0 or 1"
[[ $BASE_URL =~ ^https://[A-Za-z0-9.-]+(:[0-9]+)?(/[A-Za-z0-9._/-]*)?$ ]] || die 'BASE_URL must be an HTTPS URL'
for f in weekplanner.patch commons.patch planner-revision README.md signing.env.example; do
    [[ -f "$here/$f" ]] || die "Missing build-kit file $f"
done
mkdir -p "$BUILD_ROOT" "$LOG_DIR"
STAMP=$(date -u +%Y%m%d-%H%M%S)
LOG=$(mktemp "$LOG_DIR/build-$STAMP-XXXXXX.log")
exec 9>"$LOG_DIR/.build.lock"
flock -n 9 || die 'Another Week Planner build is running'
trap 'printf "[!] Failed at line %s — see %s\n" "$LINENO" "$LOG" >&2' ERR
exec > >(tee -a "$LOG") 2>&1

section Preflight
for c in git tar sha256sum sort awk sed flock mktemp; do command -v "$c" >/dev/null || die "Missing command: $c"; done
[[ -x "$JAVA_HOME/bin/javac" ]] || die "JDK not found: $JAVA_HOME"
[[ -f "$ANDROID_HOME/platforms/android-36/android.jar" ]] || die "Android SDK platform 36 is required in $ANDROID_HOME (set WEEKPLANNER_SDK to override)"
BT_DIR=$(printf '%s\n' "$ANDROID_HOME"/build-tools/* | sort -V | tail -n1)
APKSIGNER="$BT_DIR/apksigner"
AAPT="$BT_DIR/aapt2"
ZIPALIGN="$BT_DIR/zipalign"
[[ -x "$APKSIGNER" && -x "$AAPT" && -x "$ZIPALIGN" ]] || die 'Install Android build-tools 36 (or later)'
EXPECTED_SIGNER=debug
if [[ $TYPE == release ]]; then
    if [[ -f "$SIGNING_ENV" ]]; then
        mode=$(stat -c '%a' "$SIGNING_ENV")
        (( (8#$mode & 077) == 0 )) || die "chmod 600 $SIGNING_ENV"
        # This file must be a trusted, locally owned shell environment file.
        source "$SIGNING_ENV"
    fi
    : "${SIGNING_STORE_FILE:?Set SIGNING_STORE_FILE in your private signing environment}"
    : "${SIGNING_KEY_ALIAS:?Set SIGNING_KEY_ALIAS}"
    : "${SIGNING_STORE_PASSWORD:?Set SIGNING_STORE_PASSWORD}"
    : "${SIGNING_KEY_PASSWORD:?Set SIGNING_KEY_PASSWORD}"
    export SIGNING_STORE_FILE SIGNING_KEY_ALIAS SIGNING_STORE_PASSWORD SIGNING_KEY_PASSWORD
    SIGNING_STORE_FILE=$(realpath -- "$SIGNING_STORE_FILE")
    [[ -f "$SIGNING_STORE_FILE" ]] || die 'Signing keystore not found'
    EXPECTED_SIGNER=$("$JAVA_HOME/bin/keytool" -exportcert -keystore "$SIGNING_STORE_FILE" \
      -alias "$SIGNING_KEY_ALIAS" -storepass:env SIGNING_STORE_PASSWORD | sha256sum | awk '{print $1}')
    [[ $EXPECTED_SIGNER =~ ^[a-f0-9]{64}$ ]] || die 'Could not determine signing certificate'
else
    unset SIGNING_STORE_FILE SIGNING_KEY_ALIAS SIGNING_STORE_PASSWORD SIGNING_KEY_PASSWORD
fi

# Never checkout/reset a user's existing source tree. Fetch tags only, then archive
# a chosen commit into a fresh build directory.
fetch_repo(){
    local url=$1 repo=$2
    if [[ ! -e "$repo" ]]; then
        mkdir -p "$(dirname -- "$repo")"
        git clone --no-checkout "$url" "$repo"
    fi
    git -C "$repo" rev-parse --is-inside-work-tree >/dev/null
    [[ $(git -C "$repo" remote get-url origin) == "$url" ]] || die "Unexpected origin for $repo; use a clean dedicated checkout of $url"
    git -C "$repo" fetch --tags origin
}

section 'Check stable upstream release'
fetch_repo "$CALENDAR_URL" "$REPO"
fetch_repo "$COMMONS_URL" "$COMMONS_REPO"
if [[ -n ${TAG:-} ]]; then
    REMOTE_TAG=$TAG
else
    REMOTE_TAG=$(git -C "$REPO" tag --list | awk '/^v?[0-9]+\.[0-9]+\.[0-9]+$/ { t=$0; sub(/^v/,"",t); print t "\t" $0 }' | sort -t $'\t' -k1,1V | tail -n1 | cut -f2)
fi
[[ $REMOTE_TAG =~ ^v?[0-9]+\.[0-9]+\.[0-9]+$ ]] || die 'No stable release tag found'
REMOTE_COMMIT=$(git -C "$REPO" rev-parse "refs/tags/$REMOTE_TAG^{commit}")
FOUND_COMMONS=$(git -C "$COMMONS_REPO" rev-parse "refs/tags/$COMMONS_TAG^{commit}")
[[ "$FOUND_COMMONS" == "$COMMONS_COMMIT" ]] || die 'Pinned Commons tag changed; review before building'
PATCH_HASH=$(sha256sum "$here/weekplanner.patch" "$here/commons.patch" "$here/planner-revision" | awk '{print $1}' | sha256sum | awk '{print $1}')
CURRENT="$REMOTE_TAG:$REMOTE_COMMIT:$COMMONS_TAG:$COMMONS_COMMIT:$PATCH_HASH:$EXPECTED_SIGNER:$TYPE"
STATE_FILE="$OUT_ROOT/.last_weekplanner_build"
note "Calendar $REMOTE_TAG ($REMOTE_COMMIT)"
note "Commons $COMMONS_TAG ($COMMONS_COMMIT)"
if [[ $PUBLISH == 1 && $FORCE == 0 && -s "$STATE_FILE" && -s "$OUT_ROOT/latest.apk" && -s "$OUT_ROOT/index.html" && $(cat "$STATE_FILE") == "$CURRENT" ]]; then
    note 'No new upstream release, patch or signing change — skipping build'
    exit 0
fi

section 'Prepare isolated patched source'
WORK=$(mktemp -d "$BUILD_ROOT/work-$STAMP-XXXXXX")
cleanup(){ if [[ ${KEEP_BUILD:-0} == 1 ]]; then note "Work retained: $WORK"; else rm -rf -- "$WORK"; fi; }
trap cleanup EXIT
SRC="$WORK/source"
mkdir -p "$SRC/weekplanner-commons"
git -C "$REPO" archive "$REMOTE_COMMIT" | tar -xf - -C "$SRC"
git -C "$COMMONS_REPO" archive "$COMMONS_COMMIT" | tar -xf - -C "$SRC/weekplanner-commons"
grep -Eq '^[[:space:]]*commons[[:space:]]*=[[:space:]]*"7\.1\.3"[[:space:]]*$' "$SRC/gradle/libs.versions.toml" || die 'Upstream Commons version changed — update both pinned sources and rebase patches'
(cd "$SRC"; git apply --check "$here/weekplanner.patch"; git apply "$here/weekplanner.patch")
(cd "$SRC/weekplanner-commons"; git apply --check "$here/commons.patch"; git apply "$here/commons.patch")
REV=$(cat "$here/planner-revision")
[[ $REV =~ ^[1-9][0-9]{0,2}$ ]] || die 'Invalid local planner revision'
# Preserve the release tag's upstream VERSION_NAME and VERSION_CODE rather
# than baking those changing strings into a patch hunk.
grep -Fqx 'APP_ID=org.fossify.calendar' "$SRC/gradle.properties" || die 'Unexpected upstream application ID'
! grep -q '^WEEKPLANNER_REVISION=' "$SRC/gradle.properties" || die 'Unexpected existing revision property'
sed -i 's/^APP_ID=org\.fossify\.calendar$/APP_ID=net.jadeinternet.weekplanner/' "$SRC/gradle.properties"
printf '\nWEEKPLANNER_REVISION=%s\n' "$REV" >> "$SRC/gradle.properties"
for tool_version in gradlePlugins-agp ksp; do
    calendar_tool=$(grep -E "^$tool_version[[:space:]]*=" "$SRC/gradle/libs.versions.toml" | sed -E 's/^[^=]*=[[:space:]]*"([^"]+)".*/\1/')
    commons_tool=$(grep -E "^$tool_version[[:space:]]*=" "$SRC/weekplanner-commons/gradle/libs.versions.toml" | sed -E 's/^[^=]*=[[:space:]]*"([^"]+)".*/\1/')
    [[ -n "$calendar_tool" && "$calendar_tool" == "$commons_tool" ]] || die "Calendar and Commons toolchains differ ($tool_version); review the patches"
done
UP_CODE=$(sed -n 's/^VERSION_CODE=//p' "$SRC/gradle.properties")
UP_NAME=$(sed -n 's/^VERSION_NAME=//p' "$SRC/gradle.properties")
[[ $REV =~ ^[1-9][0-9]{0,2}$ && $UP_CODE =~ ^[1-9][0-9]*$ && $UP_NAME =~ ^[0-9]+\.[0-9]+\.[0-9]+$ ]] || die 'Invalid patched version metadata'
VER_NAME="$UP_NAME-wp$REV"
VER_CODE=$(( UP_CODE * 1000 + REV ))
(( VER_CODE <= 2100000000 )) || die 'Android versionCode overflow'
FINAL="WeekPlanner-$VER_NAME-$TYPE.apk"
SOURCE_NAME="WeekPlanner-$VER_NAME-source.tar.gz"
# Capture exact GPL corresponding source and build instructions BEFORE Gradle
# creates caches, local settings or any signing material.
mkdir -p "$WORK/source-kit"
cp "$here"/{weekplanner.patch,commons.patch,planner-revision,README.md,signing.env.example,build-weekplanner.sh} "$WORK/source-kit/"
printf 'Calendar %s %s\nCommons %s %s\nPatch SHA256 %s\n' "$REMOTE_TAG" "$REMOTE_COMMIT" "$COMMONS_TAG" "$COMMONS_COMMIT" "$PATCH_HASH" > "$WORK/source-kit/UPSTREAM.txt"
tar -czf "$WORK/$SOURCE_NAME" -C "$WORK" source -C "$WORK/source-kit" .
test -s "$WORK/$SOURCE_NAME"
tar -tzf "$WORK/$SOURCE_NAME" >/dev/null

section "Gradle build (foss / $TYPE)"
if [[ $TYPE == release ]]; then
    TASK=:app:assembleFossRelease
else
    TASK=:app:assembleFossDebug
fi
(cd "$SRC"; ./gradlew --no-daemon --console=plain :app:testFossDebugUnitTest "$TASK")
APK_DIR="$SRC/app/build/outputs/apk/foss/$TYPE"
apks=("$APK_DIR"/*.apk)
(( ${#apks[@]} == 1 )) || die "Expected exactly one APK in $APK_DIR"
APK=${apks[0]}

section 'Verify APK'
CERT_REPORT=$("$APKSIGNER" verify --verbose --print-certs "$APK")
printf '%s\n' "$CERT_REPORT"
COUNT=$(sed -n 's/^Number of signers: //p' <<<"$CERT_REPORT")
SIGNER=$(sed -n 's/^Signer #1 certificate SHA-256 digest: //p' <<<"$CERT_REPORT")
[[ $COUNT == 1 && $SIGNER =~ ^[A-Fa-f0-9]{64}$ ]] || die 'Expected one APK signer'
SIGNER=${SIGNER,,}
if [[ $TYPE == release ]]; then
    [[ "$SIGNER" == "$EXPECTED_SIGNER" ]] || die 'APK not signed by configured key'
fi
# AGP aligns and signs the APK in the same build. Do not sign it a second time.
"$ZIPALIGN" -c -P 16 4 "$APK"
BADGING=$("$AAPT" dump badging "$APK")
ACTUAL_ID=$(sed -n "s/^package: name='\([^']*\)'.*/\1/p" <<<"$BADGING")
ACTUAL_CODE=$(sed -n "s/^package: .*versionCode='\([^']*\)'.*/\1/p" <<<"$BADGING")
ACTUAL_NAME=$(sed -n "s/^package: .*versionName='\([^']*\)'.*/\1/p" <<<"$BADGING")
EXPECTED_ID=$APP_ID
[[ $TYPE == release ]] || EXPECTED_ID="$APP_ID.debug"
[[ "$ACTUAL_ID" == "$EXPECTED_ID" && "$ACTUAL_CODE" == "$VER_CODE" && "$ACTUAL_NAME" == "$VER_NAME" ]] || die 'APK package ID or version differs from expected'
note "$ACTUAL_ID $ACTUAL_NAME ($ACTUAL_CODE)"
SHA=$(sha256sum "$APK" | awk '{print $1}')
SIZE=$(stat -c%s "$APK")
SOURCE_SHA=$(sha256sum "$WORK/$SOURCE_NAME" | awk '{print $1}')

# Keep a private, verified candidate for phone testing even if a publish fails.
LOCAL_DIR="$BUILD_ROOT/$STAMP-$VER_NAME-$TYPE"
[[ ! -e "$LOCAL_DIR" ]] || die "Output already exists: $LOCAL_DIR"
mkdir -p "$LOCAL_DIR"
install -m 600 "$APK" "$LOCAL_DIR/$FINAL"
install -m 600 "$WORK/$SOURCE_NAME" "$LOCAL_DIR/$SOURCE_NAME"
printf '%s  %s\n%s  %s\n' "$SHA" "$FINAL" "$SOURCE_SHA" "$SOURCE_NAME" > "$LOCAL_DIR/SHA256SUMS"
printf '%s\n' "$CERT_REPORT" > "$LOCAL_DIR/signature.txt"
note "Verified build: $LOCAL_DIR/$FINAL"
if [[ $PUBLISH == 0 ]]; then
    note 'Build-only: no page, published file, state or email changed.'
    exit 0
fi

section 'Publish'
# An existing public APK establishes the permitted signing identity and update floor.
if [[ -f "$OUT_ROOT/latest.apk" ]]; then
    OLD_CERT=$("$APKSIGNER" verify --print-certs "$OUT_ROOT/latest.apk" | sed -n 's/^Signer #1 certificate SHA-256 digest: //p')
    [[ ${OLD_CERT,,} == "$SIGNER" ]] || die 'Published APK uses a different signing key — refusing to replace it'
    OLD_BADGING=$("$AAPT" dump badging "$OUT_ROOT/latest.apk")
    OLD_ID=$(sed -n "s/^package: name='\([^']*\)'.*/\1/p" <<<"$OLD_BADGING")
    OLD_CODE=$(sed -n "s/^package: .*versionCode='\([^']*\)'.*/\1/p" <<<"$OLD_BADGING")
    [[ "$OLD_ID" == "$APP_ID" && $OLD_CODE =~ ^[0-9]+$ ]] || die 'Existing latest.apk is not a Week Planner release'
    (( VER_CODE > OLD_CODE )) || die 'Refusing to publish equal or lower Android versionCode; bump WEEKPLANNER_REVISION for patch-only changes'
fi
install -d -m 755 "$OUT_ROOT" "$OUT_ROOT/releases"
PUB_DIR="$OUT_ROOT/releases/$STAMP"
[[ ! -e "$PUB_DIR" ]] || die "Release directory exists: $PUB_DIR"
STAGE=$(mktemp -d "$OUT_ROOT/releases/.pending-$STAMP-XXXXXX")
chmod 755 "$STAGE"
install -m 644 "$LOCAL_DIR/$FINAL" "$STAGE/$FINAL"
install -m 644 "$LOCAL_DIR/$SOURCE_NAME" "$STAGE/$SOURCE_NAME"
install -m 644 "$LOCAL_DIR/SHA256SUMS" "$STAGE/SHA256SUMS"
DATETIME=$(date -u +'%Y-%m-%d %H:%M:%S UTC')
PAGE=$(mktemp "$OUT_ROOT/.index-XXXXXX")
LATEST=$(mktemp "$OUT_ROOT/.latest-XXXXXX")
STATE=$(mktemp "$OUT_ROOT/.state-XXXXXX")
ISSO_META=''
ISSO_SECTION=''
if [[ $ENABLE_ISSO == 1 ]]; then
    ISSO_META='<meta content="/weekplanner/index.html" name="isso-id">'
    ISSO_SECTION="<section id=\"isso-thread\" data-title=\"Jade Internet - Week Planner Builds\"></section>
<script data-isso=\"$BASE_URL/isso/\" src=\"$BASE_URL/isso/js/embed.min.js\"></script>"
fi
cat > "$PAGE" <<HTML
<!doctype html>
<html lang="en">
<head>
<meta charset="utf-8">
<meta name="viewport" content="width=device-width, initial-scale=1">
$ISSO_META
<title>Jade Internet - Week Planner Builds</title>
<meta name="description" content="Independent, self-built Week Planner Android releases based on Fossify Calendar.">
<link rel="canonical" href="$BASE_URL/">
<style>
body { font-family: system-ui, sans-serif; max-width: 48rem; margin: 2rem auto; padding: 0 1rem; }
a { color: inherit; } code { overflow-wrap: anywhere; } li { margin: .5rem 0; }
</style>
</head>
<body>
<h1>Jade Internet Design Ltd.</h1>
<hr>
<h2>Week Planner</h2>
<p><a href="https://github.com/jamesh0317/WeekPlanner">GitHub — source code and issues</a> &bull; <a href="https://github.com/jamesh0317/WeekPlanner/releases">GitHub Releases</a></p>
<p>Independent GPL-3.0 fork of <a href="https://github.com/FossifyOrg/Calendar">Fossify Calendar</a> and <a href="https://github.com/FossifyOrg/Commons">Fossify Commons</a>. Not an official Fossify release.</p>
<p>A seven-day, two-column calendar with a customizable information panel (Go to today, live clock, date, week number and optional weather) and a matching resizable weekly home-screen widget. Compatible with Android's calendar provider and existing DAVx⁵ synchronization.</p>
<p>Version: <strong>$VER_NAME</strong> &mdash; Built <strong>$DATETIME</strong></p>
<ul>
<li><a href="$BASE_URL/releases/$STAMP/$FINAL">$FINAL</a> ($(( SIZE / 1024 / 1024 )) MB)</li>
<li><a href="$BASE_URL/latest.apk">Latest APK</a></li>
<li><a href="$BASE_URL/releases/$STAMP/$SOURCE_NAME">Corresponding GPL source and build patches</a></li>
<li><a href="$BASE_URL/releases/$STAMP/SHA256SUMS">SHA-256 checksums</a></li>
</ul>
<p>APK SHA-256: <code>$SHA</code></p>
<p>Signing certificate SHA-256: <code>$SIGNER</code></p>
<h3 id="privacy">Calendar data</h3>
<p>Week Planner uses the device's Android calendar provider. DAVx⁵, when installed and configured, handles account synchronization. The fork does not add a calendar synchronization service. Upstream optional functionality, including holiday data, remains available.</p>
<p>Weather is off by default. If enabled, manual city or postal-code searches and selected city coordinates are sent to <a href="https://open-meteo.com/">Open-Meteo</a>; the app does not request device location or send calendar contents for weather. Weather data are cached locally for one hour and older readings are labeled cached. Disable weather to stop scheduled requests. Weather data by <a href="https://open-meteo.com/en/license">Open-Meteo</a>; geocoding by <a href="https://www.geonames.org/">GeoNames</a>. The free weather API is intended for non-commercial use (<a href="https://open-meteo.com/en/terms">terms</a>).</p>
<hr>

$ISSO_SECTION
<p>Scripted and built in the Northern Appalachians by <strong><a href="mailto:james@jadeinternet.net">James Hall</a></strong>.</p>
<p><a href="https://termux.jadeinternet.net">Termux</a> &bull; <a href="https://onedrive.jadeinternet.net">OneDrive</a> &bull; <a href="https://moons.jadeinternet.net">Full Moon</a> &bull; <a href="https://recipes.jadeinternet.net">Recipes</a></p>
</body>
</html>
HTML
install -m 644 "$LOCAL_DIR/$FINAL" "$LATEST"
chmod 644 "$PAGE"
printf '%s\n' "$CURRENT" > "$STATE"
chmod 600 "$STATE"
# Publish immutable release files first, then replace each pointer atomically.
mv -- "$STAGE" "$PUB_DIR"
mv -f -- "$LATEST" "$OUT_ROOT/latest.apk"
mv -f -- "$PAGE" "$OUT_ROOT/index.html"
mv -f -- "$STATE" "$STATE_FILE"
note "Published $BASE_URL/releases/$STAMP/$FINAL"

section 'Email notification'
if [[ $SEND_MAIL == 1 ]]; then
    if command -v msmtp >/dev/null; then
        {
            printf 'From: Cabin <%s>\nTo: %s\nSubject: Week Planner %s ready\n' "$MAIL_FROM" "$MAIL_TO" "$VER_NAME"
            printf 'MIME-Version: 1.0\nContent-Type: text/plain; charset=UTF-8\n\n'
            printf 'Week Planner build summary\n\nVersion: %s\nUpstream: %s\nAPK: %s/latest.apk\nSource: %s/releases/%s/%s\nSHA256: %s\nPage: %s/\n' "$VER_NAME" "$REMOTE_TAG" "$BASE_URL" "$BASE_URL" "$STAMP" "$SOURCE_NAME" "$SHA" "$BASE_URL"
        } | msmtp -a "$MAIL_ACCOUNT" "$MAIL_TO" && note 'Email sent' || note 'Email failed (non-fatal; release already published)'
    else
        note 'msmtp not installed (release already published)'
    fi
fi
section Done
