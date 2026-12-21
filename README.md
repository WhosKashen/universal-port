# Universal Port

An Android app (Kotlin + NDK) for importing your own Windows PC games, analyzing them, and working toward **native ARM64 Android ports**. As of 2026-12-22 it is also growing an **optional** Windows-compatibility backend (Wine + Box64) with a signed component manager. Translation-based execution is always labelled as such, never as a native port.

> **Status: early.** Phase 1 source exists. The analysis and ZIP-extraction logic compiles and passes its unit tests on a JVM. CI builds the APK and the tests pass; the app has been confirmed to run on a real ARM64 phone, but only lightly tested. Nothing is "supported" yet. See [docs/MILESTONES.md](docs/MILESTONES.md).

## What it does today (Phase 1)

* Import a game folder, a single file, or a ZIP through Android's Storage Access Framework.
* Safe extraction with progress, cancellation, SHA-256 hashes and duplicate detection.
* Read PE headers of `.exe`/`.dll` files **without executing them**: architecture, imports, subsystem.
* Detect the engine (Unity, Unreal, Godot, GameMaker, RPG Maker, Ren'Py, SDL, MonoGame/XNA, Cocos, Electron, Live2D assets).
* Produce an honest compatibility report: what was found, what is missing, and why a native port is or is not realistic.

## What it does not do

* Convert arbitrary EXEs to ARM64. That is impossible without source or an engine export path. See [docs/FEASIBILITY.md](docs/FEASIBILITY.md).
* Bypass DRM or redistribute proprietary engine SDKs.

## Building

Requirements: JDK 17+, Android SDK (API 34), NDK r26+.

```
./gradlew :app:testDebugUnitTest   # analyzer tests (JVM)
./gradlew :app:assembleDebug       # debug APK for arm64-v8a
```

The Gradle wrapper jar is not committed yet; the CI workflow generates it. On a phone-only setup, run the **Build** workflow from the GitHub Actions tab and download the APK artifact. The workflow builds only the app. It never receives your game files.

## Layout

See [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md). Game files and build output live in app-private storage on the device, never in this repository.

## Contributing

See [CONTRIBUTING.md](CONTRIBUTING.md). Do not commit game files, proprietary assets or SDK binaries.

## License

Not chosen yet.
