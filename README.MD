# WaifuPics
[![Build](https://github.com/MarketTwits/WaifuPics/actions/workflows/js-browser-deploy.yml/badge.svg)](https://github.com/MarketTwits/WaifuPics/actions/workflows/js-browser-deploy.yml)
![badge-android](http://img.shields.io/badge/platform-android-6EDB8D.svg?style=flat)
![badge-ios](http://img.shields.io/badge/platform-ios-CDCDCD.svg?style=flat)
![badge-desktop](http://img.shields.io/badge/platform-desktop-DB413D.svg?style=flat)
![badge-js](http://img.shields.io/badge/platform-web-FDD835.svg?style=flat)

WaifuPics is a simple and fun mobile application that allows you to enjoy various content about Nekos. You can use it to view random images, facts, quotes, wallpapers, emojis, and more about Nekos. NekosApp is powered by [NekosAPI], a free and open source API that provides various endpoints for Nekos.

Here is a possible readme file for a mobile application that is based on https://nekosapi.com/:
### Features
* Random Neko images: You can browse and download high-quality Neko images from different categories, such as cute, anime, furry, etc.
* Random Neko facts: You can learn interesting and surprising facts about Nekos, such as their origin, behavior, culture, etc.
* Random Neko quotes: You can read inspirational and motivational quotes from famous Nekos or Neko lovers, such as Hello Kitty, Catwoman, Garfield, etc.
* Random Neko wallpapers: You can set beautiful and adorable Neko wallpapers for your home screen or lock screen.
* Random Neko emojis: You can express your emotions with cute and funny Neko emojis, such as 😻, 🐱, 😼, etc.
And more…: Coming soon
### Technologies
NekosApp is developed using the following technologies:

* Kotlin: Kotlin is a modern and concise programming language that runs on the JVM and can be used to develop Android applications.
* Jetpack Compose: Jetpack Compose is a declarative UI toolkit that allows you to build beautiful and native Android UIs using Kotlin.
* Retrofit: Retrofit is a type-safe HTTP client for Android that makes it easy to consume RESTful web services.
* Coil: Coil is an image loading and caching library for Android that supports fetching, decoding, and displaying images from various sources.
* Coroutines: Coroutines are a way of managing asynchronous tasks in Kotlin that simplify concurrency and avoid callback hell.

### Screenshots
Here are some screenshots of NekosApp:

![](images/screenshots.png)

### Installation and updates

Download the [latest WaifuPics release](https://github.com/MarketTwits/WaifuPics/releases/latest).
Choose the universal APK for Android, the DMG for Apple Silicon or Intel Macs, or the x64 installer for Windows.

GitHub builds check for updates once a day. After a network failure they can retry sooner. Android also checks again when connectivity returns. Open **About** to check manually, review changes, skip a release or ask for a reminder in three days. Once downloaded, select **Install update** or open the desktop installer. Android can download automatically on unmetered Wi-Fi if you enable it. Installation always requires confirmation. The web app offers a restart when its updated offline files are ready.

#### Viewing photos

A short guide appears when the first image loads. Try a gesture in the highlighted area or choose **Next**. Favorites and the photo viewer each have their own tips. **Skip** turns off all remaining tips. Choose **About → Replay guide** to start again. Progress stays on this device.

In the feed, tap once to hide or show the controls. Swipe vertically to keep browsing with the controls hidden. Double-tap to add a favorite in either view. Hold and drag to inspect a detail at 2×, or pinch to zoom. Return to 1× to resume swiping. In full screen, use the back arrow in the top left to restore the controls and reset the zoom.

On tablets and desktops, tap the caption or **Info** for details. The panel opens beside the picture when space permits. Use the percentage menu to choose automatic sizing, actual pixels or fit to window. On desktop, press **F** to toggle the controls, **I** for information and **Esc** to return. Use the wheel to zoom with controls hidden.

In Favorites, double-tap to zoom at a point or hold a finger still for a temporary close-up. Open the photo information panel for **Copy image**, **Compare** and **Slideshow**. The first comparison photo stays pinned. Browse the second with the arrows. Tap the slideshow or press Back to stop it. Clipboard support depends on the platform and image format.

#### Publishing an update

1. Set the release version and a new build number in `gradle/libs.versions.toml` and the iOS project. Use a higher build number than any APK distributed for testing. Keep the Android signing key unchanged.
2. Run the full **Release WaifuPics** workflow with up to five short bullets in the release summary. The Android-only job creates an artifact without publishing an update.
3. The workflow hashes all four final installers, signs the compact manifest with the Android release key and attaches `update.json` to the release. Keep published files immutable. Verify the [latest update feed](https://github.com/MarketTwits/WaifuPics/releases/latest/download/update.json) after publication.

The installer verifies the metadata signature against the embedded release public key, then checks the downloaded file’s SHA-256. Desktop can resume interrupted downloads if the server supports ranges. Keep the signed JSON byte-for-byte intact. Before rotating the release key, ship a compatible client that trusts the new key. Android also checks the installed signer, package ID and version. Keep the sideload installation permission out of any future Play Store distribution.

### License
NekosApp is licensed under the MIT License. See [LICENSE] for more details.
