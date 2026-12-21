# Windows-compatibility backend: feasibility notes (2026-12-22)

Research only. Nothing here has been tested on the target phone. Version numbers, asset URLs and checksums are deliberately absent: they must be taken from real upstream releases at packaging time, never written from memory.

## What a Wine + Box64 backend needs on Android

| Piece | Finding | Source |
|---|---|---|
| Box64 | MIT licensed. Supports Wine64 and Proton. 32-bit Windows parts need Box86. Wine WOW64 mode is described as experimental. | [ptitSeb/box64](https://github.com/ptitSeb/box64) |
| Userland | Winlator runs an Ubuntu 20.04 root filesystem under PRoot, with Wine, Box86/Box64, Mesa (Turnip/Zink/VirGL), DXVK, VKD3D and D8VK. The repo is Apache-2.0. | [winebox64/winlator](https://github.com/winebox64/winlator) |
| Stated minimum | That project lists Snapdragon 460+, Adreno 610+, Vulkan 1.1+, 1 GB free RAM. Mali is not mentioned. | same |
| Mali path | Community builds use a Vulkan wrapper over the system driver plus a BCn texture layer. One guide says this was verified on Mali-G57, and that without it many DirectX games crash or show black textures. | [Bannerlator graphics guide](https://raw.githubusercontent.com/The412Banner/Bannerlator/master/docs/graphics-wrappers-guide.md) |
| Why Mali needs workarounds | Mali drivers lack BCn texture formats and `shaderClipDistance`; the Vortek design decompresses on the CPU and strips clip distances, with possible visual glitches. | [Vortek internals](https://dev.to/possiblyquestionable/vortek-internals-part-2-driver-specific-workarounds-2d8l) |

## Consequences for this project

1. **Turnip is out for this phone.** It targets Adreno only; the resolver already refuses it on the Mali-G57. The Mali route is a Vulkan wrapper over Android's own driver, plus BCn handling. Both are community projects whose licenses and release assets still need checking.
2. **A glibc root filesystem is required.** Wine and Box64 expect glibc; Android uses bionic. The rootfs is a large component (hundreds of MB) and must be installable, versioned and removable by the component manager. The 4 GB RAM and Unisoc T606 (2x Cortex-A75 + 6x Cortex-A55) are tight for this.
3. **Executing downloaded binaries is the hard platform problem.** Android 10+ blocks exec from app-private storage for apps targeting API 29 or higher; this is general Android knowledge and has not been tested here. Our app targets API 34. The options are targeting API 28 for the compatibility build (sideload only, not Play Store) or shipping executables inside the APK's native library directory. This must be decided and proven with a tiny test binary before any Wine package is built.
4. **The `arch` check needs refining.** A rootfs/Wine package is arm64 but contains x86 payloads; manifests need a separate field for the guest architecture.
5. **Performance claims stay unmade.** MiSide is a Unity DirectX title. Whether any Windows Unity game reaches playable speed on a Mali-G57 with 4 GB RAM is unknown until measured.

## Proposed order (each step ends with a real test on the phone)

1. Exec spike: a harmless arm64 binary, delivered as a component, executed from the chosen location on Android 13. Pass/fail decides item 3 above.
2. Package a glibc rootfs plus Box64 from upstream release assets; run a Linux "hello world" through Box64.
3. Add Wine64; run a trivial Windows console program.
4. Add the Mali graphics path and try a small DirectX 9/11 sample before any commercial game.

## Open items (not verified)

* Exact current Box64, Wine, DXVK releases and their asset names.
* License and redistribution terms of each community graphics wrapper and BCn layer; Wine's LGPL requires offering source.
* Whether the Winlator-derived Mali builds can be used as references legally and technically.
