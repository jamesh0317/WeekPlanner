#!/usr/bin/env python3
"""Mirror a locally published Week Planner release to its public GitHub project."""
import argparse
import hashlib
import json
import os
import pathlib
import re
import shutil
import subprocess
import sys
import tarfile
import tempfile
import fcntl

P = pathlib.Path
HOME = P.home()
REPO = os.environ.get("WEEKPLANNER_GITHUB_REPO", "jamesh0317/WeekPlanner")
OUT = P(os.environ.get("OUT_ROOT", str(P("/var/www/weekplanner"))))
STATE_DIR = HOME / ".local/state/weekplanner-github"
STATE = STATE_DIR / "published.json"
MARKER = "Week Planner release repository\n"
KIT = ("README.md", "UPSTREAM.txt", "weekplanner.patch", "commons.patch",
       "planner-revision", "signing.env.example", "build-weekplanner.sh")
VERSION = re.compile(r"(\d+)\.(\d+)\.(\d+)-wp([1-9]\d{0,2})")
APK = re.compile(r"WeekPlanner-(\d+\.\d+\.\d+-wp[1-9]\d{0,2})-release\.apk")
# Only exact published GPL source and known build-kit files may enter the project.
# Even if a future build accidentally archives credentials, refuse common private formats.
PRIVATE = re.compile(r"(^|/)(\.git|\.gradle|\.idea|\.env(?:\..*)?|local\.properties|"
                     r"gradle\.properties\.local|keystore\.properties|"
                     r"[^/]*signing\.env|[^/]*\.msmtprc|id_rsa|id_ed25519|"
                     r"[^/]+\.(?:p12|pfx|jks|keystore|key|pem|apk))($|/)", re.I)

def say(message):
    print(message, flush=True)

def fail(message):
    raise RuntimeError(message)

def sha(path):
    h = hashlib.sha256()
    with path.open("rb") as f:
        for block in iter(lambda: f.read(1024 * 1024), b""):
            h.update(block)
    return h.hexdigest()

def read_json(path):
    return json.loads(path.read_text())

def write_json(path, data):
    path.write_text(json.dumps(data, indent=2, sort_keys=True) + "\n")

def run(*args, cwd=None, capture=False, check=True):
    env = dict(os.environ, GH_PROMPT_DISABLED="1", GIT_TERMINAL_PROMPT="0")
    return subprocess.run([str(a) for a in args], cwd=cwd, env=env,
                          check=check, text=True, stdout=subprocess.PIPE if capture else None,
                          stderr=subprocess.PIPE if capture else None)

def git(path, *args, capture=False, check=True):
    return run("git", *args, cwd=path, capture=capture, check=check)

def gh(*args, capture=False, check=True):
    return run("gh", *args, capture=capture, check=check)

def published():
    latest = OUT / "latest.apk"
    if not latest.is_file():
        fail(f"No website publication yet: {latest}")
    digest = sha(latest)
    for directory in sorted((OUT / "releases").glob("[0-9]*"), reverse=True):
        if not directory.is_dir():
            continue
        for apk in directory.glob("WeekPlanner-*-release.apk"):
            match = APK.fullmatch(apk.name)
            if not match or sha(apk) != digest:
                continue
            version = match[1]
            source = directory / f"WeekPlanner-{version}-source.tar.gz"
            sums = directory / "SHA256SUMS"
            if not source.is_file() or not sums.is_file():
                fail(f"Missing source/checksums beside {apk}")
            source_hash = sha(source)
            expected = f"{digest}  {apk.name}\n{source_hash}  {source.name}\n"
            if sums.read_text() != expected:
                fail(f"SHA256SUMS does not match the actual release: {directory}")
            manifest = {"version": version, "apk": apk.name, "apk_sha256": digest,
                        "source": source.name, "source_sha256": source_hash}
            return manifest, (apk, source, sums)
    fail("No complete release matches latest.apk. Finish your website publication first.")

def version_tuple(version):
    match = VERSION.fullmatch(version)
    if not match:
        fail(f"Invalid version: {version}")
    return tuple(map(int, match.groups()))

def extract_source(archive, root):
    """Do not execute archived scripts or unpack paths outside the snapshot."""
    src = root / "source"
    kit = root / "build-kit"
    src.mkdir()
    kit.mkdir()
    seen = set()
    with tarfile.open(archive, "r:gz") as tar:
        for item in tar:
            name = item.name
            while name.startswith("./"):
                name = name[2:]
            if name in ("", ".") and item.isdir():
                continue
            member = P(name)
            if member.is_absolute() or ".." in member.parts:
                fail(f"Unsafe source archive path: {name}")
            name = member.as_posix()
            if name in seen:
                fail(f"Duplicate archive member: {name}")
            seen.add(name)
            if not (item.isdir() or item.isfile()):
                fail(f"Unexpected non-regular archive member: {name}")
            if name == "source" and item.isdir():
                continue
            if name.startswith("source/"):
                if PRIVATE.search(name):
                    fail(f"Potential private or generated file in source archive: {name}")
                target = root / name
            elif name in KIT and item.isfile():
                target = kit / name
            else:
                fail(f"Unexpected item in source archive: {name}")
            if item.isdir():
                target.mkdir(parents=True, exist_ok=True)
            else:
                target.parent.mkdir(parents=True, exist_ok=True)
                with tar.extractfile(item) as stream, target.open("xb") as dest:
                    shutil.copyfileobj(stream, dest)
                target.chmod(0o755 if item.mode & 0o111 else 0o644)
    for name in KIT:
        if not (kit / name).is_file():
            fail(f"Source archive lacks {name}")
    if not (src / "LICENSE").is_file() or not (src / "weekplanner-commons/LICENSE").is_file():
        fail("Both upstream license files are required")
    # The signing template is public, never an actual environment file.
    for line in (kit / "signing.env.example").read_text().splitlines():
        if re.match(r"\s*export SIGNING_(?:STORE|KEY)_PASSWORD=", line):
            if "REPLACE_LOCALLY" not in line:
                fail("Signing template appears to include a populated password")
    patched = hashlib.sha256("".join(sha(kit / n) + "\n" for n in
                              ("weekplanner.patch", "commons.patch", "planner-revision")).encode()).hexdigest()
    if f"Patch SHA256 {patched}" not in (kit / "UPSTREAM.txt").read_text().splitlines():
        fail("Archive patch hash does not match UPSTREAM.txt")

def snapshot(manifest, files, temp):
    root = temp / "snapshot"
    root.mkdir()
    extract_source(files[1], root)
    props = dict(line.split("=", 1) for line in (root / "source/gradle.properties").read_text().splitlines()
                 if "=" in line and not line.lstrip().startswith("#"))
    rev = (root / "build-kit/planner-revision").read_text().strip()
    if props.get("APP_ID") != "net.jadeinternet.weekplanner" or props.get("WEEKPLANNER_REVISION") != rev:
        fail("Source package or planner revision does not match")
    if f"{props.get('VERSION_NAME')}-wp{rev}" != manifest["version"]:
        fail("Source version does not correspond to APK filename")
    shutil.copy2(root / "source/LICENSE", root / "LICENSE")
    write_json(root / "release.json", manifest)
    return root

README = """# Week Planner

A free, open-source Android calendar with a paper-style weekly layout. Inspired by
the week-at-a-glance organizers of the Palm era, built for modern Android.

- Seven equal day panels arranged in two columns.
- Calendar colors, event editing and existing Android calendar sync.
- Matching resizable weekly home-screen widget.
- Optional clock, current date, ISO week number and Open-Meteo weather.
- No donation nags; no new account or location permission for weather.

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
"""

CONTRIBUTING = """# Contributing to Week Planner

Please open a GitHub issue first if you have a bug report or significant feature
proposal. The key goal is a readable seven-day paper-style view, not feature bloat.

Include the Week Planner version, Android version and device model, steps to
reproduce, what you expected, and whether the problem also occurs in upstream
Fossify Calendar. Remove personal calendar events, account names, email
addresses and server credentials from screenshots and logs.

Release snapshots are generated from the maintainer's local build kit.
For code contributions, make changes in a separate branch and explain which
upstream version your patch targets. The maintainer will integrate accepted
changes into the canonical build patches rather than editing a released snapshot.
Original Fossify notices and GPL-3.0 terms must remain intact.

Please report security or privacy concerns without publishing keys or passwords.
"""

BUG = """---
name: Bug report
about: Report a problem in Week Planner
title: ""
labels: ""
assignees: ""
---
**Week Planner version / Android version / device**

**Steps to reproduce**

**Expected behavior**

**Actual behavior**

**Screenshots or logs (optional)**
Remove personal calendar data, account information, passwords and tokens.
"""

FEATURE = """---
name: Feature suggestion
about: Suggest an improvement
title: ""
labels: ""
assignees: ""
---
**What problem would this solve?**

**Describe the proposed feature**

**How would it fit the seven-day planner layout?**
"""

def install_project_files(root):
    (root / ".weekplanner-project").write_text(MARKER)
    (root / "README.md").write_text(README)
    (root / "CONTRIBUTING.md").write_text(CONTRIBUTING)
    (root / ".gitignore").write_text("*.apk\n*.jks\n*.keystore\n*.p12\n"
        ".env\n*.signing.env\nlocal.properties\n.gradle/\nbuild/\n")
    issues = root / ".github/ISSUE_TEMPLATE"
    issues.mkdir(parents=True)
    (issues / "bug_report.md").write_text(BUG)
    (issues / "feature_request.md").write_text(FEATURE)
    tools = root / "tools"
    tools.mkdir()
    shutil.copy2(P(__file__).resolve(), tools / "publish-weekplanner-github.py")
    (tools / "README.md").write_text(
        "# Release mirror\n\nThe maintainer runs this helper after the local signed APK is published. "
        "It checks the website's latest APK against the release archive and checksums, "
        "commits the corresponding source snapshot and tags it, then uploads and verifies "
        "the three release assets. It never accesses the signing key or mail credentials. "
        "Authentication is supplied separately by GitHub CLI. No GitHub Actions workflow is required.\n"
    )

def prepare(directory, manifest, files, temp):
    directory = directory.expanduser().absolute()
    if directory.exists():
        fail(f"Destination already exists; choose a new empty folder: {directory}")
    root = snapshot(manifest, files, temp)
    install_project_files(root)
    directory.parent.mkdir(parents=True, exist_ok=True)
    shutil.copytree(root, directory)
    git(directory, "init", "-b", "main")
    git(directory, "add", "-f", "--", ".")
    say(f"Prepared public repository: {directory}")
    say("Review staged files and commit before pushing. No GitHub write was performed.")

def release_info(tag, required=True):
    result = gh("release", "view", tag, "--repo", REPO, "--json",
                "isDraft,assets,url,tagName", capture=True, check=False)
    if result.returncode:
        if required:
            fail(f"Cannot read GitHub release {tag}")
        return None
    return json.loads(result.stdout)

def push_snapshot(manifest, files, temp, tag):
    project = json.loads(gh("repo", "view", REPO, "--json",
                           "nameWithOwner,isPrivate,isArchived,defaultBranchRef",
                           capture=True).stdout)
    if project["nameWithOwner"].lower() != REPO.lower() or project["isPrivate"] or project["isArchived"]:
        fail("Refusing to sync: expected the configured active public Week Planner repository")
    if project["defaultBranchRef"]["name"] != "main":
        fail("Expected main as the default branch")
    remote = temp / "remote"
    run("git", "clone", "--branch", "main", "--", f"https://github.com/{REPO}.git", remote)
    if (remote / ".weekplanner-project").read_text() != MARKER:
        fail("Repository project marker does not match")
    previous = read_json(remote / "release.json")
    if version_tuple(previous["version"]) > version_tuple(manifest["version"]):
        fail("Website release is older than GitHub main; refusing to roll back source")
    # Never force-push a tag or branch. Reuse an existing tag only if the original
    # snapshot has precisely the same artifact checksums.
    exists = git(remote, "rev-parse", "--verify", f"refs/tags/{tag}^{{commit}}", capture=True, check=False)
    if exists.returncode == 0:
        tagged = json.loads(git(remote, "show", f"refs/tags/{tag}:release.json", capture=True).stdout)
        if tagged != manifest:
            fail(f"GitHub tag {tag} already identifies different artifacts. Manual review needed.")
        return
    if previous["version"] == manifest["version"] and previous != manifest:
        fail("GitHub main has different artifacts for this same version. Do not replace a release.")
    new = snapshot(manifest, files, temp)
    for name in ("source", "build-kit"):
        target = remote / name
        if target.is_symlink() or not target.is_dir():
            fail(f"Unexpected repository layout: {name}")
        shutil.rmtree(target)
        shutil.copytree(new / name, target)
    for name in ("LICENSE", "release.json"):
        target = remote / name
        if target.is_symlink():
            fail(f"Unexpected symbolic link: {name}")
        shutil.copy2(new / name, target)
    git(remote, "add", "-f", "--", "source", "build-kit", "LICENSE", "release.json")
    if git(remote, "diff", "--cached", "--quiet", check=False).returncode:
        who = json.loads(gh("api", "user", capture=True).stdout)
        git(remote, "-c", "user.name=Week Planner Release",
            "-c", f"user.email={who['id']}+{who['login']}@users.noreply.github.com",
            "commit", "-m", f"Release source snapshot {manifest['version']}")
    git(remote, "tag", tag)
    git(remote, "push", "--atomic", "origin", "HEAD:refs/heads/main", f"refs/tags/{tag}")

def mirror(manifest, files, temp, tag):
    info = release_info(tag, required=False)
    if info is None:
        gh("release", "create", tag, "--repo", REPO, "--draft", "--verify-tag",
           "--title", f"Week Planner {manifest['version']}", "--notes",
           "Signed Debian-server build. Includes the exact matching GPL source archive "
           "and SHA-256 checksums. Website: https://weekplanner.jadeinternet.net/")
        info = release_info(tag)
    if info["tagName"] != tag:
        fail("Unexpected release tag")
    assets = {a["name"]: a for a in info["assets"]}
    if set(assets) - {path.name for path in files}:
        fail("Unexpected assets on existing release; manual review needed")
    for path in files:
        if path.name not in assets:
            if not info["isDraft"]:
                fail(f"Published release is missing {path.name}; manual review needed")
            gh("release", "upload", tag, path, "--repo", REPO)
    # Never clobber an existing asset. Download and verify all three bytes
    # before exposing a draft. A failed upload leaves the draft retryable.
    verify = temp / "verify"
    verify.mkdir()
    for path in files:
        downloaded = verify / path.name
        gh("release", "download", tag, "--repo", REPO,
           "--pattern", path.name, "--dir", verify)
        if sha(downloaded) != sha(path):
            fail(f"Remote asset differs: {path.name}. No overwrite performed.")
    if info["isDraft"]:
        gh("release", "edit", tag, "--repo", REPO, "--draft=false", "--latest")
        info = release_info(tag)
        if info["isDraft"]:
            fail("Release remains a draft")
    return info["url"]

def main():
    parser = argparse.ArgumentParser(description=__doc__)
    group = parser.add_mutually_exclusive_group(required=True)
    group.add_argument("--prepare", type=P, metavar="DIRECTORY", help="Prepare a fresh public Git repository from the published website release; no network writes.")
    group.add_argument("--publish", action="store_true", help="Synchronize GitHub with the website's current release.")
    parser.add_argument("--recheck", action="store_true", help="Re-verify all existing remote assets even if already synchronized.")
    args = parser.parse_args()
    if not re.fullmatch(r"[A-Za-z0-9-]+/[A-Za-z0-9_.-]+", REPO):
        fail("WEEKPLANNER_GITHUB_REPO must be OWNER/REPO")
    os.umask(0o077)
    STATE_DIR.mkdir(parents=True, exist_ok=True)
    with (STATE_DIR / "lock").open("a") as lock:
        try:
            fcntl.flock(lock, fcntl.LOCK_EX | fcntl.LOCK_NB)
        except BlockingIOError:
            fail("Another GitHub sync is running")
        manifest, files = published()
        say(f"Verified website release: {manifest['version']}")
        with tempfile.TemporaryDirectory(prefix="weekplanner-github-") as folder:
            temp = P(folder)
            if args.prepare:
                prepare(args.prepare, manifest, files, temp)
                return
            stamp = {"repo": REPO, **manifest}
            if not args.recheck and STATE.is_file() and read_json(STATE) == stamp:
                say("GitHub already synchronized — no upload needed")
                return
            tag = f"v{manifest['version']}"
            push_snapshot(manifest, files, temp, tag)
            url = mirror(manifest, files, temp, tag)
            pending = STATE_DIR / "published.tmp"
            write_json(pending, stamp)
            os.replace(pending, STATE)
            say(f"GitHub release verified: {url}")

if __name__ == "__main__":
    try:
        main()
    except (OSError, ValueError, RuntimeError, subprocess.CalledProcessError, tarfile.TarError) as exc:
        print(f"GitHub sync failed: {exc}", file=sys.stderr)
        sys.exit(1)
