# Media Assistant

[Download MediaAssistant.apk](https://raw.githubusercontent.com/MengWoods/MediaAssistant/download/MediaAssistant.apk)

Local Android 8+ companion for YouTube and YouTube Music, HTML5 speed control, direct media and simulated black screen. Package `com.mediaassistant.app`, target API 37. The update APK uses a fixed local signing certificate. Android runtime validation remains outstanding.

[Build and install](BUILD_INSTRUCTIONS.md) · [Coverage](FEATURE_STATUS.md) · [Tests](TEST_REPORT.md) · [Limitations](KNOWN_LIMITATIONS.md) · [Design](ARCHITECTURE.md) · [Licenses](THIRD_PARTY_LICENSES.md) · [Changes](CHANGELOG.md)

## First use

- Choose **Settings → Local & direct media → Open files** for audio or video. Multiple files form a queue. Direct HTTPS media URLs also work with supported Android decoders. YouTube and YT Music retain their pages when switching tabs. Links outside the media sites open externally from the player. The native service is designed to continue with the screen locked.
- **Web** opens DuckDuckGo on first use and provides Home, Back and Refresh above the address bar. It accepts HTTPS addresses and DuckDuckGo searches. Switching here keeps the media views attached. Websites share Android WebView cookies and storage.
- The moon button opens **Black screen**. The rotation button switches between forced landscape and system orientation. In landscape, tap ↔ to adjust the preferred width (320–1600 dp). The page fits between the two side menus.
- **Black screen** keeps the display logically active and may keep decoding video. Grant overlay and notification access when prompted, return and tap again. Tap three times in quick succession in one spot to exit. Single-tap exit is optional. You can also use the notification or switch the display off. Hold a control until the ring fills. Keep holding +10 to repeat every 550 ms. Android can leave system bars visible. Underlying playback depends on the other app.
- **Float** creates a small, half-transparent draggable button. After five idle seconds it docks at the nearest edge. Tap the arrow to open the controls. The expanded menu docks after eight idle seconds. The bubble returns after unlocking. Close it explicitly or enable the one-minute timeout in Settings. The controls cover black screen, play/pause via system media key, volume, Home and close. Add the Black screen tile through Android's Quick Settings editor.
- On YouTube, tap the speed value to reveal the slider. Expand ☰ for site controls. Tap **PiP** during playback or return to the launcher while playing to request picture-in-picture. Automatic entry can be disabled in Settings.
- **Home** shows up to four recently played items and four bookmarks. YouTube playback history keeps the video ID and available title. The speed slider closes after 1.5 seconds of inactivity.
- Automatic closing waits for playback to stop. The default idle period is one hour, or 15 minutes after video completion under the black overlay. Interaction restarts the delay. Settings offers separate controls for both periods.
- **Sleep timer** on Home and in Settings stops playback and exits the app. Choose a preset or enter 1–1440 minutes under **Custom**.
- In **YouTube** and **YT Music**, scroll the control rows horizontally. Tap the reported speed to refresh. Alt + Up/Down steps through rates and Alt + 0 restores 1×. A star saves a URL. **Settings → Library & history** supports search, folders, and separate browsing and playback histories. External opens the current HTTPS address outside the app.
- Known ad hosts, cosmetic filtering, 16× ad acceleration and visible skip buttons are enabled by default. Change these in Settings, then reload. Use **Allow site** to exempt a host. **Reset** sets 1× and exempts the site. Rules may miss ads or affect ordinary content.
- English and Simplified Chinese are available in Settings. Some system controls and diagnostic strings remain English.

## Data

No app backend or analytics. Browsing, streaming, external links and downloads contact the selected services. WebView uses its own local cookie store. History suppression does not isolate cookies. Bookmarks can retain complete URLs. Avoid saving signed URLs. Local app preferences hold recent items. Clearing data closes tabs and removes recent lists, site preferences and playback offsets, retaining bookmarks, current queue grants and downloaded files. Settings exports omit URLs, cookies, file grants and histories. Inspect diagnostics before sharing.

## Updates

Open the APK above and choose Update. Builds from 1.1.1 onward use the same certificate as the original locally built 1.1 debug APK. Earlier CI artifacts may have unrelated signatures. If Android rejects the update, keep the installed app and its data until you have checked the signing certificate.

GitHub Actions verifies the source. The download branch contains the signed APK and version code. See [publishing instructions](BUILD_INSTRUCTIONS.md).
