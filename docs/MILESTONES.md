# Milestones

| # | Milestone | Exit criterion | State |
|---|---|---|---|
| M1 | Phase 1 foundation: launcher, SAF import, ZIP extraction, PE analysis, engine detection, reports | App installs and analyzes a real game folder on the target phone; analyzer unit tests pass in CI | CI green (unit tests + debug APK). User reports the APK works on the TECNO Spark Go 2024. Not yet recorded: which games/engines were tried and whether reports looked right |
| M1.1 | 7Z and RAR extraction | Large 7z/rar imports work | Not started (needs a library decision; see below) |
| M2 | Native build infrastructure: NDK/CMake integration, dependency cache, build logs, low-memory mode, `BuildBackend` interface | A hello-world ARM64 `.so` builds through the pipeline | Not started |
| M3 | First port: OpenSpades | Compiled, launched and played on the target phone | Not started |
| M4 | Adapters: SDL, custom C/C++, Godot | Each adapter proven on at least one real game | Not started |
| M5 | Specialized: Live2D, Ren'Py, RPG Maker, then Unity/Unreal feasibility | Per adapter | Not started |
| M6 | Testing, optimization, backup/restore, device matrix | Presets and diagnostics verified on hardware | Not started |

## Direction change (2026-12-22)

The owner decided to add an **optional Windows-compatibility backend (Wine + Box64)** next to the native-port path, plus a Winlator-style signed component manager (see the master prompt). The native-port work above stays. The compatibility path is always labelled as translation, never as a native port.

| # | Milestone | Exit criterion | State |
|---|---|---|---|
| C1 | Component engine: manifest parser, SHA-256 + ECDSA verification, dependency/conflict resolver, safe ZIP extraction, transactional installer with version switch, disable, uninstall, cleanup | Unit tests pass in CI | Done: compiled and 12+ unit tests pass in CI |
| C2 | Repository client + resumable downloader, Components UI | Real download of a harmless test package on the phone | Code done; resume, signature and end-to-end install pass CI tests against a local test server. Uses HttpURLConnection, not OkHttp/WorkManager/Room yet (no background downloads, no Downloads tab). **Not tried on the phone**: no repository is published, `RepoConfig` is empty |
| C3 | Settings screen (persistent), runtime device detection (Vulkan/GLES/ABI/storage) | Values shown correctly on the TECNO Spark Go 2024 | Code done and builds; minimal settings (5 switches). Not yet checked on the phone. Vulkan extensions not read |
| C4 | Wine/Box64 packages (real upstream releases, real checksums, real signing key) | Components install; backend still reports unavailable until a game launches | Not started. No component URLs or checksums exist yet and none will be invented |

## Open decisions

* **Repository signing key and hosting**: someone must generate the ECDSA P-256 key pair and host the signed index. The app only embeds the public key.
* **Which Wine/Box64 builds to ship** and their licenses (LGPL/MIT mix) must be checked before packaging.
* **Mali-G57**: Turnip is Adreno-only and is gated by the resolver's GPU vendor check; Panfrost/PanVK need on-device validation before being offered.

* **7Z/RAR**: `commons-compress` (Apache-2.0) handles 7z (pure Java, slow on huge archives). RAR needs a native library; `unrar` has a restrictive license that forbids building a RAR compressor but allows extraction, and its compatibility with this project's eventual license must be checked. Until decided, the importer rejects 7Z/RAR with a clear message rather than pretending.
* **Project license**: deliberately not chosen yet (per the spec). Choose before accepting outside contributions.
* **On-device compiler**: Termux-style clang on Android 13 is possible but heavy; evaluate in M2 against the phone's RAM and storage.
