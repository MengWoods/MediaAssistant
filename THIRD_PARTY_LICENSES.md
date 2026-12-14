# Third-party notices

The application bundles AndroidX libraries including Activity, Compose UI, Material 3, Core, Lifecycle, SavedState, Window, Emoji2 and supporting libraries, Kotlin standard library, JetBrains annotations, kotlinx.coroutines, serialization core and ListenableFuture. These projects use Apache License 2.0. The license text is included in app/src/main/assets/apache.txt and available under Diagnostics. Copyright belongs to the Android Open Source Project, JetBrains, Google and respective contributors. WebView, MediaPlayer and MediaSession are platform components.

Gradle wrapper files are distributed under Apache 2.0. JUnit 4 is test-only under EPL 1.0, Hamcrest under BSD. The app contains original domain rules and scripts. The fixtures are generated test patterns and tones.

## Evaluated and excluded

- [NewPipeExtractor](https://github.com/TeamNewPipe/NewPipeExtractor) declares GPL-3.0. No artifact was available locally and current service compatibility could not be tested. Its evolving site-specific behavior and redistribution obligations warrant an independent review before integration.
- [EasyList licensing](https://easylist.to/pages/licence.html) generally offers GPL 3+ or CC BY-SA 3+ with exceptions. Neither EasyList nor EasyPrivacy is bundled. The simple hostname reader cannot correctly interpret their syntax and exceptions.
- [Brave adblock-rust](https://github.com/brave/adblock-rust) uses MPL 2.0 and requires a separate native build and integration. GeckoView with WebExtensions would add another runtime. Neither ships here.

Before public distribution, review all resolved artifacts and transitive notices from a clean Gradle build. This inventory does not constitute a complete release license audit.
