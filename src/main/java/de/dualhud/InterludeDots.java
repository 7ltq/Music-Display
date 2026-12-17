package de.dualhud;

import net.minecraft.client.gui.GuiGraphicsExtractor;

/** Shared instrumental indicator, with a single countdown to the next vocal line. */
final class InterludeDots {
    private InterludeDots() {}

    static boolean visible(MediaBridge.Track track, long position) {
        return DualMusicHud.config() != null && DualMusicHud.config().lyricsEnabled
            && track != null && track.playing() && position < track.durationMs()
            && LyricsService.hasSyncedLyrics()
            && !LyricsService.vocalActive(LyricsService.timedLine(position, track.durationMs()), position);
    }

    static float progress(long position, long start, long end) {
        return Math.max(0, Math.min(1, (position - start) / (float)Math.max(1, end - start)));
    }

    private static float smooth(float value) {
        float t = Math.max(0, Math.min(1, value));
        return t * t * (3 - 2 * t);
    }

    static float brightness(int dot, float progress) {
        return smooth((progress * 3 - dot) / .78f);
    }

    static float size(int dot, float progress) {
        float t = Math.max(0, Math.min(1, (progress * 3 - dot) / .78f));
        float rise = 1 - (float)Math.pow(1-t, 3);
        return 1 + .35f * rise + .055f * (float)Math.sin(Math.PI*t);
    }

    static long[] interval(long position, long duration) {
        var active = LyricsService.timedLine(position, duration);
        long start = active == null ? 0 : LyricsService.vocalEndMs(active);
        long end = duration;
        for (var line : LyricsService.upcoming(position, duration, 2)) {
            if (line.startMs() > position) {
                end = line.startMs();
                break;
            }
        }
        return new long[]{start, Math.max(start + 1, end)};
    }

    static void draw(GuiGraphicsExtractor graphics, float x, float y, float diameter, long position) {
        var track = MediaBridge.get(DualMusicHud.config());
        if (track == null) return;
        long[] interval = interval(position, track.durationMs());
        long closingMs = Math.min(250, Math.max(1, (interval[1] - interval[0]) / 10));
        float progress = progress(position, interval[0], Math.max(interval[0] + 1, interval[1] - closingMs));
        // Playhead-derived timing also handles seeking, screen changes and long pauses.
        float exit = smooth((interval[1] - position) / (float)closingMs);
        if (exit <= .01f) return;
        for (int i = 0; i < 3; i++) {
            float light = brightness(i, progress);
            int color = AlbumPalette.alpha(0xFFFFFFFF, Math.round((78 + 177 * light) * exit));
            float extent = diameter * size(i, progress) * exit;
            float left = x + i * diameter * 1.85f + (diameter - extent) / 2;
            float top = y + (diameter - extent) / 2;
            if (!WalksyUiBridge.rounded(graphics, left, top, extent, extent, extent / 2, color, color)) {
                int size = Math.max(1, Math.round(extent));
                for (int row = 0; row < size; row++) {
                    double dy = row + .5 - size / 2.0;
                    int inset = (int)Math.ceil(size / 2.0 - Math.sqrt(Math.max(0, size * size / 4.0 - dy * dy)));
                    graphics.fill(Math.round(left) + inset, Math.round(top) + row,
                        Math.round(left) + size - inset, Math.round(top) + row + 1, color);
                }
            }
        }
    }
}
