<h1 align="center">WaifuPics</h1>

<p align="center">Discover anime artwork, collect your favorites in albums, and share originals or links.</p>

<p align="center">
  <strong><a href="https://markettwits.github.io/WaifuPics/">Open web app</a></strong>
  &nbsp;·&nbsp;
  <strong><a href="https://github.com/MarketTwits/WaifuPics/releases/latest">Download for Android, macOS or Windows</a></strong>
  &nbsp;·&nbsp;
  <a href="CHANGELOG.md">Changelog</a>
</p>

![WaifuPics screenshots showing the feed, favorites and image viewer](images/screenshots.png)

## Features

- **Browse the feed.** Tap once to hide the controls, double-tap to save a favorite, or hold to zoom in.
- **Organize favorites.** Pin albums, choose covers, and find artwork by artist, tag, date, dimensions or color.
- **Explore your collection.** Keep originals offline, compare two images, or start a slideshow.
- **Share and export.** Send an image or its link, share several images together, or save them at full resolution. Where supported, exports include the date you added each favorite.

On desktop, press <kbd>F</kbd> to hide the controls, <kbd>I</kbd> for image details and <kbd>Esc</kbd> to return.

## Installation and updates

Choose the universal Android APK, the macOS DMG for Apple Silicon or Intel, or the Windows x64 installer. See the [release notes](https://github.com/MarketTwits/WaifuPics/releases/latest) for first-launch instructions.

Open **About** to check for updates or replay the guide. The web app prompts you to restart when an update is ready.

<details>
<summary>Publishing an update</summary>

1. Update the version and build number in `gradle/libs.versions.toml` and the iOS project. Use a higher build number than any test APK and keep the Android signing key unchanged.
2. Run [Release WaifuPics](https://github.com/MarketTwits/WaifuPics/actions/workflows/release.yml) with Android-only mode off. Put the most important changes first. The in-app changelog shows up to five highlights.
3. Verify the [signed update manifest](https://github.com/MarketTwits/WaifuPics/releases/latest/download/update.json) and SHA-256 hashes for all four installers. Leave published assets unchanged.

Before rotating the signing key, ship a client that trusts the new key. Exclude the sideload installation permission from any Play Store build.

</details>

---

Built with Kotlin Multiplatform and Compose Multiplatform · Artwork via [NekosAPI](https://nekosapi.com/) · MIT License
