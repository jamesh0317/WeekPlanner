# Release tooling

The GitHub release mirror synchronizes the project's public repository and
release assets with the signed release published on the project website.

It verifies the current APK and corresponding source archive against
SHA-256 checksums, creates a matching source snapshot and tag, and uploads
the release assets. Existing release assets and tags are not overwritten.
Authentication is supplied by the GitHub CLI; the helper does not need the
APK signing key or mail credentials.

The maintainer's automated build invokes the mirror after publication.
Independent developers do not need this helper to compile the Android app.
See [build instructions](../build-kit/README.md).
