# Nomadus

**Nomadus is an Android reader for [Project N.O.M.A.D.](https://github.com/Crosstalk-Solutions/project-nomad).** Search your library over Wi-Fi and download articles and videos to take with you. You’ll need access to a running NOMAD server to get started.

> Fan-built and unofficial. Nomadus is independent of the Project N.O.M.A.D. team and has no official endorsement.

[![Latest release](docs/images/release-badge.svg)](https://github.com/zcat-app/Nomadus/releases/latest)
![Android 8.0+](docs/images/android-badge.svg)
[![GPL-3.0-or-later](docs/images/license-badge.svg)](LICENSE)

## Download and updates

| Install with | How to get Nomadus |
| --- | --- |
| **GitHub** | [Open the latest release](https://github.com/zcat-app/Nomadus/releases/latest) and download the `.apk` file under **Assets**. |
| **Obtainium** | Choose **Add app**, paste `https://github.com/zcat-app/Nomadus` and select GitHub as the source. |
| **F-Droid, Droid-ify or Neo Store** | [Add the zcat-app repository](https://zcat-app.github.io/fdroid/), refresh your app list and search for **Nomadus**. |

All three options use the same signed APK, so you can switch update sources without reinstalling.

| Library | Search | Article · Daylight | Maps · Night |
| :---: | :---: | :---: | :---: |
| <img src="docs/images/library.png" width="190" alt="Library with Continue reading and section shortcuts"> | <img src="docs/images/search.png" width="190" alt="Results for water across multiple sources"> | <img src="docs/images/article-daylight.png" width="190" alt="Downloaded Wikipedia article marked On this phone"> | <img src="docs/images/maps-night.png" width="190" alt="World map with place and coordinate search"> |

## Features

- **Search** across your library or within one section.
- **Read** Wikipedia, books and guides. Resume your last article from the library.
- **Watch** videos from your server or download them before leaving Wi-Fi.
- **Explore maps** by place name or coordinates and bookmark locations.
- **Compare medicine labels** by topic, or find a label by name or situation.
- **Organize bookmarks** into collections and transfer them between devices.

Choose **Original**, **Daylight** or **Night** in Settings. The interface supports **11 languages**. Library content stays in its original language.

English · Čeština · Español · Deutsch · Français · Русский · Português (Brasil) · ไทย · 日本語 · 简体中文 · 한국어

## Get started

1. Join the same Wi-Fi network as your NOMAD server.
2. Enter the server’s web address and tap **Connect**. Ask whoever set up NOMAD for the address.
3. Try searching for **water**. Results depend on the sources installed on your server.

[Open the illustrated user guide](docs/USER_GUIDE.md) for step-by-step instructions.

## Privacy and offline use

**Connected to NOMAD**, you can browse and search installed sources. Searches go to your server. Use a trusted network for unencrypted HTTP connections. Location access is optional.

**Away from NOMAD**, open **Saved → Downloads** to read articles or watch videos stored on your phone. A bookmark alone won’t save an offline copy.

**Uninstalling or clearing app storage removes local data.** [Export your bookmarks](docs/USER_GUIDE.md#move-bookmarks-to-another-phone) first. Keep the file private because it can include medicine names and locations. Downloads and reading history aren’t included.

<details>
<summary><strong>Verify APK authenticity</strong></summary>

The release package is `io.github.zcat_app.nomadus`. Run the following with Android SDK Build Tools, replacing the filename with your download.

```sh
apksigner verify --verbose --print-certs nomadus-0.1.0.apk
```

Check that verification succeeds and the **signing certificate SHA-256 digest** matches this fingerprint.

```text
a3cc41b0cb22c78367ebbd68a1982042e8762cc939f08e6b790f1df49b9a793a
```

To check file integrity, download all five assets from the same GitHub release into one directory and run `sha256sum -c SHA256SUMS`.

</details>

<details>
<summary><strong>Build from source</strong></summary>

Use JDK 21 and Android SDK Platform 37. Set `ANDROID_HOME` or define `sdk.dir` in `local.properties`. From the repository root, run the build and host checks in Bash.

```sh
./gradlew :app:assembleDebug
for check in app/checks/*.sh; do bash "$check" || exit 1; done
```

The debug APK is `app/build/outputs/apk/debug/app-debug.apk`. Its ID is `io.github.zcat_app.nomadus.debug`. Both builds appear as **Nomadus**.

[Development guide](AGENTS.md) · [Theme conventions](docs/themes.md)

</details>

## License, credits and contact

Nomadus is free software under the [GNU GPL version 3 or later](LICENSE) (`GPL-3.0-or-later`), distributed without warranty. Bundled libraries retain their own licenses and notices, including [MapLibre](app/src/main/vendor/maplibre-LICENSE.txt), [PMTiles](app/src/main/vendor/pmtiles-LICENSE.txt) and [fflate](app/src/main/vendor/fflate-LICENSE.txt).

[Report an issue](https://github.com/zcat-app/Nomadus/issues) · [Contact zcat-app on Bluesky](https://bsky.app/profile/zcat-app.bsky.social)
