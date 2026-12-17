package de.dualhud;

import net.minecraft.client.gui.GuiGraphicsExtractor;

/** Shared instrumental indicator, with a soft travelling highlight. */
final class InterludeDots {
    private InterludeDots() {}

    static boolean visible(MediaBridge.Track track, long position) {
        return DualMusicHud.config() != null && DualMusicHud.config().lyricsEnabled
            && track != null && track.playing() && position < track.durationMs()
            && LyricsService.hasSyncedLyrics()
            && !LyricsService.vocalActive(LyricsService.timedLine(position, track.durationMs()), position);
    }

    static float brightness(int dot, double seconds) {
        double phase = (seconds / 1.8 - dot / 3.0) % 1.0;
        if (phase < 0) phase += 1;
        double distance = Math.min(phase, 1 - phase);
        double pulse = Math.max(0, 1 - distance / .34);
        return (float)(pulse * pulse * (3 - 2 * pulse));
    }

    static void draw(GuiGraphicsExtractor graphics, float x, float y, float diameter, long position) {
        for (int i = 0; i < 3; i++) {
            float light = brightness(i, position / 1000.0);
            int color = AlbumPalette.alpha(0xFFFFFFFF, Math.round(78 + 177 * light));
            float left = x + i * diameter * 1.65f;
            if (!WalksyUiBridge.rounded(graphics, left, y, diameter, diameter, diameter / 2, color, color)) {
                int size = Math.max(3, Math.round(diameter));
                for (int row = 0; row < size; row++) {
                    double dy = row + .5 - size / 2.0;
                    int inset = (int)Math.ceil(size / 2.0 - Math.sqrt(Math.max(0, size * size / 4.0 - dy * dy)));
                    graphics.fill(Math.round(left) + inset, Math.round(y) + row,
                        Math.round(left) + size - inset, Math.round(y) + row + 1, color);
                }
            }
        }
    }
}
