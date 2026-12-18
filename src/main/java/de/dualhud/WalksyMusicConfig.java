package de.dualhud;

import java.util.List;
import main.walksy.lib.api.WalksyLibApi;
import main.walksy.lib.api.config.Config;
import main.walksy.lib.api.config.option.Category;
import main.walksy.lib.api.config.option.OptionGroup;
import main.walksy.lib.api.config.option.Options;
import main.walksy.lib.api.render.PreviewCanvas;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;

public final class WalksyMusicConfig implements WalksyLibApi {
   private static final Identifier ART = Identifier.fromNamespaceAndPath("dualmusichud", "current_artwork");
   private static HudConfig earlyConfig;
   private static String previewTrackId = "";
   private static String previewActiveKey = "";
   private static String previewActiveText = "";
   private static String previewFadeText = "";
   private static long previewFadeStartNs;
   private static final long PREVIEW_FADE_NS = 650000000L;

   static HudConfig cfg() {
      HudConfig ready = DualMusicHud.config();
      if (ready != null) {
         return ready;
      }

      if (earlyConfig == null) {
         earlyConfig = new HudConfig(FabricLoader.getInstance().getConfigDir().resolve("dual-music-hud.properties"));
      }

      return earlyConfig;
   }

   static void update(Runnable change) {
      change.run();
      cfg().save();
   }

   static int scalePercent() {
      return Math.round(cfg().scale * 100.0F);
   }

   static WalksyMusicConfig.WorldLyricsMode worldMode() {
      try {
         return WalksyMusicConfig.WorldLyricsMode.valueOf(cfg().worldLyricsMode);
      } catch (Exception ignored) {
         return WalksyMusicConfig.WorldLyricsMode.AROUND_YOU;
      }
   }

   static OptionGroup livePreviewGroup() {
      return OptionGroup.builder("Live Preview").option(Options.ofPreview("Now Playing", WalksyMusicConfig::drawPreview).build()).build();
   }

   @Override
   public Config define() {
      return Config.builder()
         .path(FabricLoader.getInstance().getConfigDir().resolve("musicdisplay-walksylib.json"))
         .onSave(() -> cfg().save())
         .category(
            Category.builder("Appearance")
               .group(
                  OptionGroup.builder("General Options")
                     .option(Options.ofButton("Open setup guide", () -> FirstRunGuide.open(cfg().guideCompleted)).description("Set up HUD scale, position, big HUD, lyrics and shortcuts step by step.").build())
                     .option(Options.ofBoolean("Music HUD Enabled", () -> cfg().visible, true, v -> update(() -> cfg().visible = v)).build())
                     .option(Options.ofBoolean("Neutral Glass Cards", () -> cfg().neutralCards, false, v -> update(() -> cfg().neutralCards = v)).build())
                     .build()
               )
               .group(OptionGroup.builder("Liquid Glass")
                  .option(Options.ofBoolean("Player Glass Controls",()->cfg().playerGlass,true,v->update(()->cfg().playerGlass=v)).build())
                  .option(Options.ofLiquidGlass("Player Buttons and Close Button",()->MusicGlass.buttons,main.walksy.lib.api.config.value.LiquidGlass.CLEAR,v->MusicGlass.buttons=v).build())
                  .option(Options.ofLiquidGlass("Player Seek Slider",()->MusicGlass.slider,main.walksy.lib.api.config.value.LiquidGlass.CLEAR,v->MusicGlass.slider=v).build())
                  .option(Options.ofBoolean("Mini HUD Liquid Glass",()->cfg().miniGlass,false,v->update(()->cfg().miniGlass=v)).build())
                  .option(Options.ofLiquidGlass("Mini HUD Glass",()->MusicGlass.mini,main.walksy.lib.api.config.value.LiquidGlass.CLEAR,v->MusicGlass.mini=v).build())
                  .build())
               .group(livePreviewGroup())
               .build()
         )
         .category(
            Category.builder("Edit HUD")
               .group(
                  OptionGroup.builder("HUD Layout")
                     .option(Options.ofButton("Edit HUD Position", () -> {
                        Minecraft mc = Minecraft.getInstance();
                        mc.gui.setScreen(new HudDragScreen(mc.gui.screen()));
                     }).build())
                     .option(Options.<Integer>ofNumber("Mini HUD Width", () -> cfg().width, 280, v -> update(() -> cfg().width = v)).range(240, 380, 5).build())
                     .option(
                        Options.<Integer>ofNumber("HUD Scale", WalksyMusicConfig::scalePercent, 80, v -> update(() -> cfg().scale = v.intValue() / 100.0F))
                           .range(60, 250, 5)
                           .build()
                     )
                     .option(
                        Options.<Integer>ofNumber("Mini HUD Opacity", () -> cfg().miniOpacity, 100, v -> update(() -> cfg().miniOpacity = v))
                           .range(0, 100, 5)
                           .build()
                     )
                     .option(Options.ofButton("Reset HUD Position", () -> update(() -> {
                        cfg().anchor = "BOTTOM_RIGHT";
                        cfg().x = 12;
                        cfg().y = 12;
                     })).build())
                     .build()
               )
               .group(livePreviewGroup())
               .build()
         )
         .category(
            Category.builder("Lyrics")
               .group(
                  OptionGroup.builder("Lyrics Options")
                     .option(Options.ofBoolean("Karaoke Wave", () -> cfg().karaokeWave, true, v -> update(() -> cfg().karaokeWave = v)).build())
                     .option(Options.ofBoolean("Lyrics Focus", () -> cfg().lyricsFocus, false, v -> update(() -> cfg().lyricsFocus = v)).build())
                     .option(Options.ofBoolean("3D In-World Lyrics", () -> cfg().inWorldLyrics, false, v -> update(() -> cfg().inWorldLyrics = v)).build())
                     .option(
                        Options.ofEnum(
                              "World Lyrics Mode",
                              WalksyMusicConfig::worldMode,
                              WalksyMusicConfig.WorldLyricsMode.AROUND_YOU,
                              v -> update(() -> cfg().worldLyricsMode = v.name()),
                              WalksyMusicConfig.WorldLyricsMode.class
                           )
                           .build()
                     )
                     .build()
               )
               .group(livePreviewGroup())
               .build()
         )
         .category(FirstRunGuide.category())
         .build();
   }

   private static void drawPreview(PreviewCanvas canvas) {
      Minecraft mc = Minecraft.getInstance();
      HudConfig config = cfg();
      MediaBridge.Track track = MediaBridge.get(config);
      LyricsService.update(track);
      float scale = canvas.uiScale();
      float x = canvas.x() + 8.0F * scale;
      float y = canvas.y() + 8.0F * scale;
      float w = Math.max(120.0F, canvas.width() - 16.0F * scale);
      float h = Math.min(134.0F * scale, canvas.height() - 16.0F * scale);
      float radius = Math.min(16.0F * scale, h * 0.24F);
      int from = -869844661;
      int to = -1004854476;
      int highlight = -656897;
      if (track != null && ArtworkTexture.available(mc)) {
         AlbumPalette palette = ArtworkTexture.palette(mc, AlbumPalette.DEMO);
         from = AlbumPalette.alpha(palette.primary(), 205);
         to = AlbumPalette.alpha(palette.secondary(), 208);
         if (config.animatedGradient && config.dynamicGradient) {
            double seconds = System.nanoTime() / 1.0E9;
            float top = (float)(0.28 + 0.2 * Math.sin(seconds * 0.23));
            float bottom = (float)(0.25 + 0.22 * Math.sin(seconds * 0.17 + 2.15));
            from = AlbumPalette.alpha(AlbumPalette.mix(palette.primary(), palette.tertiary(), top), 205);
            to = AlbumPalette.alpha(AlbumPalette.mix(palette.secondary(), palette.quaternary(), bottom), 208);
         }

         highlight = AlbumPalette.mix(-1, palette.accent(), 0.25F);
      }

      if (!CloudBackdrop.drawPreview(
         canvas, mc, track != null && ArtworkTexture.available(mc) ? ArtworkTexture.palette(mc, AlbumPalette.DEMO) : AlbumPalette.DEMO, x, y, w, h, radius
      )) {
         canvas.graphics().fillRoundedGradient(x, y, x + w, y + h, from, from, to, to, radius);
      }

      float art = Math.min(h - 16.0F * scale, 88.0F * scale);
      if (track != null && ArtworkTexture.available(mc)) {
         canvas.blit(ART, x + 8.0F * scale, y + 8.0F * scale, art, art, 0.0F, 0.0F, 1.0F, 1.0F, -1);
      }

      float tx = x + art + 18.0F * scale;
      float remaining = Math.max(50.0F, w - (tx - x) - 12.0F * scale);
      String title = track == null ? "No track playing" : track.title();
      String artist = track == null ? "Start Spotify or Apple Music" : track.artist();
      float titleSize = 12.0F * scale;
      float subSize = 10.0F * scale;
      previewText(canvas, truncate(canvas, title, titleSize, remaining), tx, y + 27.0F * scale, titleSize, -1);
      previewText(canvas, truncate(canvas, artist, subSize, remaining), tx, y + 47.0F * scale, subSize, -2234386);
      String trackId = track == null ? "" : track.title() + track.artist() + track.durationMs();
      if (!trackId.equals(previewTrackId)) {
         previewTrackId = trackId;
         previewActiveKey = "";
         previewActiveText = "";
         previewFadeText = "";
      }

      if (track != null) {
         long ms = Math.max(0L, track.positionMs() + config.lyricOffsetMs);
         LyricsService.TimedLine active = LyricsService.timedLine(ms, track.durationMs());
         boolean vocal = config.lyricsEnabled && LyricsService.vocalActive(active, ms);
         String key = vocal ? trackId + active.startMs() : "";
         long now = System.nanoTime();
         if (!key.equals(previewActiveKey)) {
            if (!previewActiveKey.isEmpty() && !previewActiveText.isBlank()) {
               previewFadeText = previewActiveText;
               previewFadeStartNs = now;
            }

            previewActiveKey = key;
            previewActiveText = vocal ? active.text() : "";
         }

         float lyricSize = 11.0F * scale;
         float lyricY = y + 78.0F * scale;
         if (config.lyricsEnabled && LyricsService.hasPlainLyrics()) {
            previewText(canvas, "Lyrics · Unsynced", tx, lyricY, lyricSize, -2234386);
            List<String> plain = LyricsService.plainLines();
            if (!plain.isEmpty()) {
               previewText(canvas, truncate(canvas, plain.get(0), lyricSize, remaining), tx, lyricY + 16.0F * scale, lyricSize, -1);
            }
         } else {
            if (vocal) {
               String line = truncate(canvas, active.text(), lyricSize, remaining);
               if (config.karaokeWave) {
                  var graphics=canvas.graphics();
                  WordKaraoke.draw(new WordKaraoke.Painter() {
                     public float width(String value,float size){return previewWidth(canvas,value,size);}
                     public void text(String value,float x,float y,float size,int color){previewText(canvas,value,x,y,size,color);}
                     public void clip(float l,float t,float r,float b){graphics.context().extractor().enableScissor((int)Math.floor(l),(int)Math.floor(t),(int)Math.ceil(r),(int)Math.ceil(b));}
                     public void unclip(){graphics.context().extractor().disableScissor();}
                  },active,line,0,ms,tx,lyricY,lyricSize,highlight);
               } else {
                  previewText(canvas, line, tx, lyricY, lyricSize, -1577739);
               }
            }

            boolean instrumental = config.lyricsEnabled && InterludeDots.visible(track, ms);
            if (instrumental) {
               InterludeDots.draw(canvas.graphics().context().extractor(), tx, lyricY - 5 * scale, 4 * scale, ms);
            }
            if (!instrumental && !previewFadeText.isBlank()) {
               float progress = (float)(now - previewFadeStartNs) / 6.5E8F;
               if (progress >= 1.0F) {
                  previewFadeText = "";
               } else {
                  float ease = Math.max(0.0F, Math.min(1.0F, progress));
                  ease = ease * ease * (3.0F - 2.0F * ease);
                  int alpha = Math.round(205.0F * (1.0F - ease));
                  int color = alpha << 24 | 16777215;
                  String old = truncate(canvas, previewFadeText, 10.0F * scale, remaining);
                  float fadeY = y + (vocal ? 102.0F : 78.0F) * scale - 4.0F * scale * ease;
                  previewText(canvas, old, tx, fadeY, 10.0F * scale, color);
               }
            }
         }
      }
   }

   private static void drawKaraoke(PreviewCanvas canvas, String line, float x, float y, float size, float frontier, int accent) {
      float cursor = x;

      for (int i = 0; i < line.length(); i = line.offsetByCodePoints(i, 1)) {
         String glyph = line.substring(i, line.offsetByCodePoints(i, 1));
         float passed = frontier - i;
         float highlighted = smoothstep(0.05F, 0.95F, passed);
         float distance = i + 0.5F - frontier;
         float bump = (float)Math.exp(-distance * distance / 3.2F) * Math.min(1.0F, Math.max(0.0F, frontier));
         float glyphScale = 1.0F + 0.023F * highlighted + 0.014F * bump;
         float lift = (0.12F * highlighted + 0.4F * bump) * size / 12.0F;
         int tint = AlbumPalette.mix(-5594953, AlbumPalette.mix(-1, accent, 0.2F), highlighted);
         float width = previewWidth(canvas, glyph, size);
         previewText(canvas, glyph, cursor + width * (1.0F - glyphScale) * 0.5F, y - lift, size * glyphScale, tint);
         cursor += width;
      }
   }

   private static float wordPacedFrontier(String line, float progress) {
      if (line.isEmpty()) {
         return 0.0F;
      }

      float[] weights = new float[line.length()];
      float total = 0.0F;
      int i = 0;

      while (i < line.length()) {
         int first = i;
         boolean space = Character.isWhitespace(line.charAt(i));

         while (i < line.length() && Character.isWhitespace(line.charAt(i)) == space) {
            i++;
         }

         int count = i - first;
         float each = space ? 0.3F : (float)(0.7 + 0.8 / Math.sqrt(Math.max(1, count)));

         for (int k = first; k < i; k++) {
            weights[k] = each;
            total += each;
         }
      }

      float remaining = Math.max(0.0F, Math.min(1.0F, progress)) * total;

      for (int ix = 0; ix < weights.length; ix++) {
         if (remaining <= weights[ix]) {
            return ix + remaining / Math.max(0.001F, weights[ix]);
         }

         remaining -= weights[ix];
      }

      return line.length();
   }

   private static float smoothstep(float low, float high, float input) {
      float f = Math.max(0.0F, Math.min(1.0F, (input - low) / (high - low)));
      return f * f * (3.0F - 2.0F * f);
   }

   // The library's Latin font does not cover every script in track metadata and lyrics.
   private static float previewWidth(PreviewCanvas canvas, String text, float size) {
      return LyricsFont.needsMinecraft(text)
         ? LyricsFont.width(Minecraft.getInstance().font, text) * (size / 10f)
         : canvas.textWidth(text, size);
   }

   private static void previewText(PreviewCanvas canvas, String text, float x, float y, float size, int color) {
      if (!LyricsFont.needsMinecraft(text)) {
         canvas.text(text, x, y, size, color);
         return;
      }
      var graphics = canvas.graphics().context().extractor();
      graphics.pose().pushMatrix();
      try {
         graphics.pose().translate(x, y - size * 0.9f).scale(size / 10f);
         LyricsFont.draw(graphics, Minecraft.getInstance().font, text, 0, 0, AlbumPalette.alpha(color, Math.round((color >>> 24) * canvas.alpha())));
      } finally {
         graphics.pose().popMatrix();
      }
   }

   private static String truncate(PreviewCanvas c, String value, float size, float maxWidth) {
      if (value == null) {
         return "";
      }

      if (previewWidth(c, value, size) <= maxWidth) {
         return value;
      }

      while (value.length() > 1 && previewWidth(c, value + "…", size) > maxWidth) {
         value = value.substring(0, value.offsetByCodePoints(value.length(), -1));
      }

      return value + "…";
   }

   public enum WorldLyricsMode {
      AROUND_YOU,
      SKY;
   }
}
