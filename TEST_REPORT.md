# Verification report

## Passed

- The Kotlin compiler and Compose plugin compiled each development stage against API 37. AAPT2, javac, D8, zipalign and apksigner produced dist/MediaAssistant-debug.apk. D8 reported stripped local-variable debug metadata in cached dependencies. Kotlin warned about deprecated notification action overloads and the legacy tile API.
- Seven JUnit 4.13.2 tests passed with zero failures. Coverage includes URL rejection/search, domain boundaries, list parsing, settings validation, bounded history, queue wrapping and engine selection.
- Node ran fixtures/controller.cjs and fixtures/detection.cjs successfully. The tests use mock media objects and DOM signals. Cases include initial and consecutive ads, return to ordinary playback, multiple media, unsupported rates, replacement, manual changes, media errors, emergency reset, disabled or covered controls, hidden labels, ambiguous players and unrelated domains.
- GStreamer decoded the generated VP8 WebM to a test sink. This checks the file only. The Android instrumentation asset is a generated WAV tone.
- Five Android instrumentation tests compiled for recreation, WebView setup and tab creation, HTML rates, audio after activity stop and overlay lifecycle. None ran.
- Signature v2 and v3 verification, four-byte alignment, ZIP CRC, manifest inspection and DEX class uniqueness passed. Package com.mediaassistant.app, version 1.0, minimum 26, target 37, launcher MainActivity. The final DEX set contains 16,382 unique classes. The static scan flags 56 unresolved AndroidX Window extension/sidecar and Fragment types from library references. The app does not directly use these optional APIs. Runtime linkage remains unverified. The digest is in dist/SHA256SUMS.

## Blocked checks

- Gradle 9.6.0 starts for --version. The build, Gradle tests and lint fail during file-lock service startup because the sandbox cannot provide a usable wildcard IP. No standalone Android lint executable was installed. Google Maven DNS failed. Cached dependencies supported the separate offline build and JUnit run.
- ADB 37 could not create its listener (operation not permitted). Device availability could not be determined. The API 37 emulator lacked KVM and exited in software mode reporting a pending snapshot timeout. Chrome headless failed during socket initialization. No device install, launch, browser HTML fixture, live site, real ad, battery, performance or Android integration result is claimed.

## Next checks on a test device

1. Install and launch the delivered APK. Verify cold launch, switching screens, language, startup and rotation, especially Android 8 and API 37.
2. Run the Gradle connected suite on an isolated device. Test denied permissions separately. Verify all exit routes over a benign player in portrait and landscape, while locked, and after revoking overlay access.
3. Play local audio and video, then switch apps, lock the screen, disconnect a headset and simulate focus loss. Test notification controls and resume after interruption.
4. Open fixtures/index.html in a desktop browser from the source tree. Start video, toggle the ad signal repeatedly, replace the element, trigger error and reset. Compare reported rates and mute. Separately test permitted live sites and login fallback.
5. Check Android lint, debug versus Gradle packaging, accessibility, large fonts, privacy clearing and resource use before considering distribution.
