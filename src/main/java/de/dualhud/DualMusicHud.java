package de.dualhud;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.platform.InputConstants.Type;
import java.util.List;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents.EndTick;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents.BeforeInit;
import net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents.AllowMouseClick;
import net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents.AllowMouseDrag;
import net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents.AllowMouseRelease;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.KeyMapping.Category;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;

public final class DualMusicHud implements ClientModInitializer {
   private static final long MINI_LYRIC_FADE_MS = 340L;
   private static final Identifier ICON_NOTE = Identifier.fromNamespaceAndPath("dualmusichud", "gui/icon/note.png");
   private static final Identifier ICON_PREVIOUS = Identifier.fromNamespaceAndPath("dualmusichud", "gui/icon/previous.png");
   private static final Identifier ICON_PLAY = Identifier.fromNamespaceAndPath("dualmusichud", "gui/icon/play.png");
   private static final Identifier ICON_PAUSE = Identifier.fromNamespaceAndPath("dualmusichud", "gui/icon/pause.png");
   private static final Identifier ICON_NEXT = Identifier.fromNamespaceAndPath("dualmusichud", "gui/icon/next.png");
   private static HudConfig config;
   private static String miniTrackKey = "";
   private static String miniActiveKey = "";
   private static String miniLastFirst = "";
   private static String miniLastSecond = "";
   private static String miniFadeFirst = "";
   private static String miniFadeSecond = "";
   private static long miniFadeStartedNs = 0L;
   private static boolean miniSeekDragging;
   private static float miniSeekFraction;
   private static KeyMapping settingsKey;
   private static KeyMapping controlsKey;

   public static HudConfig config() {
      return config;
   }

   static String settingsKeyName() { return settingsKey.getTranslatedKeyMessage().getString(); }
   static String controlsKeyName() { return controlsKey.getTranslatedKeyMessage().getString(); }

   public static boolean matchesShortcut(InputConstants.Key key) {
      return (settingsKey != null && settingsKey.matches(key)) || (controlsKey != null && controlsKey.matches(key));
   }

   @Override
   public void onInitializeClient() {
      config = new HudConfig(FabricLoader.getInstance().getConfigDir().resolve("dual-music-hud.properties"));
      DiagnosticLog.record("MOD_STARTED gameDir=" + FabricLoader.getInstance().getGameDir() + " configDir=" + FabricLoader.getInstance().getConfigDir());
      BridgeSupervisor.start();
      Category cat = Category.register(Identifier.fromNamespaceAndPath("dualmusichud", "music_hud"));
      settingsKey = KeyMappingHelper.registerKeyMapping(new KeyMapping("key.dualmusichud.settings", Type.KEYBOARD, InputConstants.KEY_O, cat));
      controlsKey = KeyMappingHelper.registerKeyMapping(new KeyMapping("key.dualmusichud.controls", Type.KEYBOARD, InputConstants.KEY_I, cat));
      ScreenEvents.BEFORE_INIT
         .register(
            (BeforeInit)(mc, screen, sw, sh) -> {
               if (screen instanceof ChatScreen) {
                  ScreenMouseEvents.allowMouseClick(screen)
                     .register((AllowMouseClick)(target, event) -> !handleChatMouseClick(event.x(), event.y(), event.button(), target.width, target.height));
                  ScreenMouseEvents.allowMouseDrag(screen)
                     .register((AllowMouseDrag)(target, event, dx, dy) -> !handleChatMouseDrag(event.x(), event.y(), target.width, target.height));
                  ScreenMouseEvents.allowMouseRelease(screen)
                     .register((AllowMouseRelease)(target, event) -> !(event.button()==InputConstants.MOUSE_BUTTON_LEFT && handleChatMouseRelease(event.x(), event.y(), target.width, target.height)));
               }
            }
         );
      ClientTickEvents.END_CLIENT_TICK.register((EndTick)mc -> {
         FirstRunGuide.tick(mc);
         if (!(mc.gui.screen() instanceof ChatScreen)) {
            miniSeekDragging = false;
         }

         while (settingsKey.consumeClick()) {
            mc.gui.setScreen(WalksyNativeSettings.create(mc.gui.screen()));
         }

         while (controlsKey.consumeClick()) {
            if (mc.gui.screen() instanceof MediaControlScreen) {
               mc.gui.setScreen(null);
            } else {
               mc.gui.setScreen(new MediaControlScreen(mc.gui.screen()));
            }
         }
      });
      HudElementRegistry.addLast(Identifier.fromNamespaceAndPath("dualmusichud", "music"), (graphics, delta) -> render(graphics));
   }

   private static void render(GuiGraphicsExtractor ctx) {
      if (config != null && config.visible) {
         Screen openScreen = Minecraft.getInstance().gui.screen();
         if (!(openScreen instanceof HudSettingsScreen)
            && (openScreen == null || !openScreen.getClass().getName().equals("main.walksy.lib.core.gui.WalksyLibPanelScreen"))
            && !(openScreen instanceof HudDragScreen)
            && !(openScreen instanceof MediaControlScreen)
            && !(openScreen instanceof AbstractContainerScreen)) {
            if (config.showWhenIdle || MediaBridge.get(config) != null) {
               int[] bounds = hudBounds(ctx.guiWidth(), ctx.guiHeight());
               renderCard(ctx, Minecraft.getInstance(), bounds[0], bounds[1], false);
            }
         }
      }
   }

   static void drawPreview(GuiGraphicsExtractor ctx, Minecraft mc, int x, int y) {
      renderCard(ctx, mc, x, y, true);
   }

   static int hudHeight() {
      return hasLyrics() ? 154 : 106;
   }

   static float fitScale(int guiWidth, int guiHeight) {
      return Math.max(0.1F, Math.min(config.scale, Math.min((guiWidth - 16.0F) / config.width, (guiHeight - 16.0F) / hudHeight())));
   }

   static int[] hudBounds(int guiWidth, int guiHeight) {
      int w = Math.round(config.width * fitScale(guiWidth, guiHeight));
      int h = Math.round(hudHeight() * fitScale(guiWidth, guiHeight));
      int x = "FREE".equals(config.anchor) ? config.x : (config.anchor.endsWith("RIGHT") ? guiWidth - w - config.x : config.x);
      int y = "FREE".equals(config.anchor) ? config.y : (config.anchor.startsWith("BOTTOM") ? guiHeight - h - config.y : config.y);
      return new int[]{Math.max(0, Math.min(x, Math.max(0, guiWidth - w))), Math.max(0, Math.min(y, Math.max(0, guiHeight - h))), w, h};
   }

   static void drawEditorHud(GuiGraphicsExtractor ctx, Minecraft mc, int x, int y) {
      renderCard(ctx, mc, x, y, true);
   }

   private static int miniPressedControl;

   public static boolean handleChatMouseClick(double mouseX, double mouseY, int button, int screenWidth, int screenHeight) {
      miniPressedControl=0;
      if (button != InputConstants.MOUSE_BUTTON_LEFT) {
         return false;
      } else if (config == null || !config.visible || !hasMiniControls()) {
         return false;
      } else if (!config.showWhenIdle && MediaBridge.get(config) == null) {
         return false;
      } else {
         DualMusicHud.Layout layout = layoutForScreen(screenWidth, screenHeight);
         if (layout == null) {
            return false;
         } else {
            double lx = (mouseX - layout.screenX) / layout.fit;
            double ly = (mouseY - layout.screenY) / layout.fit;
            MediaBridge.Track current = MediaBridge.get(config);
            if (inside(lx, ly, layout.barX, layout.barY - 8, layout.barWidth, 17) && current != null && current.durationMs() > 0L) {
               miniSeekDragging = true;
               miniSeekFraction = seekPosition(lx, layout.barX, layout.barWidth);
               return true;
            } else if (inside(lx, ly, layout.prevX, layout.buttonsY, layout.buttonWidth, layout.buttonHeight)) {
               miniPressedControl=1;
               return true;
            } else if (inside(lx, ly, layout.playX, layout.buttonsY, layout.buttonWidth, layout.buttonHeight)) {
               miniPressedControl=2;
               return true;
            } else if (inside(lx, ly, layout.nextX, layout.buttonsY, layout.buttonWidth, layout.buttonHeight)) {
               miniPressedControl=3;
               return true;
            } else {
               return false;
            }
         }
      }
   }

   public static boolean handleChatMouseDrag(double mouseX, double mouseY, int screenWidth, int screenHeight) {
      if (miniSeekDragging && config != null) {
         DualMusicHud.Layout layout = layoutForScreen(screenWidth, screenHeight);
         if (layout == null) {
            return false;
         }

         double lx = (mouseX - layout.screenX) / layout.fit;
         miniSeekFraction = seekPosition(lx, layout.barX, layout.barWidth);
         return true;
      } else {
         return false;
      }
   }

   public static boolean handleChatMouseRelease(double mouseX, double mouseY, int screenWidth, int screenHeight) {
      if(miniPressedControl!=0) {
         int pressed=miniPressedControl;miniPressedControl=0;
         var layout=layoutForScreen(screenWidth,screenHeight);
         if(layout!=null) {
            double lx=(mouseX-layout.screenX)/layout.fit, ly=(mouseY-layout.screenY)/layout.fit;
            int x=pressed==1?layout.prevX:pressed==2?layout.playX:layout.nextX;
            if(inside(lx,ly,x,layout.buttonsY,layout.buttonWidth,layout.buttonHeight)) {
               if(pressed==1)MediaBridge.previous();else if(pressed==2)MediaBridge.togglePlayPause();else MediaBridge.next();
            }
         }
         return true;
      }
      if (!miniSeekDragging) {
         return false;
      }

      DualMusicHud.Layout layout = layoutForScreen(screenWidth, screenHeight);
      if (layout != null) {
         double lx = (mouseX - layout.screenX) / layout.fit;
         miniSeekFraction = seekPosition(lx, layout.barX, layout.barWidth);
      }

      miniSeekDragging = false;
      MediaBridge.Track current = MediaBridge.get(config);
      if (current != null && current.durationMs() > 0L) {
         DiagnosticLog.record("MINI_CONTROL_SEEK");
         MediaBridge.seek((long)(miniSeekFraction * (float)current.durationMs()));
      }

      return true;
   }

   private static DualMusicHud.Layout layoutForScreen(int screenWidth, int screenHeight) {
      if (config == null) {
         return null;
      }

      int[] bounds = hudBounds(screenWidth, screenHeight);
      DualMusicHud.Layout layout = new DualMusicHud.Layout();
      layout.fit = fitScale(screenWidth, screenHeight);
      layout.screenX = bounds[0];
      layout.screenY = bounds[1];
      layout.cardWidth = config.width;
      layout.cardHeight = hudHeight();
      layout.artX = 12;
      layout.artY = 12;
      layout.artSize = config.showAlbumArt ? 82 : 0;
      layout.textX = config.showAlbumArt ? 107 : 16;
      layout.right = config.width - 14;
      layout.barX = layout.textX;
      layout.barY = 70;
      layout.barWidth = Math.max(52, layout.right - layout.barX);
      layout.barHeight = 6;
      layout.buttonWidth = layout.barWidth < 140 ? 18 : 24;
      layout.buttonHeight = 16;
      layout.buttonGap = layout.barWidth < 140 ? 4 : 8;
      int rowWidth = layout.buttonWidth * 3 + layout.buttonGap * 2;
      layout.buttonsY = 80;
      layout.prevX = layout.barX + Math.max(0, (layout.barWidth - rowWidth) / 2);
      layout.playX = layout.prevX + layout.buttonWidth + layout.buttonGap;
      layout.nextX = layout.playX + layout.buttonWidth + layout.buttonGap;
      layout.lyricsY = 119;
      return layout;
   }

   private static void renderCard(GuiGraphicsExtractor ctx, Minecraft mc, int x, int y, boolean preview) {
      if (config != null) {
         main.walksy.lib.core.render.WLRenderSystem.beginHud();
         MediaBridge.Track track = MediaBridge.get(config);
         if (!preview) {
            LyricsService.update(track);
         }

         boolean live = track != null;
         boolean hasLyric = hasLyrics();
         int h = hudHeight();
         int w = config.width;
         String provider = live ? track.provider() : "Waiting for music";
         String title = live ? track.title() : "No track playing";
         String artist = live ? track.artist() : "Start Spotify, Apple Music or SoundCloud";
         long duration = live ? track.durationMs() : 0L;
         long position = live ? track.positionMs() : 0L;
         double fraction = duration > 0L ? Math.min(1.0, Math.max(0.0, (double)position / duration)) : 0.0;
         if (miniSeekDragging) {
            fraction = miniSeekFraction;
         }

         AlbumPalette providerPalette = AlbumPalette.forProvider(provider);
         AlbumPalette palette = live ? ArtworkTexture.palette(mc, providerPalette) : providerPalette;
         DualMusicHud.Layout layout = layoutForScreen(ctx.guiWidth(), ctx.guiHeight());
         float fit = layout != null
            ? layout.fit
            : Math.max(0.1F, Math.min(config.scale, Math.min((ctx.guiWidth() - 16.0F) / w, (ctx.guiHeight() - 16.0F) / h)));
         ctx.pose().pushMatrix();
         ctx.pose().translate(x, y);
         ctx.pose().scale(fit, fit);
         if(config.liquidGlass && config.miniGlass) {
            var background=new java.util.ArrayList<main.walksy.lib.core.render.element.WLElement>();
            main.walksy.lib.core.render.WLGraphics2D.capture(background,()->CloudBackdrop.drawWalksyCard(ctx, mc, palette, w, h, Math.min(28, Math.max(10, config.cornerRadius + 6)), Math.round(config.miniOpacity * 2.55F)));
            background.forEach(main.walksy.lib.core.render.WLRenderSystem.contentStratum()::addEarly);
         } else {
         CloudBackdrop.drawWalksyCard(ctx, mc, palette, w, h, Math.min(28, Math.max(10, config.cornerRadius + 6)), Math.round(config.miniOpacity * 2.55F));
         }
         ctx.nextStratum();
         MusicGlass.draw(ctx,0,0,w,h,Math.min(28,config.cornerRadius+6),MusicGlass.Part.MINI,false);
         ctx.enableScissor(0,0,w,h);
         if (config.showAlbumArt) {
            int artSize = 82;
            if (!WalksyUiBridge.rounded(ctx, 12.0F, 12.0F, artSize, artSize, 10.0F, palette.primary(), palette.secondary())) {
               ctx.fillGradient(12, 12, 12 + artSize, 12 + artSize, palette.primary(), palette.secondary());
            }

            if (live && ArtworkTexture.available(mc)) {
               ArtworkTexture.draw(ctx, mc, 12, 12, artSize);
            } else {
               drawIdleNote(ctx, 48.0F, 45.0F, -1);
            }
         }

         int tx = config.showAlbumArt ? 107 : 16;
         int right = w - 14;
         int max = Math.max(65, right - tx);
         hudText(ctx, mc, trim(mc, title, max), tx, 17, -1, true);
         if (config.showArtist) {
            hudText(ctx, mc, trim(mc, artist, max), tx, 33, -1844247, false);
         }

         hudText(ctx, mc, provider + (live ? (track.playing() ? " · Playing" : " · Paused") : ""), tx, 51, -4478009, false);
         if (config.showProgress) {
            int barX = tx;
            int barY = 70;
            int barWidth = right - tx;
            if(!MusicGlass.draw(ctx,barX,barY,barWidth,6,3,MusicGlass.Part.TRACK,false)) drawRounded(ctx,barX,barY,barWidth,6,3,0x24FFFFFF);
            int progressEnd = barX + (int)Math.round(barWidth * fraction);
            if (progressEnd > barX) {
               if(!MusicGlass.draw(ctx,barX,barY,Math.max(3,progressEnd-barX),6,3,MusicGlass.Part.FILL,false)) drawRounded(ctx,barX,barY,Math.max(3,progressEnd-barX),6,3,0xCCFFFFFF);
            }

            if(!MusicGlass.draw(ctx,barX+barWidth*(float)fraction-4,barY-1,8,8,4,MusicGlass.Part.KNOB,miniSeekDragging)) drawRounded(ctx,barX+barWidth*(float)fraction-4,barY-1,8,8,4,0xFFFFFFFF);
            hudText(ctx, mc, clock(miniSeekDragging ? (long)(duration * fraction) : position), barX, 82, -3556398, false);
            String end = clock(duration);
            hudText(ctx, mc, end, right - textWidth(mc, end), 82, -3556398, false);
            if (hasMiniControls() && layout != null) {
               drawMiniControl(ctx, layout.prevX, layout.buttonsY, layout.buttonWidth, layout.buttonHeight, ICON_PREVIOUS, -789510, 2020045698);
               drawMiniControl(
                  ctx,
                  layout.playX,
                  layout.buttonsY,
                  layout.buttonWidth,
                  layout.buttonHeight,
                  live && track.playing() ? ICON_PAUSE : ICON_PLAY,
                  -789510,
                  2020045698
               );
               drawMiniControl(ctx, layout.nextX, layout.buttonsY, layout.buttonWidth, layout.buttonHeight, ICON_NEXT, -789510, 2020045698);
            }
         }

         if (hasLyric) {
            long lyricTime = Math.max(0L, position + config.lyricOffsetMs);
            if (live && LyricsService.hasPlainLyrics()) {
               List<String> plain = LyricsService.plainLines();
               hudText(ctx, mc, "Lyrics available · Unsynced", 14, 117, -2563086, false);
               if (!plain.isEmpty()) {
                  hudText(ctx, mc, trim(mc, plain.get(0), w - 28), 14, 131, -1, true);
               }
            } else {
               LyricsService.TimedLine active = live ? LyricsService.timedLine(lyricTime, duration) : null;
               String line = active != null ? active.text() : "";
               if (!live) {
                  line = "";
               }

               boolean singingNow = live && active != null && LyricsService.vocalActive(active, lyricTime);
               boolean instrumental = InterludeDots.visible(track, lyricTime);
               if (!singingNow) {
                  line = "";
               }

               var lyricPainter=WordKaraoke.painter(ctx,true,LyricsFont.needsMinecraft(line));
               var lyricRows=WordKaraoke.wrap(lyricPainter,line,w-32,12f,2);
               String[] wrapped={lyricRows.isEmpty()?"":lyricRows.get(0).text(),lyricRows.size()<2?"":lyricRows.get(1).text()};
               if (!preview) {
                  String trackKey = live ? track.title() + track.artist() : "";
                  String activeKey = singingNow ? trackKey + active.startMs() : "";
                  if (!trackKey.equals(miniTrackKey)) {
                     miniTrackKey = trackKey;
                     miniActiveKey = "";
                     miniLastSecond = "";
                     miniLastFirst = "";
                     miniFadeSecond = "";
                     miniFadeFirst = "";
                  }

                  if (!activeKey.equals(miniActiveKey)) {
                     if (!miniActiveKey.isEmpty() && !miniLastFirst.isBlank()) {
                        miniFadeFirst = miniLastFirst;
                        miniFadeSecond = miniLastSecond;
                        miniFadeStartedNs = System.nanoTime();
                     }

                     miniActiveKey = activeKey;
                  }

                  if (singingNow) {
                     miniLastFirst = wrapped[0];
                     miniLastSecond = wrapped[1];
                  }
               }

               if (singingNow) {
                  ctx.pose().pushMatrix();
                  if (config.karaokeWave) {
                     WordKaraoke.draw(ctx, active, wrapped[0], 0, lyricTime, 14,119,12f,palette.accent(),true);
                  } else {
                     hudText(ctx, mc, wrapped[0], 14, 119, -1054476, true);
                  }

                  if (!wrapped[1].isBlank()) {
                     if (config.karaokeWave) {
                        WordKaraoke.draw(ctx, active, wrapped[1], lyricRows.get(1).offset(), lyricTime,14,134,12f,palette.accent(),true);
                     } else {
                        hudText(ctx, mc, wrapped[1], 14, 134, -1054476, true);
                     }
                  }

                  ctx.pose().popMatrix();
               } else if (instrumental) {
                  InterludeDots.draw(ctx, 15, 123, 5, lyricTime);
               } else if (!line.isBlank()) {
                  hudText(ctx, mc, wrapped[0], 14, 119, -1515024, true);
                  if (!wrapped[1].isBlank()) {
                     hudText(ctx, mc, wrapped[1], 14, 134, -1515024, true);
                  }
               }

               if (!preview && !instrumental && !miniFadeFirst.isBlank()) {
                  float fadeProgress = Math.max(0.0F, 1.0F - (float)(System.nanoTime() - miniFadeStartedNs) / 3.4E8F);
                  fadeProgress *= fadeProgress;
                  if (fadeProgress <= 0.0F) {
                     miniFadeSecond = "";
                     miniFadeFirst = "";
                  } else {
                     int alpha = Math.max(0, Math.min(255, Math.round(205.0F * fadeProgress)));
                     float zoom = 1.0F + (1.0F - fadeProgress) * 0.035F;
                     ctx.pose().pushMatrix();
                     ctx.pose().translate(14.0F, 107.0F - (1.0F - fadeProgress) * 3.0F);
                     ctx.pose().scale(zoom, zoom);
                     hudText(ctx, mc, miniFadeFirst, 0, 12, alpha << 24 | 16777215, false);
                     if (!miniFadeSecond.isBlank()) {
                        hudText(ctx, mc, miniFadeSecond, 0, 27, alpha << 24 | 16777215, false);
                     }

                     ctx.pose().popMatrix();
                  }
               }
            }
         }

         ctx.disableScissor();
         ctx.pose().popMatrix();
         main.walksy.lib.core.render.WLRenderSystem.endHud();
      }
   }

   static void drawIdleNote(GuiGraphicsExtractor g, float x, float y, int color) {
      g.blit(RenderPipelines.GUI_TEXTURED, ICON_NOTE, Math.round(x), Math.round(y), 0.0F, 0.0F, 12, 12, 64, 64, 64, 64, color);
   }

   private static boolean modernText() {
      return config != null && WalksyGlassBridge.available();
   }

   private static boolean hasLyrics() {
      return config != null && config.lyricsEnabled && !"HIDDEN".equals(config.lyricsLayout);
   }

   private static boolean hasMiniControls() {
      return config != null && config.showProgress;
   }

   private static boolean useMinecraftFont(String s) {
      return LyricsFont.needsMinecraft(s);
   }

   private static int textWidth(Minecraft mc, String s) {
      if (modernText() && !useMinecraftFont(s)) {
         float w = WalksyUiBridge.width(s, 12.0F, false);
         if (w >= 0.0F) {
            return Math.round(w);
         }
      }

      return useMinecraftFont(s) ? LyricsFont.width(mc.font, s) : mc.font.width(s);
   }

   private static void hudText(GuiGraphicsExtractor ctx, Minecraft mc, String text, int x, int y, int color, boolean bold) {
      if (useMinecraftFont(text)) {
         LyricsFont.draw(ctx, mc.font, text, x, y, color);
      } else if (!modernText() || !WalksyUiBridge.text(ctx, text, x, y - 1, 12.0F, color, bold)) {
         ctx.text(mc.font, text, x, y, color, false);
      }
   }

   private static void drawMiniControl(GuiGraphicsExtractor ctx, int x, int y, int w, int h, Identifier icon, int iconColor, int fillColor) {
      if(!MusicGlass.draw(ctx,x,y,w,h,h/2f,MusicGlass.Part.BUTTON,false)) drawRounded(ctx,x,y,w,h,h/2f,fillColor);
      int iconSize = Math.min(12, w - 4);
      MusicGlass.icon(ctx,icon,x+(w-iconSize)/2,y+(h-iconSize)/2,iconSize,0xFFFFFFFF);
   }

   private static void drawRounded(GuiGraphicsExtractor ctx, float x, float y, float w, float h, float radius, int color) {
      if (!WalksyUiBridge.rounded(ctx, x, y, w, h, radius, color, color)) {
         ctx.fill((int)x, (int)y, (int)(x + w), (int)(y + h), color);
      }
   }

   private static void drawWave(GuiGraphicsExtractor ctx, Minecraft mc, String text, int x, int y, float frontier, int accent) {
      if (!text.isBlank()) {
         if (LyricsFont.needsMinecraft(text)) {
            float advance = 0.0F;
            int index = 0;
            int offset = 0;

            while (offset < text.length()) {
               int cp = text.codePointAt(offset);
               String glyph = new String(Character.toChars(cp));
               float highlight = smoothstep(0.05F, 0.95F, frontier - index);
               float dist = index + 0.5F - frontier;
               float bump = (float)Math.exp(-dist * dist / 3.2F) * Math.min(1.0F, Math.max(0.0F, frontier));
               int color = AlbumPalette.mix(-5594953, AlbumPalette.mix(-1, accent, 0.2F), highlight);
               LyricsFont.draw(ctx, mc.font, glyph, x + advance, y - 0.4F * bump, color);
               advance += LyricsFont.width(mc.font, glyph);
               offset += Character.charCount(cp);
               index += Character.charCount(cp);
            }
         } else {
            int advance = 0;

            for (int i = 0; i < text.length(); i++) {
               String glyph = text.substring(i, i + 1);
               float passed = frontier - i;
               float highlight = smoothstep(0.05F, 0.95F, passed);
               float dist = i + 0.5F - frontier;
               float bump = (float)Math.exp(-dist * dist / 3.2F) * Math.min(1.0F, Math.max(0.0F, frontier));
               float scale = 1.0F + 0.023F * highlight + 0.014F * bump;
               float raise = 0.12F * highlight + 0.4F * bump;
               int color = AlbumPalette.mix(-5594953, AlbumPalette.mix(-1, accent, 0.2F), highlight);
               int charWidth = textWidth(mc, glyph);
               ctx.pose().pushMatrix();
               ctx.pose().translate(x + advance + charWidth * (1.0F - scale) * 0.5F, y - raise);
               ctx.pose().scale(scale, scale);
               hudText(ctx, mc, glyph, 0, 0, color, false);
               ctx.pose().popMatrix();
               advance += charWidth;
            }
         }
      }
   }

   private static float wordPacedFrontier(String text, float progress) {
      if (text.isEmpty()) {
         return 0.0F;
      }

      float[] weight = new float[text.length()];
      float total = 0.0F;
      int n = text.length();
      int i = 0;

      while (i < n) {
         int start = i;
         boolean space = Character.isWhitespace(text.charAt(i));

         while (i < n && Character.isWhitespace(text.charAt(i)) == space) {
            i++;
         }

         int len = i - start;
         float perChar = space ? 0.3F : (float)(0.7 + 0.8 / Math.sqrt(Math.max(1, len)));

         for (int j = start; j < i; j++) {
            weight[j] = perChar;
            total += perChar;
         }
      }

      float target = Math.max(0.0F, Math.min(1.0F, progress)) * total;

      for (int j = 0; j < n; j++) {
         if (target <= weight[j]) {
            return j + target / Math.max(0.001F, weight[j]);
         }

         target -= weight[j];
      }

      return n;
   }

   private static float smoothstep(float a, float b, float v) {
      float t = Math.max(0.0F, Math.min(1.0F, (v - a) / (b - a)));
      return t * t * (3.0F - 2.0F * t);
   }

   private static String trim(Minecraft mc, String text, int maxWidth) {
      if (textWidth(mc, text) <= maxWidth) {
         return text;
      }

      while (text.length() > 1 && textWidth(mc, text + "…") > maxWidth) {
         text = text.substring(0, text.length() - 1);
      }

      return text + "…";
   }

   private static String[] wrap(Minecraft mc, String input, int maxWidth) {
      String text = input == null ? "" : input.strip().replaceAll(" +", " ");
      if (text.isEmpty()) {
         return new String[]{"", ""};
      }

      if (textWidth(mc, text) <= maxWidth) {
         return new String[]{text, ""};
      }

      String[] words = text.split(" ");
      StringBuilder first = new StringBuilder();
      StringBuilder second = new StringBuilder();

      for (String word : words) {
         if (first.isEmpty()) {
            first.append(word);
         } else if (second.isEmpty() && textWidth(mc, first + " " + word) <= maxWidth) {
            first.append(" ").append(word);
         } else if (second.isEmpty()) {
            second.append(word);
         } else {
            if (textWidth(mc, second + " " + word) > maxWidth) {
               second.append(" ").append(word);
               break;
            }

            second.append(" ").append(word);
         }
      }

      return new String[]{trim(mc, first.toString(), maxWidth), trim(mc, second.toString(), maxWidth)};
   }

   private static String clock(long ms) {
      long seconds = Math.max(0L, ms / 1000L);
      return seconds / 60L + ":" + String.format("%02d", seconds % 60L);
   }

   private static boolean inside(double mx, double my, int x, int y, int w, int h) {
      return mx >= x && mx <= x + w && my >= y && my <= y + h;
   }

   private static float seekPosition(double mouseX, int start, int span) {
      return Math.max(0.0F, Math.min(1.0F, (float)((mouseX - start) / Math.max(1, span))));
   }

   private static final class Layout {
      float fit;
      int screenX;
      int screenY;
      int cardWidth;
      int cardHeight;
      int artX;
      int artY;
      int artSize;
      int textX;
      int right;
      int barX;
      int barY;
      int barWidth;
      int barHeight;
      int buttonWidth;
      int buttonHeight;
      int buttonGap;
      int buttonsY;
      int prevX;
      int playX;
      int nextX;
      int lyricsY;
   }
}
