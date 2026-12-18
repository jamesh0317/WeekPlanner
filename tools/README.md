# Release mirror

The maintainer runs this helper after the local signed APK is published. It checks the website's latest APK against the release archive and checksums, commits the corresponding source snapshot and tags it, then uploads and verifies the three release assets. It never accesses the signing key or mail credentials. Authentication is supplied separately by GitHub CLI. No GitHub Actions workflow is required.
