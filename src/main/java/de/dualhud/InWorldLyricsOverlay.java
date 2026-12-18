package de.dualhud;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;

final class InWorldLyricsOverlay {
   private static long lastLineStart = Long.MIN_VALUE;
   private static String lastTrack = "";
   private static int slot;

   private InWorldLyricsOverlay() {
   }

   static void render(GuiGraphicsExtractor gfx, Minecraft mc, HudConfig cfg) {
      if (mc.player != null && mc.level != null && mc.gui.screen() == null) {
         MediaBridge.Track track = MediaBridge.get(cfg);
         if (track != null && track.playing()) {
            long time = Math.max(0L, track.positionMs() + cfg.lyricOffsetMs);
            LyricsService.TimedLine active = LyricsService.timedLine(time, track.durationMs());
            if (LyricsService.vocalActive(active, time) && !active.text().isBlank()) {
               String id = track.title() + track.artist();
               if (!id.equals(lastTrack)) {
                  lastTrack = id;
                  lastLineStart = Long.MIN_VALUE;
                  slot = 0;
               }

               if (active.startMs() != lastLineStart) {
                  lastLineStart = active.startMs();
                  slot = (slot + 1) % 3;
               }

               int sw = gfx.guiWidth();
               int sh = gfx.guiHeight();
               if (sw >= 100 && sh >= 80) {
                  int[] xs = new int[]{50, 57, 44};
                  int[] ys = new int[]{38, 43, 49};
                  String lyric = active.text();
                  int maxWidth = Math.round(sw * 0.58F);

                  while (lyric.length() > 2 && mc.font.width(lyric) > maxWidth) {
                     lyric = lyric.substring(0, lyric.length() - 2) + "…";
                  }

                  int width = mc.font.width(lyric);
                  int x = Math.max(8, Math.min(sw - width - 8, sw * xs[slot] / 100 - width / 2));
                  int y = Math.max(10, Math.min(sh - 20, sh * ys[slot] / 100));
                  WordKaraoke.draw(gfx,active,lyric,0,time,x,y,10,UiTheme.accent(cfg),false);
               }
            }
         }
      }
   }
}
