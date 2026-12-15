# Publishing an update

Keep a secure backup of the original mediaassistant-update.jks outside Git. This is a private distribution key copied from the original Android debug keystore. Its password is the Android default. Keep the file private and never replace it with a newly generated key.

Increment versionCode and versionName, run tests, commit and push main. With JDK 25, ANDROID_HOME and Build Tools 36.0.0, run `./publish-apk.sh`. The script verifies the signer, application ID and increasing version code before pushing the signed release to the download branch. Compare its public download with dist/MediaAssistant.apk.

# Earlier build notes

# Build and install

## Standard build

Use JDK 25, Android SDK platform android-37.0, Build Tools 36.0.0, and a working network for the first dependency resolution. Set ANDROID_HOME or configure local.properties. The wrapper pins Gradle 9.6.0 with a SHA-256 checksum. The build uses AGP 9.5.3, Kotlin Compose compiler 2.2.10 and Compose BOM 2026.02.01.

```sh
./gradlew :app:testDebugUnitTest :app:lintDebug :app:assembleDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
./gradlew :app:connectedDebugAndroidTest
```

The standard Gradle build has not run in this sandbox. Run instrumentation on a disposable device. Grant overlays and notifications for the overlay test. The tests change local app data and briefly play a tone.

## Included debug APK

```sh
adb install -r dist/MediaAssistant-debug.apk
adb shell am start -n com.mediaassistant.app/.MainActivity
```

You can also open the APK in Android's file manager and authorize that installer if prompted. Android requires matching certificates for updates. The offline debug signer differs from Android Studio's default. Uninstalling to switch keys deletes app data.

## Reproducing the offline build here

The included offline.sh is environment-specific. It reads this machine's existing AndroidX AAR transforms and Maven cache. It needs the local Android Studio JBR, zip, unzip, Kotlin 2.2.10, JDK tools and SDK Build Tools. Review the cached inputs before using it elsewhere. It is not a general Gradle replacement.

```sh
export ANDROID_HOME="$HOME/Android/Sdk"
export JAVA_HOME="$HOME/android-studio/jbr"
./offline.sh libs
./offline.sh apk
./offline.sh test
./offline.sh instrumentation
node fixtures/controller.cjs
node fixtures/detection.cjs
python3 fixtures/inspect.py build/manual/MediaAssistant-debug.apk
```

The manual APK contains main sources, main manifest plus debug flag, cached library resources, DEX and coroutine service metadata. It skips Gradle manifest merging, optional AndroidX initializers and the debug-only test provider. The instrumentation command only compiles test sources. Use the Gradle debug variant to run connected tests. The debug-only signing key is generated under ignored build/manual.

## Release

No release key is supplied. After device validation, use Android Studio's Build → Generate Signed Bundle / APK → APK. Select app and release, create or select a privately managed keystore outside this project, and keep passwords outside source control. Verify the signed output with apksigner verify --verbose. Keep a secure backup for updates.
