package de.dualhud;

import com.mojang.blaze3d.platform.InputConstants;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

public final class MediaControlScreen extends main.walksy.lib.core.gui.WLScreen {
   private static final Identifier ICON_CLOSE = Identifier.fromNamespaceAndPath("dualmusichud", "gui/icon/close.png");
   private static final Identifier ICON_PREVIOUS = Identifier.fromNamespaceAndPath("dualmusichud", "gui/icon/previous.png");
   private static final Identifier ICON_PLAY = Identifier.fromNamespaceAndPath("dualmusichud", "gui/icon/play.png");
   private static final Identifier ICON_PAUSE = Identifier.fromNamespaceAndPath("dualmusichud", "gui/icon/pause.png");
   private static final Identifier ICON_NEXT = Identifier.fromNamespaceAndPath("dualmusichud", "gui/icon/next.png");

   private String lastActiveKey = "";
   private String fadingText = "";
   private String previousShownText = "";
   private boolean wasSinging = false;
   private long fadeBegan = 0L;
   private static final long FADE_DURATION_MS = 340L;
   private int plainPage = 0;
   private String plainTrackKey = "";
   private int plainPages = 1;
   private List<String> cachedPlainWrapped = List.of();
   private List<String> cachedPlainSource = List.of();
   private int cachedPlainWidth = -1;
   private record LyricTarget(int x,int y,int width,int height,long start,String track) {}
   private final List<LyricTarget> lyricTargets=new ArrayList<>();
   private boolean seekDragging;
   private int pressedControl;
   private boolean volumeDragging;
   private float volumeFraction;
   private String volumeTrack="";
   private long volumeChanged;
   private float seekFraction;

   public MediaControlScreen(Screen parent) {
      super(parent,"Music Display");
   }

   private int artSize() {
      int result = Math.min(Math.max(84, this.height - 150), Math.max(84, this.width / 3));
      return 22 + result > this.width - 20 ? Math.max(64, this.width - 55) : result;
   }

   private int barY() {
      return Math.min(this.height - 60, 35 + this.artSize() + 62);
   }

   private int buttonY() {
      return this.barY() + 34;
   }

   private float clamp(float f) {
      return Math.max(0.0F, Math.min(1.0F, f));
   }

   private boolean inside(double mx, double my, int x, int y, int w, int h) {
      return mx >= x && mx <= x + w && my >= y && my <= y + h;
   }

   private float position(double mx, int start, int span) {
      return this.clamp((float)((mx - start) / Math.max(1, span)));
   }

   @Override
   public void extract(main.walksy.lib.core.render.WLGraphics2D graphics,int mouseX,int mouseY,float delta) {
      GuiGraphicsExtractor ctx=graphics.context().extractor();
      lyricTargets.clear();
      Minecraft mc = Minecraft.getInstance();
      MediaBridge.Track track = MediaBridge.get(DualMusicHud.config());
      if (track != null) {
         LyricsService.update(track);
      }

      AlbumPalette fallback = track == null ? AlbumPalette.DEMO : AlbumPalette.forProvider(track.provider());
      AlbumPalette pal = track != null ? ArtworkTexture.palette(mc, fallback) : fallback;
      CloudBackdrop.draw(ctx, mc, pal, this.width, this.height);
      ctx.nextStratum();
      int margin = 22;
      int artSize = this.artSize();
      int artX = margin;
      int artY = 35;
      if (!WalksyUiBridge.rounded(ctx, artX, artY, artSize, artSize, 16.0F, pal.primary(), pal.secondary())) {
         ctx.fillGradient(artX, artY, artX + artSize, artY + artSize, pal.primary(), pal.secondary());
      }

      if (track != null && ArtworkTexture.available(mc)) {
         ArtworkTexture.draw(ctx, mc, artX, artY, artSize);
      } else {
         DualMusicHud.drawIdleNote(ctx, artX + artSize / 2 - 4, artY + artSize / 2 - 5, -1);
      }

      String title = track != null ? track.title() : "No song playing";
      String artist = track != null ? track.artist() : "Start Spotify or Apple Music";
      this.info(ctx, this.ellipsize(title, artSize), artX, artY + artSize + 8, -1, true);
      this.info(ctx, this.ellipsize(artist, artSize), artX, artY + artSize + 22, -2306078, false);
      long pos = track != null ? track.positionMs() : 0L;
      long duration = track != null ? track.durationMs() : 0L;
      int barY = this.barY();
      float progress = duration > 0L ? this.clamp((float)((double)pos / duration)) : 0.0F;
      if (this.seekDragging) {
         progress = this.seekFraction;
      }

      int accent = 0xFFFFFFFF;
      if(!MusicGlass.draw(ctx,artX,barY,artSize,6,3,MusicGlass.Part.TRACK,false)) this.round(ctx, artX, barY, artSize, 6.0F, 3.0F, 1735820945);
      if (progress > 0.005F) {
         if(!MusicGlass.draw(ctx,artX,barY,Math.max(3,artSize*progress),6,3,MusicGlass.Part.FILL,false)) this.round(ctx, artX, barY, Math.max(3.0F, artSize * progress), 6.0F, 3.0F, accent);
      }

      if(!MusicGlass.draw(ctx,artX+artSize*progress-6,barY-3,12,12,6,MusicGlass.Part.KNOB,this.seekDragging)) this.round(ctx, artX + artSize * progress - 6.0F, barY - 3, 12.0F, 12.0F, 6.0F, -854273);
      String elapsed = this.clock(this.seekDragging ? (long)((float)duration * progress) : pos);
      this.text(ctx, elapsed, artX, barY + 12, 12.5F, -1251600, false);
      String end = this.clock(duration);
      float smoothWidth = WalksyUiBridge.width(end, 12.5F, false);
      int endWidth = smoothWidth >= 0.0F ? Math.round(smoothWidth) : this.font.width(end);
      this.text(ctx, end, artX + artSize - endWidth, barY + 12, 12.5F, -1251600, false);
      int lyricX = Math.max(artX + artSize + Math.max(48, this.width / 14),volumeX()+22);
      int lyricWidth = Math.max(55, this.width - lyricX - 18);
      long lyricTime = Math.max(0L, pos + DualMusicHud.config().lyricOffsetMs);
      LyricsService.TimedLine active = track != null ? LyricsService.timedLine(lyricTime, duration) : null;
      boolean unsynced = track != null && LyricsService.hasPlainLyrics();
      if (unsynced) {
         String key = track.title() + track.artist();
         if (!key.equals(this.plainTrackKey)) {
            this.plainPage = 0;
            this.plainTrackKey = key;
         }

         this.drawPlainLyrics(
            ctx, lyricX, Math.max(48, this.height / 8), lyricWidth, Math.max(72, this.height - Math.max(48, this.height / 8) - 80), pal.accent()
         );
      } else {
         List<LyricsService.TimedLine> visible = LyricsService.upcoming(lyricTime, duration, 8);
         int lyricY = Math.max(48, this.height / 8);
         int lyricStep = Math.max(20, Math.min(34, (this.height - lyricY - 40) / 8));
         String trackKey = track == null ? "" : track.title() + "|" + track.artist();
         String activeKey = trackKey + "|" + (visible.isEmpty() ? "" : visible.get(0).startMs());
         if (!activeKey.equals(this.lastActiveKey)) {
            if (!this.lastActiveKey.isEmpty() && this.lastActiveKey.startsWith(trackKey + "|")) {
               this.fadingText = this.previousShownText;
               this.fadeBegan = System.nanoTime();
            } else {
               this.fadingText = "";
            }

            this.lastActiveKey = activeKey;
         }

         if (!visible.isEmpty()) {
            this.previousShownText = visible.get(0).text();
         }

         boolean singing = track != null && active != null && LyricsService.vocalActive(active, lyricTime);
         if (this.wasSinging && !singing && !this.previousShownText.isBlank()) {
            this.fadingText = this.previousShownText;
            this.fadeBegan = System.nanoTime();
         }

         this.wasSinging = singing;
         boolean instrumental = InterludeDots.visible(track, lyricTime);
         if (instrumental) {
            InterludeDots.draw(ctx, lyricX, lyricY + 5, 6, lyricTime);
         }

         ctx.enableScissor(lyricX-4,lyricY-22,this.width-8,this.height-18);
         int instrumentalRow = 1;
         for (int i = 0; i < visible.size(); i++) {
            LyricsService.TimedLine entry = visible.get(i);
            boolean focus = DualMusicHud.config().lyricsFocus;
            float scale = i == 0 ? Math.max(1.32F, Math.min(1.84F, lyricWidth / 195.0F)) : (focus ? 1.1F : 1.22F);
            String shown = WordKaraoke.fit(WordKaraoke.painter(ctx,true,LyricsFont.needsMinecraft(entry.text())),entry.text(),lyricWidth/scale-4,12.5f);
            int yy = lyricY + i * lyricStep;
            if (instrumental) {
               if (entry.startMs() <= lyricTime) continue;
               yy = lyricY + instrumentalRow++ * lyricStep;
            }
            lyricTargets.add(new LyricTarget(lyricX,yy-3,lyricWidth,lyricStep,entry.startMs(),trackKey));
            if (i == 0 && lyricTime >= entry.startMs()) {
               if (DualMusicHud.config().karaokeWave) {
                  ctx.pose().pushMatrix();
                  try {ctx.pose().translate(lyricX,yy).scale(scale,scale);
                     WordKaraoke.draw(ctx,entry,shown,0,lyricTime,0,0,12.5f,pal.accent(),true);
                  } finally {ctx.pose().popMatrix();}
               } else {
                  this.info(ctx, shown, lyricX, yy, -330241, true);
               }
            } else {
               this.info(ctx, shown, lyricX, yy, i == 0 ? -1054732 : (focus ? 1709364713 : -1797073431), false);
            }
         }

         if (!instrumental && !this.fadingText.isBlank()) {
            float fraction = Math.max(0.0F, 1.0F - (float)(System.nanoTime() - this.fadeBegan) / 3.4E8F);
            fraction *= fraction;
            if (fraction <= 0.0F) {
               this.fadingText = "";
            } else {
               int alpha = Math.max(0, Math.min(255, Math.round(205.0F * fraction)));
               ctx.pose().pushMatrix();
               ctx.pose().translate(lyricX, lyricY - 13 - (1.0F - fraction) * 3.0F);
               float zoom = 1.0F + (1.0F - fraction) * 0.035F;
               ctx.pose().scale(zoom, zoom);
               this.info(ctx, this.ellipsize(this.fadingText, lyricWidth), 0, 0, alpha << 24 | 16777215, false);
               ctx.pose().popMatrix();
            }
         }
         ctx.disableScissor();
      }

      int buttonsY = this.buttonY();
      int gap = 6;
      int bw = Math.max(36, (artSize - 2 * gap) / 3);
      this.control(ctx, artX, buttonsY, bw, 20, ICON_PREVIOUS, mouseX, mouseY);
      this.control(ctx, artX + bw + gap, buttonsY, bw, 20, track != null && track.playing() ? ICON_PAUSE : ICON_PLAY, mouseX, mouseY);
      this.control(ctx, artX + 2 * (bw + gap), buttonsY, bw, 20, ICON_NEXT, mouseX, mouseY);
      drawVolume(ctx,track,mouseX,mouseY);
      this.drawCloseButton(ctx, this.width - 35, 8, 27, 27, mouseX, mouseY);
   }

   private int volumeWidth(){return 4;}
   private int volumeLength(){return 36;}
   private int volumeX(){int bw=Math.max(36,(artSize()-12)/3);return 22+2*(bw+6)+bw+12;}
   private int volumeY(){return buttonY()-8;}
   private float volumePosition(double my){return clamp(1-(float)((my-volumeY())/volumeLength()));}
   private void drawVolume(GuiGraphicsExtractor g,MediaBridge.Track track,int mx,int my) {
      if(track==null)return;
      int live=AppVolumeStatus.read(track.provider());
      if(live<0)return;
      if(!volumeDragging && System.nanoTime()-volumeChanged>1_500_000_000L)volumeFraction=live/100f;
      int x=volumeX(),y=volumeY(),h=volumeLength();
      float top=y+h*(1-volumeFraction);
      if(!MusicGlass.draw(g,x,y,4,h,2,MusicGlass.Part.TRACK,false))round(g,x,y,4,h,2,0x24FFFFFF);
      if(volumeFraction>0)if(!MusicGlass.draw(g,x,top,4,Math.max(2,h*volumeFraction),2,MusicGlass.Part.FILL,false))round(g,x,top,4,h*volumeFraction,2,0xCCFFFFFF);
      if(!MusicGlass.draw(g,x-2,top-4,8,8,4,MusicGlass.Part.KNOB,volumeDragging))round(g,x-2,top-4,8,8,4,0xFFFFFFFF);
      if(volumeDragging || inside(mx,my,x-6,y-6,16,h+12))text(g,Math.round(volumeFraction*100)+"%",x-9,y-14,10,0xCCFFFFFF,false);
   }

   private void drawPlainLyrics(GuiGraphicsExtractor g, int x, int y, int w, int availableHeight, int accent) {
      int step = 17;
      int count = Math.max(2, Math.min(18, (availableHeight - 32) / step));
      List<String> source = LyricsService.plainLines();
      if (source != this.cachedPlainSource || w != this.cachedPlainWidth) {
         List<String> wrapped = new ArrayList<>();

         for (String line : source) {
            if (!line.isBlank()) {
               StringBuilder row = new StringBuilder();

               for (String word : line.split("\\s+")) {
                  String candidate = row.isEmpty() ? word : row + " " + word;
                  if (row.length() > 0 && this.font.width(candidate) > w) {
                     wrapped.add(row.toString());
                     row.setLength(0);
                     row.append(word);
                  } else {
                     row.setLength(0);
                     row.append(candidate);
                  }
               }

               if (!row.isEmpty()) {
                  wrapped.add(row.toString());
               }
            }
         }

         this.cachedPlainWrapped = List.copyOf(wrapped);
         this.cachedPlainSource = source;
         this.cachedPlainWidth = w;
      }

      List<String> wrapped = this.cachedPlainWrapped;
      this.plainPages = Math.max(1, (wrapped.size() + count - 1) / count);
      this.plainPage = Math.max(0, Math.min(this.plainPage, this.plainPages - 1));
      this.info(g, "Lyrics · Not synchronized", x, y, -2431502, true);
      int from = this.plainPage * count;

      for (int i = 0; i < count && from + i < wrapped.size(); i++) {
         this.info(g, this.ellipsize(wrapped.get(from + i), w), x, y + 24 + i * step, -1316878, false);
      }

      if (this.plainPages > 1) {
         int footerY = Math.min(this.height - 36, y + availableHeight + 3);
         this.info(g, "<  Page " + (this.plainPage + 1) + " / " + this.plainPages + "  >", x, footerY, -4597267, false);
      }
   }

   private void drawCloseButton(GuiGraphicsExtractor g, int x, int y, int w, int h, int mx, int my) {
      boolean hovered = mx >= x && mx < x + w && my >= y && my < y + h;
      int surface = hovered ? UiTheme.accent(DualMusicHud.config()) : 2020045698;
      if(!MusicGlass.draw(g,x,y,w,h,h/2f,MusicGlass.Part.BUTTON,hovered)) this.round(g, x, y, w, h, h / 2.0F, surface);
      int c = main.walksy.lib.core.gui.style.Theme.get().label();
      this.blitIcon(g, ICON_CLOSE, x + (w - 12) / 2, y + (h - 12) / 2, 12, c);
   }

   private void blitIcon(GuiGraphicsExtractor g, Identifier id, int x, int y, int size, int color) {
      MusicGlass.icon(g,id,x,y,size,color);
   }

   private void round(GuiGraphicsExtractor g, float x, float y, float w, float h, float radius, int color) {
      if (!WalksyUiBridge.rounded(g, x, y, w, h, radius, color, color)) {
         g.fill((int)x, (int)y, (int)(x + w), (int)(y + h), color);
      }
   }

   private void text(GuiGraphicsExtractor g, String value, int x, int y, float size, int color, boolean bold) {
      if (LyricsFont.needsMinecraft(value)) {
         LyricsFont.draw(g, this.font, value, x, y, color);
      } else if (!WalksyUiBridge.text(g, value, x, y, size, color, bold)) {
         g.text(this.font, value, x, y, color, false);
      }
   }

   @Override
   public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
      if (event.button() != InputConstants.MOUSE_BUTTON_LEFT) {
         return super.mouseClicked(event, doubleClick);
      }

      pressedControl = 0;
      double x = event.x();
      double y = event.y();
      if(event.button()==InputConstants.MOUSE_BUTTON_LEFT) for(var target:lyricTargets) {
         if(inside(x,y,target.x,target.y,target.width,target.height)) {
            var playing=MediaBridge.get(DualMusicHud.config());
            if(playing==null || !target.track.equals(playing.title()+"|"+playing.artist()))return false;
            MediaBridge.seek(Math.clamp(target.start-DualMusicHud.config().lyricOffsetMs,0L,Math.max(0L,playing.durationMs())));return true;
         }
      }
      int aw = this.artSize();
      var playingVolume=MediaBridge.get(DualMusicHud.config());
      if(playingVolume!=null && AppVolumeStatus.read(playingVolume.provider())>=0 && inside(x,y,volumeX()-6,volumeY()-6,16,volumeLength()+12)) {
         volumeDragging=true;volumeTrack=playingVolume.provider();volumeFraction=volumePosition(y);return true;
      }
      int bx = 22;
      int gap = 6;
      int bw = Math.max(36, (aw - 2 * gap) / 3);
      if (this.inside(x, y, this.width - 34, 8, 26, 25)) {
         pressedControl = 1;
         return true;
      }

      if (LyricsService.hasPlainLyrics()) {
         int lyricX = Math.max(22 + this.artSize() + Math.max(48, this.width / 14),volumeX()+22);
         int top = Math.max(48, this.height / 8);
         int footerY = Math.min(this.height - 36, top + Math.max(72, this.height - top - 80) + 3);
         if (this.inside(x, y, lyricX, footerY - 6, this.width - lyricX - 12, 26)) {
            if (x < lyricX + 85) {
               this.plainPage = Math.max(0, this.plainPage - 1);
            } else {
               this.plainPage = Math.min(this.plainPages - 1, this.plainPage + 1);
            }

            return true;
         }
      }

      if (this.inside(x, y, bx, this.barY() - 10, aw, 28)) {
         MediaBridge.Track current = MediaBridge.get(DualMusicHud.config());
         if (current != null && current.durationMs() > 0L) {
            this.seekDragging = true;
            this.seekFraction = this.position(x, bx, aw);
            return true;
         }
      }

      pressedControl = controlAt(x,y);
      return pressedControl!=0 || super.mouseClicked(event,doubleClick);
   }

   private int controlAt(double x,double y) {
      if(inside(x,y,width-35,8,27,27))return 1;
      int bw=Math.max(36,(artSize()-12)/3);
      for(int i=0;i<3;i++)if(inside(x,y,22+i*(bw+6),buttonY(),bw,20))return i+2;
      return 0;
   }

   @Override
   public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
      if(volumeDragging){volumeFraction=volumePosition(event.y());return true;}
      if (this.seekDragging) {
         this.seekFraction = this.position(event.x(), 22, this.artSize());
         return true;
      } else {
         return super.mouseDragged(event, dx, dy);
      }
   }

   @Override
   public boolean mouseReleased(MouseButtonEvent event) {
      if(event.button()!=InputConstants.MOUSE_BUTTON_LEFT)return super.mouseReleased(event);
      if(volumeDragging) {
         volumeDragging=false;volumeFraction=volumePosition(event.y());
         var playing=MediaBridge.get(DualMusicHud.config());
         if(playing!=null && playing.provider().equals(volumeTrack) && AppVolumeStatus.read(playing.provider())>=0) {
            MediaBridge.setAppVolume(Math.round(volumeFraction*100));volumeChanged=System.nanoTime();
         }
         return true;
      }
      if(pressedControl!=0) {
         int pressed=pressedControl;pressedControl=0;
         if(controlAt(event.x(),event.y())==pressed) {
            switch(pressed) {
               case 1 -> onClose();
               case 2 -> MediaBridge.previous();
               case 3 -> MediaBridge.togglePlayPause();
               case 4 -> MediaBridge.next();
            }
         }
         return true;
      }
      if (this.seekDragging) {
         this.seekDragging = false;
         this.seekFraction = this.position(event.x(),22,this.artSize());
         MediaBridge.Track current = MediaBridge.get(DualMusicHud.config());
         if (current != null && current.durationMs() > 0L) {
            MediaBridge.seek((long)(this.seekFraction * (float)current.durationMs()));
         }

         return true;
      } else {
         return super.mouseReleased(event);
      }
   }

   private void info(GuiGraphicsExtractor g, String s, int x, int y, int color, boolean bold) {
      if (LyricsFont.needsMinecraft(s)) {
         LyricsFont.draw(g, this.font, s, x, y, color);
      } else {
         if (!WalksyUiBridge.text(g, s, x, y, 14.0F, color, bold)) {
            g.text(this.font, s, x, y, color, false);
         }
      }
   }

   private void control(GuiGraphicsExtractor g, int x, int y, int w, int h, Identifier icon, int mx, int my) {
      boolean hovered = this.inside(mx, my, x, y, w, h);
      int surface = hovered ? UiTheme.accent(DualMusicHud.config()) : 2020045698;
      if(!MusicGlass.draw(g,x,y,w,h,h/2f,MusicGlass.Part.BUTTON,hovered)) this.round(g, x, y, w, h, h / 2.0F, surface);
      int iconSize = 14;
      this.blitIcon(g, icon, x + (w - iconSize) / 2, y + (h - iconSize) / 2, iconSize, main.walksy.lib.core.gui.style.Theme.get().label());
   }

   private void drawKaraokeLine(GuiGraphicsExtractor ctx, String line, int x, int y, int accent, float scale, float frontier) {
      ctx.pose().pushMatrix();
      ctx.pose().translate(x, y);
      ctx.pose().scale(scale, scale);
      if (LyricsFont.needsMinecraft(line)) {
         float cursor = 0.0F;
         int charIndex = 0;
         int offset = 0;

         while (offset < line.length()) {
            int cp = line.codePointAt(offset);
            String glyph = new String(Character.toChars(cp));
            float z = Math.max(0.0F, Math.min(1.0F, frontier - charIndex));
            float fade = z * z * (3.0F - 2.0F * z);
            int color = AlbumPalette.mix(-5726028, AlbumPalette.mix(-1, accent, 0.15F), fade);
            float d = charIndex + 0.5F - frontier;
            float bump = (float)Math.exp(-d * d / 4.0F);
            LyricsFont.draw(ctx, this.font, glyph, cursor, -0.35F * bump, color);
            cursor += LyricsFont.width(this.font, glyph);
            offset += Character.charCount(cp);
            charIndex += Character.charCount(cp);
         }

         ctx.pose().popMatrix();
      } else {
         int cursor = 0;
         boolean smooth = WalksyGlassBridge.available();

         for (int i = 0; i < line.length(); i++) {
            String glyph = line.substring(i, i + 1);
            float z = Math.max(0.0F, Math.min(1.0F, frontier - i));
            float fade = z * z * (3.0F - 2.0F * z);
            int color = AlbumPalette.mix(-5726028, AlbumPalette.mix(-1, accent, 0.15F), fade);
            float distance = i + 0.5F - frontier;
            float bump = (float)Math.exp(-distance * distance / 4.0F);
            ctx.pose().pushMatrix();
            ctx.pose().translate(cursor, -0.28F * bump);
            if (!smooth || LyricsFont.needsMinecraft(glyph) || !WalksyUiBridge.text(ctx, glyph, 0.0F, 0.0F, 12.5F, color, true)) {
               ctx.text(this.font, glyph, 0, 0, color, false);
            }

            ctx.pose().popMatrix();
            float adv = smooth && !LyricsFont.needsMinecraft(glyph) ? WalksyUiBridge.width(glyph, 12.5F, true) : -1.0F;
            cursor += adv >= 0.0F ? Math.round(adv) : this.font.width(glyph);
         }

         ctx.pose().popMatrix();
      }
   }

   private String ellipsize(String s, int max) {
      if ((LyricsFont.needsMinecraft(s) ? LyricsFont.width(this.font, s) : this.font.width(s)) <= max) {
         return s;
      }

      while (s.length() > 1 && (LyricsFont.needsMinecraft(s) ? LyricsFont.width(this.font, s + "…") : this.font.width(s + "…")) > max) {
         s = s.substring(0, s.offsetByCodePoints(0, s.codePointCount(0, s.length()) - 1));
      }

      return s + "…";
   }

   private String clock(long time) {
      long s = Math.max(0L, time) / 1000L;
      return s / 60L + ":" + String.format("%02d", s % 60L);
   }

   @Override
   public boolean isPauseScreen() { return true; }

   @Override
   public void onClose() {
      this.minecraft.gui.setScreen(this.parent);
   }
}
