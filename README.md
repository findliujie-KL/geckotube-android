# GeckoTube for Android

GeckoTube is an independent Android browser for the mobile YouTube website. Browse using GeckoView, switch to the GeckoTube player for supported HDR videos, and keep watching in picture-in-picture. Android 11 or newer and an ARM64 device are required. GeckoTube is unaffiliated with YouTube, Google and Mozilla.

## Installation

Download the signed APK attached to a tagged GitHub release. Compare its SHA-256 checksum with the published checksum, open it on your phone, and allow your browser or file manager to install it when Android prompts. Future updates install over this package. This public beta uses its own profile; existing development users sign in again.

## Privacy and playback

YouTube receives ordinary web requests and manages sign-in in the embedded browser. The separate player resolves supported public streams anonymously on the phone. Account-restricted videos use the signed-in website. The optional watch-history feature reports viewing progress through the browser session. Enabling Google DNS sends native-player DNS lookups to Google. Home read-ahead can fetch recommendation artwork before it scrolls into view. Playback streams on the device.

## Build and test

Install JDK 17 or later compatible with Gradle 9.3.1, Android SDK Platform 37 and Node 24.3 or later. Set ANDROID_HOME. Run npm test and then ./gradlew :app:testDebugUnitTest :app:assembleRelease (use gradlew.bat on Windows). This produces an unsigned release APK. Maintainers sign the aligned APK offline with Android SDK apksigner. Signing credentials are outside this repository.

For issue reports include device, Android version, app version, player and reproduction steps. Remove account details, cookies, and media URLs from attachments. See THIRD_PARTY_NOTICES.md for upstream acknowledgements.

GeckoTube-owned code is available under the MIT license. Bundled dependencies and third-party source retain their own licenses.
