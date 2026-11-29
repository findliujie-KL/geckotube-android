Public Android distribution: GeckoTube-owned code is MIT licensed. Historical provenance notes below describe earlier project snapshots. Third-party licenses and attribution continue to apply.

# Source and third-party provenance

Reusable HarmoTube services and regression scenarios are carried from the user's HarmonyOS project at the commit recorded in docs/PROVENANCE.json. The original project does not declare a project-wide license; no new blanket license is asserted by this bootstrap. Existing upstream acknowledgements are retained in reference/harmony/THIRD_PARTY_NOTICES.md.

The resolver's client configuration, caption handling and watched-endpoint semantics were informed by yt-dlp (https://github.com/yt-dlp/yt-dlp). The imported implementation is HarmoTube's own TypeScript/ArkTS logic; no Python runtime, yt-dlp distribution or credential exporter is included.

The source HarmonyOS app includes mpv-arkts/libmpv, but no mpv code, native binaries, AKI bindings or native dependency archives are copied into this repository. Historical notices describe the source app only and do not mean those libraries are bundled here. The preserved WebView baseline bundles AndroidX Media3 1.8.0 (ExoPlayer/UI) and WebKit 1.14.0. The Gecko branch removes those dependencies; retained source/license text describes that historical implementation. The current prototype bundles AndroidX AppCompat/Activity and Mozilla components with their transitive runtime dependencies. AndroidX is Copyright The Android Open Source Project and licensed under Apache License 2.0: https://android.googlesource.com/platform/frameworks/support/+/androidx-main/LICENSE.txt. The applicable license text and attribution are packaged in app/src/main/assets/THIRD_PARTY_LICENSES.txt. Compose is not used by this prototype.


Standard Gradle 9.3.1 wrapper scripts/JAR are included as build tooling (Apache License 2.0), copied from the existing local Android project's standard wrapper only. No neighboring application source was copied. The unmodified wrapper JAR retains META-INF/LICENSE; its text is also retained at licenses/GRADLE-WRAPPER-LICENSE.txt. Gradle source/license: https://github.com/gradle/gradle. Android Gradle Plugin 9.1.1 and Kotlin are build dependencies, not separate on-device services. JUnit 4.13.2 (EPL-1.0) and org.json 20250517 (public domain) are test-only dependencies and not packaged into the app.

Wrapper changes introduced here: independent Gradle namespace/application ID and module, pinned dependencies, Android manifest/theme/player layout, mobile-scoped browser bridge, anonymous Kotlin HTTP resolver, synchronized Media3 source ownership and phone playback/navigation UI. No HarmonyOS mpv binaries or FinPlayer integration is used.

Browser background-audio wrapper additions use Android framework Service/MediaSession/PowerManager and scoped WebView JavaScript; no additional third-party library or external player is bundled.

## Gecko branch additions

Unmodified Mozilla Android Components 158.0.2 and GeckoView 158.0.20261021001945 are bundled under MPL 2.0 and their applicable third-party licenses. Published source revision: e4ce606692cd81e6898547e2edd7c552fefcbb04, https://hg.mozilla.org/releases/mozilla-release/rev/e4ce606692cd81e6898547e2edd7c552fefcbb04. Component sources: https://maven.mozilla.org/maven2/org/mozilla/components/. The APK includes MOZILLA-NOTICES.txt with MPL text; Gecko's about:license provides additional bundled engine notices and is accessible through More > About > Licenses. No Mozilla library source was modified.

HarmoTube's wrapper adds the Application-owned engine/store, browser UI, Mozilla media-service subclass, fullscreen integration, background setting and bundled YouTube UI extension. Its own app name/icons are used. The Gecko prototype packages arm64 engine binaries rather than depending on the installed Firefox app.

## HTG 0.3.0 wrapper additions

Media3 1.8.0 ExoPlayer/UI dependencies are restored for the optional public-HDR player, under the already-packaged AndroidX Apache 2.0 license. AndroidX SwipeRefreshLayout 1.2.0 supplies the refresh container, integrated through Mozilla SwipeRefreshFeature. No Mozilla or Media3 library sources are modified. HarmoTube adds the tab/scroll policy, Settings page, HTTPS YouTube native-message bridge and standalone HDR Activity. The extension requests Gecko built-in native messaging permissions for narrowly scoped metadata/control messages, not cookie access. Historical statements about removed Media3/native playback describe 0.2.0, not this release.

HTG 0.3.1 adds HarmoTube-owned tab presentation and bounded lazy-image read-ahead. No additional dependencies or upstream library modifications.

HTG 0.4.0 adds HarmoTube-owned Android foreground Service/framework MediaSession, Media3 quality/buffering configuration and PiP UI; no upstream library source changes or new library dependency. Media3 versions declared in Gradle may be upgraded by Mozilla's transitive graph (Xperia runtime logs report 1.11.1); the existing AndroidX Apache 2.0 attribution applies.

HTG 0.4.3 adds HarmoTube-authored fullscreen-only YouTube layout CSS; no dependency or upstream source changes.

HTG 0.5.0 extends HarmoTube-owned menu, scoped messaging and resolver selection for explicit per-video SDR playback; no new library or upstream modifications.


## HTG 0.6.0 Firefox parity

Adds unmodified Mozilla Android Components ui-widgets 158.0.2 (MPL 2.0) for VerticalSwipeRefreshLayout. Existing packaged Mozilla MPL/Gecko notices apply. No upstream library source was modified.

app/src/main/assets/extensions/youtube/browser-background.js is adapted from Mozilla's MPL 2.0 intervention for bug 2060611: https://github.com/mozilla-firefox/firefox/blob/main/browser/extensions/webcompat/injections/js/bug2060611-youtube.com-background-video-playback.js . It retains the MPL notice. HTG changes add explicit default-off settings, signed-out-only gating, reversible getters, disconnect deactivation, and omit idle-key simulation. This repository contains the modified script source; preserve that source availability and MPL notice in distribution. The wrapper orientation coordinator is HarmoTube code informed by Mozilla ScreenOrientationFeature and MediaSessionFullscreenFeature; the libraries remain unmodified. A new blanket project license is not asserted.

HTG0.6.1 changes the adapted background-compatibility script to cover all account states when opted in. MPL notice/source availability and existing attribution are retained.


HTG 0.7.0 adds HarmoTube-authored browser Miniplayer orchestration, native overlay controls, scoped content commands and player viewport CSS using unmodified Mozilla SessionFeature/GeckoView. No additional dependency or upstream library modification. The MPL-adapted browser-background.js adds a bounded foreground display-transfer guard; existing MPL notice/source attribution and availability obligations are retained. YouTube help informed the interaction design; no YouTube implementation source or assets were copied.

HTG 0.7.1 changes HarmoTube-owned Miniplayer controls/ownership using existing unmodified Gecko media-session APIs and site player methods; no new dependency, upstream source modification or copied YouTube code.

HTG0.8.0 adds HarmoTube-owned compact Miniplayer layout, Android gesture/accessibility handling, geometry and logical-tab pairing using existing unmodified Android/Mozilla libraries. Official YouTube Android help informed behavior; no YouTube app code, icons or resources were copied.

HTG0.8.1 adds HarmoTube-authored scoped outer-window metrics handling to prevent a false system-PiP classification. A live public YouTube player stack/source informed the diagnosis; no YouTube player source is copied or bundled. Existing Android/Mozilla libraries remain unmodified.

HTG0.8.2 adds HarmoTube-owned session prewarming, expansion layout updates and browser system-PiP orchestration through unmodified Android/Mozilla APIs. No new dependencies or copied YouTube implementation code.

HTG0.8.3 adjusts HarmoTube-owned browser PiP source/lifecycle/layout handling and geometry metadata using unchanged Android/Mozilla libraries. No new dependencies or third-party implementation copying.

HTG0.8.4 adds HarmoTube-authored mobile feed bottom-navigation script/CSS and changes wrapper toolbar animation. Native YouTube feed behavior was visually inspected as a reference; no YouTube code/resources were copied. Android/Mozilla dependencies remain unchanged.

HTG0.8.5 tunes the HarmoTube-authored bottom-navigation reveal distance. Dependencies, notices and upstream code remain unchanged.


## YouTube Anti Translate integration (HTG0.9.0)

Source https://github.com/zpix1/yt-anti-translate, revision f960d74fb628d214fcb1f619a98bc2b613c2b468, version1.20.5. Copyright (c)2021 Ivan Baksheev, MIT with the source license's stated file exclusion. Five permitted text/metadata modules are packaged under app/src/main/assets/extensions/youtube/anti-translate/. Complete license is preserved there, in licenses/YOUTUBE-ANTI-TRANSLATE-LICENSE.txt and the packaged THIRD_PARTY_LICENSES.txt.

The separately restricted app/src/mobile-audio/background_mobile_audio.js is not copied. HTG authors the player audio/caption policy and integration adapter. Imported modifications: guard undefined chrome in global fallback, supply page-local settings for channelbranding, and initialize text/description/channel passes on already-loaded documents. See adjacent PROVENANCE.json and docs/ANTI_TRANSLATE.md. No upstream logo, popup, API key or storage-sync implementation is bundled. No project-wide license is asserted for HarmoTube.

HTG0.9.1 adds HarmoTube-owned in-app miniplayer admission/settings/companion cleanup, keeping existing browser system PiP independent. No dependency or upstream-library changes.

HTG 0.9.2 adds an original scoped feed-navigation content adapter and Android internal-tab orchestration. It retains an existing Gecko session before opening a separate watch session; no YouTube source is copied and no extension permissions or dependencies are added. The existing default-off in-app setting and independent system PiP remain.

HTG 0.9.3 adds an original one-shot feed-start adapter and typed Android Components autoplay-request resolution for the specific new watch session. No Gecko/YouTube source is copied or modified; no new dependencies, extension permissions or persisted site permission storage are introduced. Bundled Gecko media/permission APIs were inspected to scope startup correctly; global media settings remain unchanged.


## Gecko clone PiP branch (HTG 0.10.0)

On prototype/gecko-native-pip, Android Components remains unmodified at 158.0.2. Its GeckoView 158 runtime is excluded and replaced by unmodified org.mozilla.geckoview:geckoview-nightly-omni:160.0.20261022084508 from Mozilla Maven. The official POM identifies MPL 2.0 and source revision 006163118837775b4ae627815acf6b8d32938271: https://hg.mozilla.org/mozilla-central/rev/006163118837775b4ae627815acf6b8d32938271 . Preserve existing MPL notices and Gecko about:license. No Mozilla library implementation is copied into wrapper sources or patched. GeckoClonePip/ClonePipGate and Activity hosting are HarmoTube-authored adapters using Mozilla's explicitly experimental public APIs. Runtime source was inspected for token placement, clone setup and lifecycle; build dependencies remain on-device libraries, not external players/services. The old engine's source revision above describes the preserved 0.9.4 baseline, not this nightly runtime.

HTG 0.10.1 adapts HarmoTube's own HarmonyOS BrowserPiP.ets codec-capability preference into a Gecko page-realm content script and changes its Android PiP admission/composition timing. No third-party player code, new dependencies or extension permissions are added; Mozilla runtime source remains unmodified. The per-origin stored value is an app-owned capability-preference boolean, not account/session data.

HTG 0.10.2 changes only HarmoTube's clone display initialization/measurement/activation and paint-cover handling using existing public GeckoView APIs. The exact pinned upstream test/bytecode was inspected; no upstream test or engine implementation is copied into application sources. Dependency versions and licenses remain unchanged.

HTG 0.10.3 follows the public GeckoView example host's one-time initial about:blank load using HarmoTube-owned lifecycle guards. Example source reviewed at https://hg.mozilla.org/mozilla-central/file/205f53c7ebf15f9e9ba2f58ac8d091837376f234/mobile/android/geckoview_example/src/main/java/org/mozilla/geckoview_example/PictureInPictureActivity.java (MPL 2.0). No example implementation or engine source was copied into application code; only public API sequencing informed the wrapper. The packaged engine remains pinned Gecko 160, with its existing source/license notices.

HTG 0.10.4 separates the HarmoTube-owned H.264 capability preference from PiP, defaults it off and changes its app-owned early-setting snapshot key. Wrapper settings/tests only; no new dependencies, extension permissions or upstream modifications.


HTG 0.11.0 adds HarmoTube-authored BrowserPipActivity hosting, multi-host clone ownership and a scoped mobile watch-page layout/gesture adapter. The design adapts behavior from HarmoTube's own HarmonyOS BrowserPiP.ets; no YouTube or third-party player implementation is copied. Gecko/Android Components artifacts, upstream licenses and extension permissions are unchanged.


HTG 0.11.1 corrects HarmoTube-owned source visibility/clone teardown and watch-page title-bar layout. The earlier-reviewed Mozilla example informs source-before-clone exit sequencing; no upstream implementation is copied or patched. Dependencies, permissions and existing license notices are unchanged.


HTG 0.11.2 adds HarmoTube-owned compositor readiness/mode gating using public draw callbacks and hides the watch-page masthead. Matching public Mozilla symbols and pinned API bytecode were inspected to diagnose a native startup race; no engine implementation was copied/modified. Runtime versions, permissions and notices are unchanged.


HTG 0.11.3 scopes its HarmoTube-owned layout overrides to browsing PiP and corrects a source metadata-wrapper offset. No third-party source, dependencies, licenses or extension permissions change.


HTG 0.11.4 changes only HarmoTube-owned Back routing through its existing browsing PiP and standard Android launcher intents. No dependencies, upstream implementation or extension permissions change.


HTG0.11.6 adds HarmoTube-owned feed-first Back policy using the existing public Gecko PanZoomController scroll API and Android launcher intent. No dependency, upstream implementation, permission or license changes.


HTG0.12.0 adds HarmoTube-owned retained Home/watch coordination for its existing Gecko PiP feature, reusing its own feed interception/startup adapters and public Components/Gecko APIs. The legacy floating browser remains separate. No upstream implementation, dependency versions, extension permissions or licenses change; no credentials/session export is added.


HTG0.12.1 adds HarmoTube-owned release-based drag coordination, trusted-input rate snapshots, scoped acknowledgement and fixed-schema local debug diagnostics using existing bridge/Gecko APIs. No engine implementation, dependency version, license or extension permission changes.


HTG0.12.2 adds HarmoTube-owned clone display observation/state and fixed diagnostic stages using public Android attachment/layout/ViewTreeObserver and existing GeckoView APIs. Exact pinned public API bytecode was inspected; no upstream implementation copied or patched. Dependencies, browser extension, codecs and licenses remain unchanged.


HTG0.12.3 adjusts HarmoTube-owned refresh admission and retained-feed route/media policy. The pinned Android Components SwipeRefreshFeature API/bytecode was inspected; public callbacks are wrapped without copying or modifying upstream code. Dependencies, licenses and extension permissions remain unchanged.

## HTG 0.12.4 wrapper cleanup

HarmoTube-owned PiP teardown now pauses inaccessible internal source tabs and preserves explicit expansion across asynchronous tab selection. No Mozilla/runtime/library source or clone startup sequence changed; existing licenses and notices apply unchanged.

## HTG 0.12.5 channel routing wrapper

HarmoTube-owned channel-link adapter and retained-session coordinator route watch-page channels into a browsing session after the existing Gecko PiP handoff. No upstream library, Gecko clone startup, dependency, license or extension permission changed.

## HTG 0.12.6 navigation wrapper

HarmoTube-owned native/browser resize coordination stabilizes its mobile bottom-navigation adapter during app tab-bar changes. No upstream source, dependency, permission or license changed; Gecko PiP startup remains unchanged.

## HTG 0.12.7 navigation controls wrapper

HarmoTube-owned adapters repair managed bottom-navigation interaction state, gate app chrome to video pages and route mobile YouTube logo taps through the existing native Home action. No upstream library, dependency, permission, license or Gecko PiP startup change.

## HTG 0.12.8 settings shortcut wrapper

HarmoTube-owned Home-header gear opens the existing app settings page through its scoped message bridge. It uses a text gear glyph, no external icon asset or new library. Upstream sources, permissions and existing PiP pipeline remain unchanged.

## HTG 0.12.9 website Back wrapper

HarmoTube-owned website UI adapter and source-scoped boolean message acknowledgement give search/comment cancellation priority over app navigation. No upstream library, dependency, extension permission or PiP startup change.

## HTG 0.12.10 comments-window Back wrapper

HarmoTube's existing website Back adapter now recognizes the mobile comments engagement panel and uses its own header Close control. No upstream source, library, permission or PiP pipeline change.

## HTG 0.12.11 overlay and icon wrapper

HarmoTube's website Back adapter extends dismissal to description/menus/dialogs through site-owned controls. The settings gear is an original24px SVG path/circle replacing the text glyph; no external icon asset, upstream change, dependency or permission added. Native PiP pipeline unchanged.

## HTG 0.12.12 native buffering wrapper

HarmoTube configures Media3's existing DefaultLoadControl time reserve and adds debug-only aggregate TransferListener counters. Media3 remains1.8.0; no upstream source, transport/provider, dependency, license, cookie access or PiP pipeline change.

## HTG 0.12.13 explicit-range wrapper

HarmoTube-owned MediaRangeBounds and BoundedMediaDataSource use existing Media3 1.8.0 interfaces to supply finite range lengths and validate byte boundaries. Per-track content lengths remain private in-memory metadata; no external provider, upstream library modification, dependency or new permission. No HarmonyOS native binary/offline downloader code was copied; the bounded-request behavior is independently implemented for incremental Android streaming.


HTG0.13.0 adds HarmoTube-authored NativeInlineHost, scoped mobile watch-page geometry/layout adapter and service presentation/notification ownership. It reuses the bundled Media3 SurfaceView/UI and Mozilla Gecko document; no Mozilla/Media3 library sources are modified, and no new library, external player or engine fork is bundled. Existing AndroidX/Mozilla notices and anonymous resolver provenance remain applicable.


HTG0.13.1 adds a HarmoTube-authored native Google sign-in recovery strip using existing Android views and Mozilla SessionUseCases cache-bypassing reload. No library sources, dependencies or sign-in page scripts are modified or added; existing AndroidX/Mozilla notices remain applicable.


HTG0.13.2 adds HarmoTube-authored settings-route Back/toolbar policies and an original SVG wrench replacing the earlier gear. Existing Mozilla session navigation and Android controls are reused; no new library, upstream source modification or icon package is included.


HTG0.14.0 removes HarmoTube user-tab chrome and adds a HarmoTube-authored single-workspace menu/fallback wrapper. The original wrench vector is reused in Android drawable form. Mozilla/Media3/PiP library sources, dependencies and notices are unchanged; no third-party icon package or Google sign-in script is added.


HTG0.14.1 removes the native floating wrench and adds HarmoTube-authored scoped mobile watch-masthead CSS/route reconciliation. Existing header wrench artwork and Mozilla/Media3 libraries remain unchanged. No third-party icon package, upstream library modification or additional dependency is introduced.


HTG0.14.2 simplifies HarmoTube’s native settings wrapper and adds a HarmoTube-authored scoped correction for the measured mobile topic-bar masthead offset. Mozilla about:license and existing packaged notices remain accessible from Settings. No upstream library source, third-party license or dependency is changed.


Requested0.13.1/code59 UI rollback restores baseline Mozilla/Media3/player wrappers unchanged, retaining original notices. Only HarmoTube’s tab chrome, Home wrench artwork and native Settings/About/licenses/navigation UI differ. No additional library, icon package, engine patch or playback script is introduced. Later watch-header/topic-gap overrides are removed.


The0.13.1 UI rollback-r2 corrects a HarmoTube-owned mobile YouTube Settings route allowlist only. No upstream library, playback wrapper, third-party artwork/license or dependency changes.


The0.13.1 UI rollback-r3 extends the HarmoTube account-page navigation allowlist for Purchases and memberships; no dependency, upstream or player-wrapper changes.


The0.13.1 UI rollback-r4 generalizes HarmoTube’s auxiliary-page Back policy while retaining existing player/PiP wrappers. No upstream library, playback script, license or dependency changes.


The0.13.1 UI rollback-r5 adds HarmoTube-authored, in-memory You-origin navigation context and session-history routing. Existing Mozilla/Media3/player/PiP code and notices remain unchanged; no external-page script or dependency is added.

HTG wrapper update 0.13.1 r7 adds a You-page-only CSS/route marker to hide YouTube’s Google Account action; no new dependency or third-party code.

HTG wrapper update 0.13.1 r8 extends the You-page CSS to filter action rows and arrange existing shelf cards in two rows; no new dependency or third-party code.

HTG 0.13.1 r9 adjusts the Media3 wrapper controls and inline YouTube placeholder sizing; no new library or third-party source modification.

HTG 0.13.1 r10 adjusts the Media3 player controls and touch handling; no new dependency or third-party source modification.

HTG 0.13.1 r11 configures Media3 seek increments and adds a transient native seek hint; no new dependency or third-party source modification.

HTG 0.13.1 r12 adds a separate native PiP activity using the existing unmodified Media3 player and route-scoped browser layout changes; no new dependency or third-party source modification.

HTG 0.13.1 r19 updates the HarmoTube-authored audio identity bridge to use the selected track descriptor. No new dependency, upstream source change or license change.

HTG 0.13.1 r20 adds original-audio selection to the HarmoTube-authored native resolver. No upstream source, dependency or license changes.


HTG native experiments (2026-10-29): new Gecko/Media3 adapter code adds opt-in history reporting based on the imported HarmoTube history approach, chapter metadata and JSON3 subtitle text presentation. No third-party source or dependency version changed. Existing provenance and notices remain applicable.


Native Google DNS experiment uses OkHttp (Apache License 2.0, https://github.com/square/okhttp) and AndroidX Media3 OkHttp datasource (Apache License 2.0, https://github.com/androidx/media).

Direct DNS uses dnsjava 3.6.3 (BSD 3-Clause, https://github.com/dnsjava/dnsjava/blob/master/LICENSE) and its SLF4J API dependency (MIT, https://www.slf4j.org/license.html).
