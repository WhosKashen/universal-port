# Technical Feasibility Analysis

This document states what Universal Port can and cannot do. Nothing here is aspirational marketing: a capability is only listed as "supported" once its adapter is implemented **and** tested on real ARM64 hardware.

## The core constraint

A compiled Windows game is x86 or x86-64 machine code that calls Win32, DirectX and other Windows APIs. An Android phone runs ARM64 code on Android's Bionic libc with OpenGL ES / Vulkan. Three things therefore decide whether a "native port" is possible:

1. **Is source (or an engine export path) available?** Without source or an official export, native ARM64 code cannot be produced. Machine-code translation (Box64, FEX) and API translation (Wine) are emulation or compatibility layers, which this project does not use.
2. **Does the engine have an Android target?** Unity, Godot, Unreal, GameMaker, Ren'Py, RPG Maker MV/MZ (web based) and SDL-based engines all have Android paths. Custom engines may not.
3. **Can the assets be reused legally and technically?** Assets generally can be (textures, audio, scripts), but format conversion may be needed.

A shipped EXE alone never satisfies (1).

## Per-engine assessment

| Engine | Source needed? | Native Android path | Realistic outcome from a shipped Windows build only |
|---|---|---|---|
| SDL2/SDL3 C/C++ | Yes | SDL has an official Android target | Port possible **if source exists**; EXE alone is not enough |
| Custom C/C++ | Yes | Per-project porting (replace Win32/D3D with SDL/GLES) | Source-only. This is the OpenSpades model |
| Godot | Project or PCK | Godot Android export templates | Often feasible: a `.pck` can be extracted/loaded by a matching Android export template of the **same Godot version**, if not encrypted |
| Unity (Mono) | No source | Unity Android player | The Windows build contains compiled scripts and serialized assets, not a Unity project. A rebuild needs the Android player runtime (proprietary, per-version), IL2CPP/Mono ARM64 libs, and shaders recompiled for mobile. High effort, uncertain, license-sensitive |
| Unity (IL2CPP) | No source | Same | Game logic is native x86-64 code. It cannot be re-targeted without original project |
| Unreal | Project | Unreal Android target | Needs the full project and the same engine version. Shipped builds are not enough |
| GameMaker | Project preferred | GameMaker Android runner | `data.win` can be reused with the Android runner for some versions; version-specific and licence-sensitive |
| RPG Maker MV/MZ | Game folder | Web assets in a WebView/Cordova wrapper | Feasible: assets are HTML/JS |
| RPG Maker XP/VX/Ace | Game folder | Needs an RGSS reimplementation (mkxp-z has an Android port) | Feasible with an existing runtime; legal and compatibility checks apply |
| Ren'Py | Game folder | Official Android packaging | Feasible with matching Ren'Py version |
| MonoGame/XNA | Source preferred | MonoGame Android target | .NET assemblies can be decompiled but this is fragile; source is strongly preferred |
| Electron | Game folder | WebView wrapper | Possible for pure web content; native Node modules block it |
| Cocos2d | Source | Cocos has Android support | Source required |
| Live2D Cubism | n/a | Cubism SDK for Android | Optional rendering module only; it is not a game |

## Honest limits

* Arbitrary x86-64 machine code cannot be recompiled to ARM64. There is no tool that does this correctly in general.
* Unity and Unreal games on a phone with a Unisoc T606 (the stated target device) will often be too heavy even if ported.
* Building Unity or Unreal projects on a phone is not realistic: those toolchains do not run on Android.
* DRM-protected games are out of scope; the project does not bypass DRM.
* Proprietary engine runtimes (Unity player, Unreal, Live2D Cubism Core) cannot be redistributed in this repository. The app can only tell the user what to obtain.

## Realistic Phase outcomes

* **Phase 1 (done in this commit)**: import, analysis, engine detection and honest reports. All of this runs on-device, on any ARM64 Android phone, with no build toolchain.
* **Phase 2**: infrastructure for NDK/CMake builds. On-device compilation requires an ARM64 clang toolchain (Termux-style) that is large and heavy for a 4 to 6 GB phone. The design keeps a "build backend" interface so that a local toolchain, or later an optional external machine, can be plugged in. Nothing is mandatory-cloud.
* **Phase 3**: OpenSpades (C++/SDL2, open source) is the first real port. It is a known quantity, and an Android port already exists upstream, so it validates the pipeline instead of requiring new engine work.

## Device note

Target: TECNO Spark Go 2024, Unisoc T606, Mali-G57 MP1, Android 13, arm64-v8a. Expect OpenGL ES 3.2 and Vulkan 1.1 and weak GPU performance. Low-memory build mode and resolution scaling are design requirements, not extras.
