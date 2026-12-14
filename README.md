# Nomadus

> **Community project** — Nomadus is an unofficial Android app built by fans for the Project N.O.M.A.D. community. It is independent of the project team and has no official endorsement.

**Nomadus** is a native Android reader for a NOMAD server. Search your local library from your phone, open a Wikipedia article, watch a video, or save a place on the map. Download articles and videos before you leave the server’s Wi-Fi.

**Android 8.0+ · 11 interface languages · 3 themes**

[Step-by-step user guide](docs/USER_GUIDE.md) · [Build the reader](#build-the-reader)

| Library | Search across sources | Saved bookmarks | Settings |
| :---: | :---: | :---: | :---: |
| <img src="docs/images/library.png" width="190" alt="Library with Continue reading and topic shortcuts"> | <img src="docs/images/search.png" width="190" alt="Results for water across articles, videos, labels and collections"> | <img src="docs/images/status.png" width="190" alt="Saved bookmarks filtered by availability"> | <img src="docs/images/night.png" width="190" alt="Settings in the Night theme"> |

## Get started

1. Join the Wi-Fi network used by your NOMAD server.
2. Enter the server’s web address and tap **Connect**. Ask whoever set up NOMAD for the address.
3. Try searching for **water**, or open a section to limit your search to that part of the library.

The server supplies the content. The sections, editions and search results you see depend on what’s installed and available there.

## What you can do

- **Read and resume.** Browse Wikipedia, books and guides. Use **Continue reading** to return to your place.
- **Watch videos.** Search by topic and download videos for later.
- **Explore maps.** Find places and bookmark locations.
- **Read medicine labels.** Search by name or situation and compare two labels by topic.
- **Organize Saved.** Group bookmarks into collections and transfer them to another device. Review missing items when libraries differ.
- **Personalize the reader.** Choose Original, Daylight or Night and change the interface language independently of library content.

## Privacy and offline use

Nomadus uses your server’s read-only interfaces. Searches go to the server. An HTTP connection is unencrypted, so use a trusted network. Location access is optional for finding your position on the map.

A bookmark saves a reference. A download keeps a copy on your phone. **Uninstalling the app or clearing its storage removes local data.** [Export your bookmarks](docs/USER_GUIDE.md#move-bookmarks-to-another-phone) first. The export can reveal saved locations and medicine names. It excludes downloads and reading history.

## Build the reader

Use JDK 21 and Android SDK Platform 37. Set `ANDROID_HOME` to your SDK directory or set `sdk.dir` in a local `local.properties` file.

```sh
./gradlew :app:assembleDebug
```

Install `app/build/outputs/apk/debug/app-debug.apk` on your phone. The debug build uses `io.github.zcat_app.nomadus.debug`. The release application ID is `io.github.zcat_app.nomadus`. Both appear as **Nomadus**.

The project has one Android module, [app](app/). See the [development guide](AGENTS.md), [theme conventions](docs/themes.md) and [map renderer licenses](app/src/main/vendor/).

Run the host checks with Bash from the repository root.

```sh
for check in app/checks/*.sh; do bash "$check" || exit 1; done
```

## License

Nomadus is free software. You can redistribute it and modify it under the [GNU General Public License](LICENSE) as published by the Free Software Foundation, either version 3 of the License or, at your option, any later version (`GPL-3.0-or-later`).

Nomadus is distributed without any warranty, including the implied warranties of merchantability and fitness for a particular purpose.

The bundled map libraries retain their own licenses and notices. See [MapLibre](app/src/main/vendor/maplibre-LICENSE.txt), [PMTiles](app/src/main/vendor/pmtiles-LICENSE.txt) and [fflate](app/src/main/vendor/fflate-LICENSE.txt).
