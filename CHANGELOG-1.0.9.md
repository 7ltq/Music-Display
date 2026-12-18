# Music Display 1.0.9

- Player close, previous, play/pause and next now activate on left-button release over the pressed control. Releasing outside cancels the action.
- Applied the same release behavior to Mini HUD playback buttons.
- Made seek handles circular in both HUDs.
- Changed seek progress to a neutral white Apple Music-style fill instead of the WalksyLib accent color.
- Added native WalksyLib Liquid Glass to Mini HUD playback buttons and seek controls.

- Added a short vertical native glass app-volume slider beside Next for Windows Spotify, Apple Music and iTunes audio sessions, without changing master volume. The slider appears while Windows exposes a matching audio session.
- Added cover crossfades and gradual album-color transitions.
- Cached lyric glyph metrics and reduced sustained-word glow overdraw.

The full Mini HUD glass background remains optional. GUI work without WalksyLib is deferred. Matching WalksyLib and Fabric API are required.
