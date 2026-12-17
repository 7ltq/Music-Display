# Music Display 1.0.1+26.4

The 26.3 source at 1391871 predates parts of the [published 26.3 release](https://github.com/7ltq/Music-Display/releases/tag/music). This port builds on 62e0a42. Missing implementation and assets were recovered from that release, including the two 3D lyric modes, animated palette layers, mini controls, unsynced text, fonts and the Windows media-key fallback. The reference JAR has SHA-256 `90af0cf086fe36c29c76b8d067c3a6d0c96ee415bba00692d5e33552b343c714`.

Minecraft 26.4 uses texture providers and different render pipelines. The lyrics pass uses the current frame's camera state, depth buffer and font textures. The HUD editor uses Minecraft's current arrow and Shift constants. The expanded player keeps its controls clear of the progress bar on small screens. With the default key conflict, O reaches the in-game settings and Ctrl+O remains available for Friends. Neither binding is overwritten.

## Local verification

The Windows x64 packaged client passed in Minecraft 26.4 on Java 25 with Loader 0.20.1, Fabric API 0.169.3+26.4 and WalksyLib 2.0.10+26.4. The OpenGL run used only the required mods. The Vulkan run also loaded Mod Menu 22.0.0-rc.1. Both used the fixed Fabric test window.

- The bundled Windows bridge captured live Spotify metadata and cover art. LRCLIB returned timed text. Availability depends on the song.
- The tests then substituted a local track and multilingual text for repeatable rendering. They checked native Walksy settings, preview, HUD positioning and persistence, plain text, karaoke, both world modes, I and O.
- Both players queued previous, play/pause, next and seek commands in an isolated directory. Tests did not change actual playback, trigger system media keys, change volume, or test Apple Music.
- Screenshots were checked locally. No user media, screenshots, logs or credentials are part of the repository.

## Repeating the checks

After building as described in the README, use PowerShell in the project root. Copy the JAR outside the build folder before cleaning.

```powershell
Copy-Item build/libs/Musicdisplay.jar ../MusicDisplay-test.jar
gradle clean
gradle -Pqa '-PqaJar=../MusicDisplay-test.jar' runClientGameTest
gradle -Pqa '-PqaJar=../MusicDisplay-test.jar' -PqaBackend=vulkan -PqaMenu runClientGameTest
```

Add `-PqaLive=true` to a test command to capture a single Windows media snapshot with Spotify playing and request lyrics for that track. This mode requires usable metadata and artwork. The standard fixture-only run skips the bridge. The game test directory under `build/run` is temporary. For a test against sources, omit `-PqaJar` and publish the Windows bridge first.
