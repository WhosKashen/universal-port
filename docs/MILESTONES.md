# Milestones

| # | Milestone | Exit criterion | State |
|---|---|---|---|
| M1 | Phase 1 foundation: launcher, SAF import, ZIP extraction, PE analysis, engine detection, reports | App installs and analyzes a real game folder on the target phone; analyzer unit tests pass in CI | Analyzer, engine detection, reports, ZIP importer: compiled and 17 unit tests pass on a JVM, and the PE parser was run on real x86/x64/ARM64 EXEs. **Not yet verified**: Compose UI, SAF import, library storage, Gradle/APK build, anything on a device |
| M1.1 | 7Z and RAR extraction | Large 7z/rar imports work | Not started (needs a library decision; see below) |
| M2 | Native build infrastructure: NDK/CMake integration, dependency cache, build logs, low-memory mode, `BuildBackend` interface | A hello-world ARM64 `.so` builds through the pipeline | Not started |
| M3 | First port: OpenSpades | Compiled, launched and played on the target phone | Not started |
| M4 | Adapters: SDL, custom C/C++, Godot | Each adapter proven on at least one real game | Not started |
| M5 | Specialized: Live2D, Ren'Py, RPG Maker, then Unity/Unreal feasibility | Per adapter | Not started |
| M6 | Testing, optimization, backup/restore, device matrix | Presets and diagnostics verified on hardware | Not started |

## Open decisions

* **7Z/RAR**: `commons-compress` (Apache-2.0) handles 7z (pure Java, slow on huge archives). RAR needs a native library; `unrar` has a restrictive license that forbids building a RAR compressor but allows extraction, and its compatibility with this project's eventual license must be checked. Until decided, the importer rejects 7Z/RAR with a clear message rather than pretending.
* **Project license**: deliberately not chosen yet (per the spec). Choose before accepting outside contributions.
* **On-device compiler**: Termux-style clang on Android 13 is possible but heavy; evaluate in M2 against the phone's RAM and storage.
