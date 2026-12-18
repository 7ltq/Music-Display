package de.dualhud;

import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;

public final class HudConfig {
   public boolean guideNoticeAcknowledged = false;
   public boolean guideCompleted = false;
   public int guideStep = 0;
   public int x = 12;
   public int y = 12;
   public int width = 280;
   public int lyricFontScale = 100;
   public int lyricOffsetMs = 0;
   public String anchor = "BOTTOM_RIGHT";
   public float scale = 0.8F;
   public boolean visible = true;
   public boolean autoAccent = true;
   public boolean lyricsEnabled = true;
   public boolean showWhenIdle = false;
   public boolean showAlbumArt = true;
   public boolean showArtist = true;
   public boolean showProgress = true;
   public String lyricsLayout = "BELOW";
   public String worldLyricsMode = "AROUND_YOU";
   public String hudStyle = "CLASSIC";
   public boolean liquidGlass = true;
   public boolean playerGlass = true;
   public boolean miniGlass = false;
   public boolean glassHighlights = true;
   public boolean karaokeWave = true;
   public boolean lyricsFocus = false;
   public boolean inWorldLyrics = false;
   public String glassPreset = "CRYSTAL";
   public String motionPreset = "SPRING";
   public String theme = "SPOTIFY";
   public String providerMode = "AUTO";
   public boolean detectSpotify = true;
   public boolean detectAppleMusic = true;
   public boolean detectSoundCloud = true;
   public int systemVolume = 50;
   public int miniOpacity = 100;
   public int glassOpacity = 100;
   public int glowStrength = 36;
   public int colorIntensity = 62;
   public int cornerRadius = 16;
   public int blurStrength = 48;
   public boolean dynamicGradient = true;
   public boolean lightBorder = true;
   public boolean animatedGradient = true;
   public boolean neutralCards = false;
   private final Path path;

   public HudConfig(Path path) {
      this.path = path;
      this.load();
   }

   public void load() {
      if (Files.exists(this.path)) {
         Properties p = new Properties();

         try (InputStream in = Files.newInputStream(this.path)) {
            p.load(in);
            this.guideNoticeAcknowledged = Boolean.parseBoolean(p.getProperty("guideNoticeAcknowledged", "false"));
            this.guideCompleted = Boolean.parseBoolean(p.getProperty("guideCompleted", "false"));
            this.guideStep = integer(p, "guideStep", 0, 0, 4);
            this.anchor = p.getProperty("anchor", this.anchor);
            this.liquidGlass = Boolean.parseBoolean(p.getProperty("liquidGlass", "true"));
            this.playerGlass = Boolean.parseBoolean(p.getProperty("playerGlass", "true"));
            this.miniGlass = Boolean.parseBoolean(p.getProperty("miniGlass", "false"));
            this.glassHighlights = Boolean.parseBoolean(p.getProperty("glassHighlights", "true"));
            this.karaokeWave = Boolean.parseBoolean(p.getProperty("karaokeWave", "true"));
            this.lyricsFocus = Boolean.parseBoolean(p.getProperty("lyricsFocus", "false"));
            this.inWorldLyrics = Boolean.parseBoolean(p.getProperty("inWorldLyrics", "false"));
            String selected = p.getProperty("worldLyricsMode", "AROUND_YOU");
            this.worldLyricsMode = selected.equals("SKY") ? "SKY" : "AROUND_YOU";
            this.glassPreset = p.getProperty("glassPreset", "CRYSTAL");
            this.theme = "APPLE_MUSIC".equals(p.getProperty("theme")) ? "APPLE_MUSIC" : "SPOTIFY";
            this.motionPreset = p.getProperty("motionPreset", "SPRING");
            this.lyricOffsetMs = integer(p, "lyricOffsetMs", 0, -5000, 5000);
            if (!"2".equals(p.getProperty("lyricsTimingVersion")) && this.lyricOffsetMs == 1500) {
               this.lyricOffsetMs = 0;
            }

            this.x = integer(p, "x", this.x, -10000, 10000);
            this.y = integer(p, "y", this.y, -10000, 10000);
            this.width = integer(p, "width", this.width, 240, 380);
            if (this.width >= 350 && this.width <= 360) {
               this.width = 308;
            }

            this.lyricFontScale = integer(p, "lyricFontScale", this.lyricFontScale, 75, 200);
            this.scale = Math.max(0.6F, Math.min(2.5F, Float.parseFloat(p.getProperty("scale", "0.8"))));
            this.visible = Boolean.parseBoolean(p.getProperty("visible", "true"));
            this.showWhenIdle = Boolean.parseBoolean(p.getProperty("showWhenIdle", "false"));
            this.showAlbumArt = Boolean.parseBoolean(p.getProperty("showAlbumArt", "true"));
            this.showArtist = Boolean.parseBoolean(p.getProperty("showArtist", "true"));
            this.showProgress = Boolean.parseBoolean(p.getProperty("showProgress", "true"));
            this.autoAccent = Boolean.parseBoolean(p.getProperty("autoAccent", "true"));
            this.lyricsEnabled = true;
            this.lyricsLayout = "BELOW";
            this.hudStyle = "COMPACT".equals(p.getProperty("hudStyle", "CLASSIC")) ? "COMPACT" : "CLASSIC";
            this.providerMode = "AUTO";
            this.detectSpotify = true;
            this.detectAppleMusic = true;
            this.detectSoundCloud = true;
            this.systemVolume = integer(p, "systemVolume", this.systemVolume, 0, 100);
            this.glassOpacity = integer(p, "glassOpacity", this.glassOpacity, 0, 100);
            this.miniOpacity = integer(p, "miniOpacity", this.miniOpacity, 0, 100);
            this.glowStrength = integer(p, "glowStrength", this.glowStrength, 0, 100);
            this.colorIntensity = integer(p, "colorIntensity", this.colorIntensity, 0, 100);
            this.cornerRadius = integer(p, "cornerRadius", this.cornerRadius, 6, 24);
            this.blurStrength = integer(p, "blurStrength", this.blurStrength, 0, 100);
            this.dynamicGradient = true;
            this.animatedGradient = true;
            this.neutralCards = Boolean.parseBoolean(p.getProperty("neutralCards", "false"));
            this.lightBorder = true;
         } catch (Exception e) {
            System.err.println("[DualMusicHUD] Could not read config: " + e);
         }
      }
   }

   private static int integer(Properties p, String k, int def, int min, int max) {
      try {
         return Math.max(min, Math.min(max, Integer.parseInt(p.getProperty(k, Integer.toString(def)))));
      } catch (Exception e) {
         return def;
      }
   }

   public void save() {
      Properties p = new Properties();
      p.setProperty("guideNoticeAcknowledged", Boolean.toString(this.guideNoticeAcknowledged));
      p.setProperty("guideCompleted", Boolean.toString(this.guideCompleted));
      p.setProperty("guideStep", Integer.toString(this.guideStep));
      p.setProperty("lyricOffsetMs", this.lyricOffsetMs + "");
      p.setProperty("lyricsTimingVersion", "2");
      p.setProperty("anchor", this.anchor);
      p.setProperty("x", this.x + "");
      p.setProperty("y", this.y + "");
      p.setProperty("width", this.width + "");
      p.setProperty("scale", this.scale + "");
      p.setProperty("visible", this.visible + "");
      p.setProperty("showWhenIdle", this.showWhenIdle + "");
      p.setProperty("showAlbumArt", this.showAlbumArt + "");
      p.setProperty("showArtist", this.showArtist + "");
      p.setProperty("showProgress", this.showProgress + "");
      p.setProperty("autoAccent", this.autoAccent + "");
      p.setProperty("lyricsEnabled", this.lyricsEnabled + "");
      p.setProperty("lyricFontScale", this.lyricFontScale + "");
      p.setProperty("lyricsLayout", this.lyricsLayout);
      p.setProperty("hudStyle", this.hudStyle);
      p.setProperty("karaokeWave", this.karaokeWave + "");
      p.setProperty("lyricsFocus", this.lyricsFocus + "");
      p.setProperty("inWorldLyrics", this.inWorldLyrics + "");
      p.setProperty("worldLyricsMode", this.worldLyricsMode);
      p.setProperty("glassPreset", this.glassPreset);
      p.setProperty("theme", this.theme);
      p.setProperty("motionPreset", this.motionPreset);
      p.setProperty("liquidGlass", this.liquidGlass + "");
      p.setProperty("playerGlass", this.playerGlass + "");
      p.setProperty("miniGlass", this.miniGlass + "");
      p.setProperty("glassHighlights", this.glassHighlights + "");
      p.setProperty("providerMode", "AUTO");
      p.setProperty("detectAppleMusic", this.detectAppleMusic + "");
      p.setProperty("detectSoundCloud", this.detectSoundCloud + "");
      p.setProperty("systemVolume", this.systemVolume + "");
      p.setProperty("glassOpacity", this.glassOpacity + "");
      p.setProperty("miniOpacity", this.miniOpacity + "");
      p.setProperty("glowStrength", this.glowStrength + "");
      p.setProperty("colorIntensity", this.colorIntensity + "");
      p.setProperty("cornerRadius", this.cornerRadius + "");
      p.setProperty("dynamicGradient", this.dynamicGradient + "");
      p.setProperty("animatedGradient", this.animatedGradient + "");
      p.setProperty("neutralCards", this.neutralCards + "");
      p.setProperty("lightBorder", this.lightBorder + "");
      p.setProperty("blurStrength", this.blurStrength + "");

      try {
         Files.createDirectories(this.path.getParent());

         try (OutputStream out = Files.newOutputStream(this.path)) {
            p.store(out, "Dual Music HUD");
         }
      } catch (Exception e) {
         System.err.println("[DualMusicHUD] Could not save config: " + e);
      }
   }
}
