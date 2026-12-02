# Parachord Android: development guide

## Structure and commands

Android UI/media/auth bindings live in `app/src/main/java/com/parachord/android/`. Business models, queue, resolver scoring, Ktor clients, SQLDelight repositories and sync live in `shared/src/commonMain/`; Android actuals live in `shared/src/androidMain/`. Keep the existing Kotlin Multiplatform/Android Gradle structure. The supported mobile target is Android. Apple Music remains supported through MusicKit JS in a WebView.

Use JDK 17, Android SDK/API 36 and the checked-in Gradle wrapper. Run commands from this clone or supply `--project-dir` explicitly. Build: `./gradlew :app:assembleDebug`; checks: `./gradlew :app:lintDebug :shared:testDebugUnitTest :shared:testCoverage`. Install with `./gradlew :app:installDebug` only when device deployment is requested. Check rebuilt artifact timestamps and restart the correct `.debug` application after deployment. Release signing and publishing require explicitly configured credentials.

## Contracts to preserve

- Match Desktop observable behavior before changing shared semantics. Keep platform-specific UI native and use the tokens in [design-system](design-system/README.md). Use `ParachordTheme.isDark` for the app theme preference.
- `QueueManager` holds upcoming tracks; current playback is separate. History enables previous-track navigation. Preserve reactive snapshots and persisted context/order.
- Resolver selection requires both title and artist, confidence >= 0.60, configured priority, then confidence. Use shared `ResolverCoordinator` and registry dispatch. `.axe` implementations remain the source of plugin behavior; use host glue to execute them.
- Resolve visible/lookahead tracks and metadata-only tracks before playback. Preserve Android source routing: MusicKit WebView, Spotify Connect and Media3 for local/direct audio.
- MusicKit polling stays nonblocking. End detection uses fresh polling data; avoid catalog preload during active playback. Preserve Media3 foreground survival and Chromium audio-focus ownership for external playback.
- Spotify wake first uses media buttons, with launch fallback for a killed process. Verify current device IDs and bound retries.
- Sync preserves local-only flags, source/mirror links and tombstones. Read [multi-device behavior](docs/multi-device-sync.md) and the production `sync/` classes before changing propagation. Identity/merge behavior must agree with Desktop; incomplete fetches/catalog gaps cannot prove deletion.
- Shared platform services use injected interfaces/lambdas and existing expect/actuals. Preserve coroutine cancellation, public module boundaries and DataStore/SQLDelight ownership.
- Shared Ktor retries transport errors only. Preserve MusicBrainz serialization/1100ms spacing, Retry-After cooldowns and the global User-Agent.
- OAuth uses state and PKCE, per-flow verifiers and encrypted token storage. BuildConfig values are extractable; secrets belong in per-user storage/local properties or CI. Preserve HTTPS-only transport, SSRF/XXE guards and release signing requirements. See [SECURITY](SECURITY.md).
- `scripts/apple-music-token.py` maintains the Android local developer token; CI has a separate secret/expiry check. Developer-token expiry is distinct from user sign-in.

## Tests and docs

Tests use production shared Kotlin code, JUnit/Kotlin assertions and coroutines at actual boundaries. Keep fewer than 200 cases and consolidate related scenarios. Measure shared-code coverage and validate selected assertions with targeted mutations. Android APIs used by JVM tests may need default-value stubs in the shared test configuration.

[README](README.md) covers setup/features; [publishing](docs/play-store-publishing.md) covers release operation. Keep one common instruction source: AGENTS.md links to this file. During cleanup follow root PLAN.md; commit by step and publish only to the dedicated fork branch.
