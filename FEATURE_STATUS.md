# Feature status

| Category | Scope |
|---|---|
| Implemented and tested | Offline compilation, packaging, APK verification, URL and domain checks, preference export allowlist, history transformations, engine routing, queue arithmetic. Synthetic JavaScript controller and detector scenarios. |
| Implemented but not fully tested | Compose navigation, English and Chinese UI, three themes, startup choices, site shortcut visibility, onboarding instructions, local library, favorites and folders, settings import/export, diagnostic export. |
| Implemented but not fully tested | Overlay, optional window dimming, triple tap, optional single tap, notification exit, unlock recovery, timeout, tile, floating panel with remembered drag position, size, transparency, volume and media keys. |
| Implemented but not fully tested | WebView navigation, search, tabs, desktop hint, zoom, full-screen custom views, external opening, public downloads, JS setting, cookie removal, history opt-out, host preferences, speed and media controls. |
| Implemented but not fully tested | Native framework player, audio and video, direct HTTPS and local documents, media session, notifications, background and screen-off operation, focus handling, headset disconnect, seek, repeat, shuffle, file queue, offsets and sleep timer. |
| Experimental | Picture-in-picture, local YouTube subscriptions, web background continuity, device-specific HLS, detection of ads, ordinary skip button activation, mute and acceleration, high rates, limited network and cosmetic filters. Domain text import replaces the custom list. |
| Unsupported | Guaranteed ad removal, forcing third-party playback when locked, authentication or DRM bypass, arbitrary local browser files, cleartext HTTP, guaranteed DASH decoding. |
| Not implemented | Media3, ExoPlayer, MediaSessionService, Room, DataStore, extractor, second browser engine, isolated private browsing, dedicated web media session, online filter subscription updates, arbitrary dashboard layouts, automatic tab or queue recovery after process death. |

All Android-facing behavior is pending installation and runtime validation. History suppression is the only privacy mode. Failures offer manual alternatives without retry loops.
