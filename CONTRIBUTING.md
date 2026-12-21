# Contributing

* Never commit commercial game files, proprietary assets, imported archives, private user data, or restricted SDK binaries (Unity player, Unreal, Live2D Cubism Core, FMOD, Wwise).
* One engine adapter per package under `app/.../engines/`. An adapter must not claim `BUILD` capability until it has produced a port that launched on real ARM64 hardware.
* Pure analysis logic gets JVM unit tests under `app/src/test`. Use synthetic fixtures generated in code, not real game binaries.
* Never add code that executes imported EXEs or bypasses DRM.
* Explain failures honestly in reports; do not hide limitations to make a game look compatible.
* No project license has been chosen yet; do not add a LICENSE file in a PR.
