# Third-party components

## mpv-arkts

Source: https://github.com/mpv-ohos/mpv-arkts

Vendored revision: `b709a5950181376a9947860e637b38270d3cc913`.

The wrapper's MIT license is retained at `mpv/LICENSE`; existing copyright headers remain intact.

Local changes export VideoParams, add Media.audioUrl and the per-file audio-files-append option, bound demuxer memory to 64/64 MiB, disable interpolation, redact media URLs from wrapper logs, dispatch seek commands asynchronously, expose seeking events, and use exact seeks with a seekable RAM cache.

## Native libmpv for HarmonyOS

Build source and dependency recipes: https://github.com/mpv-ohos/libmpv-ohos-build

Binary release used by the upstream CMake build:
https://github.com/mpv-ohos/libmpv-ohos-build/releases/tag/20260715

Archive: `libmpv_aarch64.zip`

SHA-256: `ac8b176dc4c86f4772d62ff530762ec187c3c46383bf2d476870d17dad806e5b`

The build verifies this hash before extracting the libraries. libmpv and its linked dependencies retain their respective licenses; the wrapper's MIT license does not replace those licenses. The package is intended for this user's personal-device testing. Before public binary redistribution, assemble the corresponding source and required license notices for the exact native dependency build.

## YouTube stream resolution

The resolver implements HTTP/JSON requests directly in ArkTS. Its client configuration was informed by the open-source yt-dlp YouTube extractor:
https://github.com/yt-dlp/yt-dlp

No yt-dlp, Python interpreter, or remote resolver service is bundled or required at runtime.

Native caption metadata and WebVTT format selection were also informed by yt-dlp's YouTube caption handling. HarmoTube uses its own on-device ArkTS retrieval and the vendored player's existing external-subtitle support; no upstream Python code was added.

## Optional watch-history reporting

The playback/watchtime endpoint parameters were informed by yt-dlp's `_mark_watched` implementation:
https://github.com/yt-dlp/yt-dlp/blob/master/yt_dlp/extractor/youtube/_video.py

HarmoTube implements its own on-device interval sampling and browser-session requests. It reports actual measured watch intervals rather than the upstream full-video completion shortcut. No upstream Python code or account-cookie exporter is bundled.
