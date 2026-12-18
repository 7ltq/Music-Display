# Music Display 

**A modern, client-side music HUD for Minecraft with karaoke lyrics, in-world lyrics, and Apple Music-inspired visuals.**

Music Display brings your music into Minecraft with a compact Mini HUD, an expanded player, album artwork, playback information, and animated lyrics. Its Liquid Glass-inspired interface uses colors extracted from the current album cover.

## Update 1.0.9

Playback buttons and the close button activate on left-button release. Release outside to cancel. Both HUDs now use neutral white seek progress, circular handles and native Liquid Glass controls. The expanded player also has an app-volume slider when Windows exposes a supported Spotify, Apple Music or iTunes audio session. This controls the music app's Windows mixer volume rather than master volume. It is unavailable for web players and unsupported sources.

Covers crossfade and album colors transition gradually on song changes. Sustained-word effects use cached glyph metrics and fewer glow draws. GUI improvements without WalksyLib are deferred.

## Update 1.0.8

Native WalksyLib Liquid Glass is available for expanded player buttons, the seek slider and the close button. Configure these under Appearance > Liquid Glass. Mini HUD glass is optional. The controls inherit WalksyLib appearance until their native glass editors are customized.

Click a synchronized lyric line in the expanded player to seek to it. The configured lyric offset is accounted for. Cyrillic lyrics use the existing Poppins and Noto Sans font files through WalksyLib text rendering.

Line timestamps from the original lyrics source remain unchanged when matching word timings are added. The original 1.0.5 line-only highlight pacing is retained, and sustained-word glow and movement are softer.

## Word-level karaoke

Each word uses its own begin and end timestamps. Sustained words fill slowly and gain a soft duration-based glow, lift and subtle scale. Words sung for less than half a second have no added glow. The highlight is linear within each word. Glow builds toward the word end and decays afterward.

The mod reads Enhanced LRC timestamps and uses the public [AMLL TTML API](https://amll.dev/reference/http-api/overview.html) when LRCLIB provides line timings only. Track title and artist are sent to the lyrics services. Availability depends on the song and the database. When word timings are unavailable, estimated timing preserves the animated karaoke wave. Duration-based sustained-word glow is reserved for source word timings. Source timing accuracy remains dependent on the supplied lyrics.

## Features

Version 1.0.5 speeds up the single instrumental dot highlight and gives its growth a softer easing curve with a small settling motion. Replay tutorial is a native button on the right edge of the Music Display settings.

Version 1.0.4 adds an English setup guide inside WalksyLib. On first launch, a native notification appears in the top-right corner with a sound and stays until clicked. The guide follows the selected WalksyLib appearance, glass and accent settings. It covers mini HUD scale, width and position, the big HUD, lyrics and shortcuts. The final forward arrow completes setup. Reopen it with Replay tutorial on the right side of the settings.

Version 1.0.3 shows a single three-dot countdown over each instrumental interval. Each dot grows and lights once from left to right, then the indicator collapses before timed vocals resume. Timing follows the playhead, including after seeking. Version 1.0.2 introduced the stronger moving album-color backgrounds.


- **Mini HUD** — A compact player with song title, artist, album artwork, progress, and lyrics.
- **Expanded HUD** — A larger music view with lyrics, album artwork, and playback controls.
- **In-World Lyrics** — Display lyrics as floating text in the Minecraft world.
  - **Around You:** Short groups of words appear near the player.
  - **Sky:** Lyrics appear at different positions farther away.
- **Karaoke animations** — Word highlighting, waves, and smooth lyric transitions when timed lyrics are available.
- **Plain lyrics fallback** — Display unsynchronized text when a song has no timed lyrics, instead of showing only the music note.
- **Animated album-color backgrounds** — Soft, flowing, multicolored visuals inspired by Apple Music.
- **WalksyLib settings and live preview** — Adjust and preview your music HUD.
- **Multilingual lyrics** — Unicode support for multiple writing systems, including Cyrillic.

## Music Sources

- **Spotify** — Song metadata and playback information via Windows media integration.
- **Apple Music (Windows)** — Support through the same Windows media integration; functionality may vary by app version and media-session availability.
- **Lyrics** — Fetched from LRCLIB when available. Timed lyrics are needed for accurate karaoke highlighting.

**SoundCloud support is being explored and is not included in this release.**

## Installation for Minecraft 26.4

1. Use Minecraft Java **26.4** with Java 25 and Fabric Loader 0.20.1 or later on Windows x64.
2. Install both [Fabric API 0.169.3+26.4](https://modrinth.com/mod/fabric-api/version/QTMtwM7B) and [WalksyLib 2.0.10+26.4](https://modrinth.com/mod/walksylib/version/YTq4eCYX). Mod Menu is optional.
3. Put the built `Musicdisplay.jar` in the same `mods` folder. Remove the older Music Display JAR and keep your configuration. The release tagged `music` is for 26.3.
4. Start Minecraft and play a track in a supported Windows player.

Press **I** to expand the player and **O** for WalksyLib settings. If Friends and Music Display both use O, **Ctrl+O** opens Friends during gameplay. You can rebind either shortcut. Open chat to use the mini player's buttons and seek bar. In **Lyrics**, enable **3D In-World Lyrics** and choose **Around You** or **Sky**.

## Building and testing

Run `build.bat` on Windows with JDK 25 and the .NET 8 SDK. To build manually with Gradle 9.8.2, run these commands from the repository root.

```powershell
dotnet publish WindowsMediaBridge/WindowsMediaBridge.csproj -c Release -r win-x64 --self-contained true
gradle clean build
```

The client JAR in `build/libs` includes the self-contained Windows bridge. The sources JAR is for developers. See [the port and test notes](PORT-26.4.md) for running the client tests.

## Notes

- Lyrics availability and synchronization depend on the track and the data provided by LRCLIB and Windows.
- When timed lyrics are unavailable, Music Display can show plain lyrics if available.
- Music Display is client-side; it does not require a server installation.

## Credits

Created by **7ltq x Codex**.

Project icon designed by my mom.

Some in-world lyrics rendering ideas and components are adapted from **Lyrics in the Sky**. The bundled Poppins and Noto Sans fonts are distributed under the [SIL Open Font License](src/main/resources/assets/dualmusichud/font/ofl.txt).

## License

See [LICENSE](LICENSE) for licensing information.
