# Mosaic - Android TV client for Jellyfin

Mosaic is an independently maintained personal Android TV client for Jellyfin, derived from
[Wholphin](https://github.com/damontecres/Wholphin). It is publicly accessible but does not
offer guaranteed public support.

## What Mosaic adds

Mosaic extends the Jellyfin experience with optional Seerr-backed requests, acquisition awareness,
and library-availability features. See the [Mosaic feature catalog](docs/MOSAIC_FEATURES.md) for
what is implemented and what is planned.

## Installation

Install the Stable APK from [GitHub Releases](https://github.com/constbogdan/Mosaic/releases/latest).
The [`develop` release](https://github.com/constbogdan/Mosaic/releases/tag/develop) provides
testing builds. The app can check for updates, which are installed through Android's installer.
See the [user guide](docs/USER_GUIDE.md) for channels, sideloading and update details. Mosaic is not
currently distributed through an app store.

## Compatibility

Compatibility depends on the device, Jellyfin version and enabled features; consult the
[user guide](docs/USER_GUIDE.md). Optional Seerr integration requires an appropriately configured
Seerr server.

## Development and attribution

The [developer guide](DEVELOPMENT.md) and [documentation index](docs/README.md) describe the
project and its maintenance. Mosaic builds on the work of Wholphin and its contributors; see
the [license](LICENSE) and bundled third-party notices for applicable terms.
