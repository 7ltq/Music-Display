# Music Display 1.0.7

- Fixed word highlight clipping at translated and scaled HUD positions.
- Restored the karaoke letter wave for tracks with line timestamps only.
- Preserved accurate per-word progress and duration-based glow when word timings are available.
- Estimated fallback timings animate the normal wave without claiming precise word timing or sustained-word glow.
- Fixed mini HUD wrapping by measuring the same font and size used for rendering.
- Added clipping to keep lyrics inside the mini HUD and expanded player's lyrics area.
- Added regression checks for the 250-pixel HUD width, 80% scale, 184% lyric scale, line-only lyrics and long text.

Fabric API and the matching WalksyLib version remain required. Restart Minecraft after replacing the mod JAR.
