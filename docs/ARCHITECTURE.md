# Architecture

## Layers

```
Launcher UI (Compose)
   |
Import ──► Library (Room-free JSON store) ──► Analyzer ──► Report
                                                  |
                                          EngineAdapter registry
                                                  |
                                   PortingPipeline (state machine)
                                                  |
                                      BuildBackend (interface)
                                       /          |          \
                                 Local NDK    External PC   (future)
```

## Phase 1 modules (implemented)

| Package | Responsibility |
|---|---|
| `launcher` | Compose UI: library list, import button, game detail and compatibility report |
| `importer` | SAF folder/file/archive import, ZIP extraction with zip-slip protection, progress, cancel, SHA-256 integrity, duplicate detection, storage estimate |
| `analyzer` | `PeParser` (reads PE headers without ever executing), `FileScanner`, `EngineDetector` (rule based), `CompatibilityReport` generator |
| `engines` | `EngineAdapter` interface and one detection-only adapter per engine. Adapters declare what they can really do via `Capability` flags |
| `porting` | `PortStatus` enum, pipeline state model. Phase 2 fills in the builders |

Pure logic (`analyzer`, parts of `importer`) has no Android dependency so it can be unit tested on a plain JVM.

## Library storage

```
<app files>/library/<gameId>/
    original/        imported files, treated as read-only
    meta.json        name, engine, status, hashes, import time
    report.json      last compatibility report
    work/            Phase 2 build workspace (isolated per game)
```

Builds and imported games stay in app-private storage, never in the Git repository.

## Engine adapter contract

```kotlin
interface EngineAdapter {
    val engine: Engine
    fun detect(scan: ScanResult): Detection?          // confidence + evidence
    fun assess(scan: ScanResult, pe: List<PeInfo>): Assessment
    val capabilities: Set<Capability>                 // DETECT_ONLY until proven
}
```

An adapter is only allowed to report `Capability.BUILD` after it has produced and launched a real port. Until then the UI shows "Detection only".

## Status rules

`SUCCESSFULLY_PORTED` can only be set by a test step that launched the game on a device. Producing an APK sets at most `BUILT_UNTESTED` (displayed as "Building / needs testing").

## Security

* Imported EXEs are parsed as bytes and never executed.
* Archive entries are normalized and rejected if they escape the target directory.
* Everything is stored under app-private storage; nothing is uploaded.
