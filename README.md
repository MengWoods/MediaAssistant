# Media Assistant

Local Android 8+ companion for HTTPS browsing, HTML5 speed control, direct media and simulated black screen. Package `com.mediaassistant.app`, target API 37. The included APK is a debug build. Android runtime validation remains outstanding.

[Build and install](BUILD_INSTRUCTIONS.md) · [Coverage](FEATURE_STATUS.md) · [Tests](TEST_REPORT.md) · [Limitations](KNOWN_LIMITATIONS.md) · [Design](ARCHITECTURE.md) · [Licenses](THIRD_PARTY_LICENSES.md) · [Changes](CHANGELOG.md)

## First use

- Choose **Player → Open files** for audio or video. Multiple files form a queue. Direct HTTPS media URLs also work with supported Android decoders. Use **Browser** for web pages. The native service is designed to continue with the screen locked.
- **Black screen** keeps the display logically active and may keep decoding video. Grant overlay and notification access when prompted, return and tap again. Double tap or hold to exit. You can also use the notification, switch the display off or wait for the two-hour timeout. Android can leave system bars visible. Underlying playback depends on the other app.
- **Float** creates a draggable bubble. Tap to expand. The controls cover black screen, play/pause via system media key, volume, Home and close. Add the Black screen tile through Android's Quick Settings editor.
- In **Browser**, scroll the control rows horizontally. Tap the reported speed to refresh. Alt + Up/Down steps through rates and Alt + 0 restores 1×. A star saves a URL. Library supports search, folders, and separate browsing and playback histories. External opens the current HTTPS address outside the app.
- Ad tools start off. Enable them individually in Settings, then reload. Use **Allow site** to exempt a host. **Reset** sets 1× and exempts the site. Rules may miss ads or affect ordinary content.
- English and Simplified Chinese are available in Settings. Some system controls and diagnostic strings remain English.

## Data

No app backend or analytics. Searches go to DuckDuckGo. Browsing, streaming, external links and downloads contact the selected services. WebView uses its own local cookie store. History suppression does not isolate cookies. Bookmarks can retain complete URLs. Avoid saving signed URLs. Local app preferences hold recent items. Clearing data closes tabs and removes recent lists, site preferences and playback offsets, retaining bookmarks, current queue grants and downloaded files. Settings exports omit URLs, cookies, file grants and histories. Inspect diagnostics before sharing.

## GitHub Actions APK

Each push to main runs the JavaScript and Kotlin unit tests and builds the debug APK. To trigger a build manually, open [Build debug APK](https://github.com/MengWoods/MediaAssistant/actions/workflows/debug-apk.yml) and choose **Run workflow**. Open a successful run and download **app-debug.apk** under Artifacts. The hosted runner can generate a different debug signing key on each run. Switching keys requires uninstalling the previous build, which erases local app data.
