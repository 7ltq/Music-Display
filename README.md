# Music Display 1.0.7 for 26.1, 26.1.1, 26.1.2

Full feature backport of Music Display 1.0.7+26.4, including the English WalksyLib tutorial, persistent clickable first-launch notification, right-side Replay tutorial button, single instrumental dot countdown, stronger animated album colors, mini and expanded HUD, Windows music integration and both in-world lyrics modes.

Windows x64. Fabric Loader 0.20.1+. Install Fabric API 0.155.5+26.1.2 and WalksyLib 2.0.10+26.1-26.1.2 separately. Java 25 or newer is required. Press O for settings and I for the expanded player. Existing user keybindings are preserved.

Build using JDK 25, .NET 8 SDK and Gradle 9.8.2. Run dotnet publish WindowsMediaBridge/WindowsMediaBridge.csproj -c Release -r win-x64 --self-contained true, then gradle build. The release JAR is in build/libs. Version 1.21.11 requires the remapped JAR, without the sources suffix.

Run gradle -Pqa runClientGameTest for isolated OpenGL client verification. The tests use synthetic media and an isolated bridge directory. Actual Apple Music playback and live multiplayer have not been retested for these backports.

Source base https://github.com/7ltq/Music-Display at f360b7192600a401d8395175a5fff8ea94bb5ed1. Backport adaptations are included in this source package.

Word timings are read from Enhanced LRC and TTML. When LRCLIB provides only line timestamps, the mod searches the public AMLL TTML API. Title and artist are sent to the lyrics services. Without word timings, an estimated karaoke wave remains available. Sustained-word glow uses source word timings only.
