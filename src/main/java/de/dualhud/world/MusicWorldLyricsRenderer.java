package de.dualhud.world;

import com.mojang.blaze3d.pipeline.RenderTarget;
import de.dualhud.AlbumPalette;
import de.dualhud.DualMusicHud;
import de.dualhud.HudConfig;
import de.dualhud.LyricsService;
import de.dualhud.MediaBridge;
import de.dualhud.UiTheme;
import net.minecraft.client.renderer.state.CameraRenderState;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Random;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.Font.GlyphVisitor;
import net.minecraft.client.gui.font.TextRenderable;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.FontDescription.Resource;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ClipContext.Block;
import net.minecraft.world.level.ClipContext.Fluid;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.HitResult.Type;
import net.minecraft.world.phys.shapes.CollisionContext;
import org.joml.Matrix4f;
import org.joml.Vector3f;

public final class MusicWorldLyricsRenderer {
   private static final float BLOCKS_PER_PIXEL = 0.044F;
   private static final Style WORLD_FONT_STYLE = Style.EMPTY.withFont(new Resource(Identifier.fromNamespaceAndPath("dualmusichud", "world_lyrics")));
   private static final float GLOW_PULSE_SPEED = 0.0042F;
   private static final long FADE_IN_MS = 240L;
   private static final long FADE_OUT_MS = 260L;
   private static final long PREROLL_MS = 80L;
   private static final long LATE_LIMIT_MS = 650L;
   private static final int MAX_WORDS = 2;
   private static final float RISE_BLOCKS = 0.16F;
   private static final Random RANDOM = new Random();
   private static final Set<String> SPAWNED = new HashSet<>();
   private static final List<MusicWorldLyricsRenderer.Word> WORDS = new ArrayList<>();
   private static List<LyricsService.Word> previousWordTimings=List.of();
   private static final List<SkyGlyph> FRAME_GLYPHS = new ArrayList<>(96);
   private static String trackKey = "";
   private static long previousPosition = -1L;
   private static String previousMode = "";
   private static long previousLineStart = Long.MIN_VALUE;
   private static String previousLineText = "";
   private static Font previousFont;
   private static long skySequence;
   private static List<MusicWorldLyricsRenderer.Segment> segments = List.of();

   private MusicWorldLyricsRenderer() {
   }

   public static boolean enabled() {
      HudConfig cfg = DualMusicHud.config();
      Minecraft mc = Minecraft.getInstance();
      return cfg != null && cfg.visible && cfg.lyricsEnabled && cfg.inWorldLyrics && mc.player != null && mc.level != null && mc.screen == null;
   }

   public static void render(RenderTarget target, CameraRenderState camera) {
      if (enabled()) {
         Minecraft mc = Minecraft.getInstance();
         HudConfig cfg = DualMusicHud.config();
         MediaBridge.Track track = MediaBridge.get(cfg);
         if (track != null && track.playing()) {
            long position = Math.max(0L, track.positionMs() + cfg.lyricOffsetMs);
            String key = track.title() + track.artist() + track.durationMs();
            String mode = cfg.worldLyricsMode;
            if (!key.equals(trackKey) || !mode.equals(previousMode) || previousPosition >= 0L && (position < previousPosition-100L || Math.abs(position - previousPosition) > 3000L)) {
               reset();
               trackKey = key;
               previousMode = mode;
            }

            previousPosition = position;
            LyricsService.TimedLine line = LyricsService.timedLine(position, track.durationMs());
            long now = System.nanoTime();
            Vec3 frameCamera = camera.pos;
            Vec3 eyes = frameCamera;
            float cameraYaw = mc.gameRenderer.getMainCamera().yRot();
            float cameraPitch = -mc.gameRenderer.getMainCamera().xRot();
            if (line != null && LyricsService.vocalActive(line, position) && !line.text().isBlank()) {
               if(line.startMs()==previousLineStart && !previousWordTimings.equals(line.words())) {WORDS.clear();SPAWNED.clear();}
               if (!previousWordTimings.equals(line.words()) || line.startMs() != previousLineStart || !line.text().equals(previousLineText) || previousFont != mc.font) {
                  segments = splitWords(line);
                  previousWordTimings=line.words();
                  previousLineStart = line.startMs();
                  previousLineText = line.text();
                  previousFont = mc.font;
               }

               if ("AROUND_YOU".equals(mode)) {
                  spawnDue(segments, position, now, eyes, cameraYaw, cameraPitch, mc.font);
               } else {
                  spawnSkyGroups(segments, position, now, eyes, cameraYaw, cameraPitch, mc.font);
               }
            }

            List<SkyGlyph> glyphs = FRAME_GLYPHS;
            glyphs.clear();
            int activeColor = AlbumPalette.mix(-1, UiTheme.accent(cfg), 0.45F);
            double viewYaw = Math.toRadians(cameraYaw);
            double forwardX = -Math.sin(viewYaw);
            double forwardZ = Math.cos(viewYaw);
            Iterator<MusicWorldLyricsRenderer.Word> it = WORDS.iterator();

            while (it.hasNext()) {
               MusicWorldLyricsRenderer.Word word = it.next();
               float age = (float)(now - word.born) / 1000000.0F;
               if (word.leave < 0L && age > (float)(FADE_IN_MS + word.hold)) {
                  word.leave = now;
               }

               float out = word.leave < 0L ? 0.0F : Easing.clamp01((float)(now - word.leave) / 1000000.0F / FADE_OUT_MS);
               if (out >= 1.0F) {
                  it.remove();
               } else {
                  float in = Easing.outCubic(age / FADE_IN_MS);
                  float fade = Easing.inOutSine(out);
                  float opacity = in * (1.0F - fade);
                  if (!(opacity < 0.01F)) {
                     double px = word.x - frameCamera.x;
                     double py = word.y - frameCamera.y;
                     double pz = word.z - frameCamera.z;
                     double horizontalDistance = Math.sqrt(px * px + pz * pz);
                     if (!(horizontalDistance > 0.5) || !(px * forwardX + pz * forwardZ < -0.2 * horizontalDistance)) {
                        float lift = -(1.0F - Easing.outQuint(age / FADE_IN_MS)) * RISE_BLOCKS + fade * RISE_BLOCKS;
                        float size = word.worldScale * (0.9F + 0.1F * in) * (1.0F + 0.05F * fade);
                        Matrix4f basis = bannerBasis(word.yaw, word.elevation)
                           .setTranslation((float)px, (float)(py + lift), (float)pz)
                           .rotateY((float)Math.toRadians(word.twist))
                           .rotateZ((float)Math.toRadians(word.roll))
                           .scale(size);
                        for (MusicWorldLyricsRenderer.Glyph glyph : word.glyphs) {
                           var timing=word.glyphTiming[Math.min(glyph.index,word.glyphTiming.length-1)];
                           float progress=timing==null?1:timing.progress(position);
                           float highlightedChars=timing==null?word.glyphCount:progress*timing.text().codePointCount(0,timing.text().length());
                           int firstGlyph=0;
                           if(timing!=null) while(firstGlyph<word.glyphTiming.length && word.glyphTiming[firstGlyph]!=timing)firstGlyph++;
                           float highlight=timing==null?1:Easing.clamp01(highlightedChars-(glyph.index-firstGlyph));
                           float glow=timing==null?0:timing.glow(position);
                           float wave=glow;
                           float bump=glow*.8f;
                           int foreground = AlbumPalette.mix(-6445124, activeColor, highlight);
                           int color = Math.round(opacity * 255.0F) << 24 | foreground & 16777215;
                           Matrix4f pose = new Matrix4f(basis).translate(glyph.x - word.width / 2.0F, -5.0F - bump, 0.0F).scale(1+.025f*glow);
                           float intensity = wave * opacity;
                           if (intensity > 0.01F) {
                              int core = Math.round(intensity * 0.18F * 255.0F) << 24 | activeColor & 16777215;

                              for (TextRenderable item : glyph.renderables) {
                                 glyphs.add(new SkyGlyph(item, new Matrix4f(pose).translate(-glow*.25f, glow*.15f, -0.012F).scale(1+.07f*glow), core, 1, true));
                              }
                           }

                           for (TextRenderable item : glyph.renderables) {
                              glyphs.add(new SkyGlyph(item, pose, color, 2, true));
                           }
                        }
                     }
                  }
               }
            }

            if (!glyphs.isEmpty()) {
               GlyphDrawer.draw(target, glyphs, GlyphDrawer.FRONT_SLOT);
            }
         } else {
            reset();
         }
      }
   }

   private static List<MusicWorldLyricsRenderer.Segment> splitWords(LyricsService.TimedLine line) {
      String text = line.text().strip();
      List<String> words = new ArrayList<>();

      for (String part : text.split("\\s+")) {
         if (!part.isBlank()) {
            words.add(part);
         }
      }

      if (words.isEmpty()) {
         return List.of();
      }

      if (!line.words().isEmpty()) {
         var precise=new ArrayList<Segment>();int i=0;
         for(var word:line.words()) precise.add(new Segment(word.text(),word.begin(),word.end(),line.startMs()+"/"+(i++),true));
         return List.copyOf(precise);
      }
      List<Long> timestamps = line.wordTimes();
      boolean precise = timestamps.size() == words.size();
      List<MusicWorldLyricsRenderer.Segment> out = new ArrayList<>();
      long span = Math.max(1L, LyricsService.vocalEndMs(line) - line.startMs());

      for (int i = 0; i < words.size(); i++) {
         long when = precise ? timestamps.get(i) : line.startMs() + span * i / words.size();
         long next = precise && i + 1 < words.size() ? timestamps.get(i + 1) : line.startMs() + span * (i + 1) / words.size();
         if (i == words.size() - 1) {
            next = Math.max(next, LyricsService.vocalEndMs(line));
         }

         out.add(new MusicWorldLyricsRenderer.Segment(words.get(i), when, Math.max(when + 90L, next), line.startMs() + "/" + i));
      }

      return List.copyOf(out);
   }

   private static void spawnDue(List<MusicWorldLyricsRenderer.Segment> segments, long position, long now, Vec3 eyes, float yaw, float pitch, Font font) {
      for (MusicWorldLyricsRenderer.Segment segment : segments) {
         if (segment.start > position + PREROLL_MS) {
            break;
         }

         if (position - segment.start <= LATE_LIMIT_MS && SPAWNED.add(segment.key)) {
            int before=WORDS.size();
            spawn(
               segment.text,
               segment.key,
               Math.max(1200L, segment.end - segment.start + 450L),
               Math.max(170L, segment.end - position),
               now,
               eyes,
               yaw,
               pitch,
               font
            );
            if(WORDS.size()>before && segment.precise) attachTiming(WORDS.getLast(),segment.text,List.of(new LyricsService.Word(segment.text,segment.start,segment.end,0,segment.text.length())));
         }
      }

      limit();
   }

   private static void spawnSkyGroups(List<MusicWorldLyricsRenderer.Segment> segments, long position, long now, Vec3 eyes, float yaw, float pitch, Font font) {
      int max = 2;

      for (int first = 0; first < segments.size(); first += max) {
         int end = Math.min(segments.size(), first + max);
         MusicWorldLyricsRenderer.Segment start = segments.get(first);
         MusicWorldLyricsRenderer.Segment last = segments.get(end - 1);
         if (start.start <= position + PREROLL_MS && position - last.end <= 450L) {
            String groupKey = start.key + "/group";
            if (SPAWNED.add(groupKey)) {
               StringBuilder combined = new StringBuilder();

               for (int i = first; i < end; i++) {
                  if (i > first) {
                     combined.append(' ');
                  }

                  combined.append(segments.get(i).text);
               }

               int before=WORDS.size();
               spawnSky(combined.toString(), Math.max(900L, last.end - start.start), Math.max(170L, last.end - position), now, eyes, yaw, pitch, font);
               if(WORDS.size()>before) {
                  var times=new ArrayList<LyricsService.Word>();int cursor=0;
                  for(int i=first;i<end;i++) {
                     var segment=segments.get(i);
                     if(segment.precise) times.add(new LyricsService.Word(segment.text,segment.start,segment.end,cursor,cursor+segment.text.length()));
                     cursor+=segment.text.length()+1;
                  }
                  attachTiming(WORDS.getLast(),combined.toString(),times);
               }
            }
         }
      }

      limit();
   }

   private static void attachTiming(Word word,String text,List<LyricsService.Word> times) {
      for(int i=0;i<word.glyphTiming.length;i++) {
         int offset=text.offsetByCodePoints(0,Math.min(i,text.codePointCount(0,text.length())));
         for(var timing:times) if(offset>=timing.from()&&offset<timing.to()) {word.glyphTiming[i]=timing;break;}
      }
   }

   private static void spawn(String text, String key, long hold, long highlightedFor, long now, Vec3 eyes, float yaw, float pitch, Font font) {
      Style fontStyle = WORLD_FONT_STYLE;
      Component wordComponent = Component.literal(text).withStyle(fontStyle);
      List<MusicWorldLyricsRenderer.Glyph> rendered = new ArrayList<>();
      float pen = 0.0F;
      int index = 0;

      for (int offset = 0; offset < text.length(); index++) {
         int cp = text.codePointAt(offset);
         String letter = new String(Character.toChars(cp));
         Component piece = Component.literal(letter).withStyle(fontStyle);
         final List<TextRenderable> prepared = new ArrayList<>(2);
         font.prepareText(piece.getVisualOrderText(), 0.0F, 0.0F, -1, false, false, 0).visit(new GlyphVisitor() {
            @Override
            public void acceptGlyph(TextRenderable.Styled glyph) {
               prepared.add(glyph);
            }
         });
         rendered.add(new MusicWorldLyricsRenderer.Glyph(pen, index, List.copyOf(prepared)));
         pen += font.width(piece);
         offset += Character.charCount(cp);
      }

      float width = font.width(wordComponent);
      float sizeFactor = VideoLayout.letters(text) >= 6 ? 1.0F : 0.88F;
      List<VideoLayout.Seen> previous = seen(eyes, yaw, now);
      VideoLayout.Spot spot = VideoLayout.nextSpot(
         RANDOM, previous, pitch, width * BLOCKS_PER_PIXEL * sizeFactor, 9.0F * BLOCKS_PER_PIXEL * sizeFactor, candidate -> behindBlock(eyes, yaw, candidate)
      );
      if (spot != null) {
         float wordYaw = yaw + spot.yawOffset();
         double radians = Math.toRadians(wordYaw);
         double x = eyes.x - Math.sin(radians) * spot.distance();
         double z = eyes.z + Math.cos(radians) * spot.distance();
         double y = eyes.y + spot.height();
         float elevation = (float)Math.toDegrees(Math.atan2(spot.height(), spot.distance()));
         WORDS.add(
            new MusicWorldLyricsRenderer.Word(
               x,
               y,
               z,
               wordYaw,
               elevation,
               spot.twist(),
               spot.roll(),
               spot.yawOffset(),
               width,
               sizeFactor * 9.0F,
               BLOCKS_PER_PIXEL,
               now,
               hold,
               highlightedFor,
               false,
               List.copyOf(rendered)
            )
         );
      }
   }

   private static void spawnSky(String text, long hold, long highlightedFor, long now, Vec3 eyes, float yaw, float pitch, Font font) {
      Style style = WORLD_FONT_STYLE;
      List<MusicWorldLyricsRenderer.Glyph> glyphs = new ArrayList<>();
      float pen = 0.0F;
      int index = 0;

      for (int offset = 0; offset < text.length(); index++) {
         int cp = text.codePointAt(offset);
         String letter = new String(Character.toChars(cp));
         Component piece = Component.literal(letter).withStyle(style);
         final List<TextRenderable> prepared = new ArrayList<>(2);
         font.prepareText(piece.getVisualOrderText(), 0.0F, 0.0F, -1, false, false, 0).visit(new GlyphVisitor() {
            @Override
            public void acceptGlyph(TextRenderable.Styled glyph) {
               prepared.add(glyph);
            }
         });
         glyphs.add(new MusicWorldLyricsRenderer.Glyph(pen, index, List.copyOf(prepared)));
         pen += font.width(piece);
         offset += Character.charCount(cp);
      }

      float skyScale = 0.095F;
      float[] yawSlots = new float[]{-31.0F, 26.0F, -11.0F, 38.0F, 9.0F, -40.0F, 18.0F};
      float[] heightSlots = new float[]{8.0F, 5.0F, 10.0F, 7.0F, 12.0F, 6.0F, 9.0F};
      int startSlot = (int)(skySequence++ % yawSlots.length);
      int bestSlot = startSlot;
      double bestScore = -Double.MAX_VALUE;

      for (int candidate = 0; candidate < yawSlots.length; candidate++) {
         int slot = (startSlot + candidate) % yawSlots.length;
         float groupYaw = yaw + yawSlots[slot];
         float height = heightSlots[slot] + Math.max(-1.5F, Math.min(1.5F, pitch * 0.025F));
         float distance = 29.0F;
         double rad = Math.toRadians(groupYaw);
         double cx = eyes.x - Math.sin(rad) * 29.0;
         double cz = eyes.z + Math.cos(rad) * 29.0;
         double cy = eyes.y + height;
         double score = -candidate * 0.04;

         for (MusicWorldLyricsRenderer.Word previous : WORDS) {
            if (previous.skyMode) {
               double dx = previous.x - eyes.x;
               double dz = previous.z - eyes.z;
               double previousYaw = Math.toDegrees(Math.atan2(-dx, dz));
               double deltaYaw = Math.abs(Mth.wrapDegrees((float)(groupYaw - previousYaw)));
               double previousElevation = Math.toDegrees(Math.atan2(previous.y - eyes.y, Math.hypot(dx, dz)));
               double elevation = Math.toDegrees(Math.atan2(height, 29.0));
               double separation = Math.hypot(deltaYaw, (elevation - previousElevation) * 1.4);
               double textHalfWidth = Math.toDegrees(Math.atan2(pen * 0.095F * 0.5, 29.0));
               double oldHalfWidth = Math.toDegrees(Math.atan2(previous.width * previous.worldScale * 0.5, 29.0));
               score += Math.min(55.0, separation - textHalfWidth - oldHalfWidth);
            }
         }

         if (score > bestScore) {
            bestScore = score;
            bestSlot = slot;
         }
      }

      float distance = 29.0F;
      float groupYaw = yaw + yawSlots[bestSlot];
      float height = heightSlots[bestSlot] + Math.max(-1.5F, Math.min(1.5F, pitch * 0.025F));
      double rad = Math.toRadians(groupYaw);
      double x = eyes.x - Math.sin(rad) * 29.0;
      double z = eyes.z + Math.cos(rad) * 29.0;
      double y = eyes.y + height;
      float elevation = (float)Math.toDegrees(Math.atan2(height, 29.0));
      WORDS.add(
         new MusicWorldLyricsRenderer.Word(
            x,
            y,
            z,
            groupYaw,
            elevation,
            0.0F,
            0.0F,
            yawSlots[bestSlot],
            pen,
            9.0F,
            0.095F,
            now,
            hold,
            highlightedFor,
            true,
            List.copyOf(glyphs)
         )
      );
   }

   private static List<VideoLayout.Seen> seen(Vec3 eyes, float yaw, long now) {
      List<VideoLayout.Seen> seen = new ArrayList<>();

      for (MusicWorldLyricsRenderer.Word word : WORDS) {
         if (word.leave < 0L || !((float)(now - word.leave) / 1000000.0F > 156.0F)) {
            double dx = word.x - eyes.x;
            double dy = word.y - eyes.y;
            double dz = word.z - eyes.z;
            float worldYaw = (float)Math.toDegrees(Math.atan2(-dx, dz));
            float horizontal = (float)Math.sqrt(dx * dx + dz * dz);
            seen.add(VideoLayout.seen(Mth.wrapDegrees(worldYaw - yaw), horizontal, (float)dy, word.width * word.worldScale, word.height * word.worldScale));
         }
      }

      return seen;
   }

   private static boolean behindBlock(Vec3 eyes, float yaw, VideoLayout.Spot spot) {
      Level level = Minecraft.getInstance().level;
      if (level == null) {
         return false;
      }

      double radians = Math.toRadians(yaw + spot.yawOffset());
      Vec3 word = new Vec3(eyes.x - Math.sin(radians) * spot.distance(), eyes.y + spot.height(), eyes.z + Math.cos(radians) * spot.distance());
      return level.clip(new ClipContext(eyes, word, Block.VISUAL, Fluid.NONE, CollisionContext.empty())).getType() != Type.MISS;
   }

   private static void limit() {
      int alive = 0;

      for (MusicWorldLyricsRenderer.Word word : WORDS) {
         if (word.leave < 0L) {
            alive++;
         }
      }

      long now = System.nanoTime();

      for (MusicWorldLyricsRenderer.Word word : WORDS) {
         if (alive <= MAX_WORDS) {
            break;
         }

         if (word.leave < 0L) {
            word.leave = now;
            alive--;
         }
      }
   }

   private static Matrix4f bannerBasis(float yawDeg, float elevationDeg) {
      double yaw = Math.toRadians(yawDeg);
      double elevation = Math.toRadians(elevationDeg);
      Vector3f forward = new Vector3f((float)(-Math.sin(yaw) * Math.cos(elevation)), (float)Math.sin(elevation), (float)(Math.cos(yaw) * Math.cos(elevation)));
      Vector3f right = new Vector3f(forward).cross(0.0F, 1.0F, 0.0F).normalize();
      Vector3f up = new Vector3f(right).cross(forward).normalize();
      return new Matrix4f(right.x, right.y, right.z, 0.0F, -up.x, -up.y, -up.z, 0.0F, -forward.x, -forward.y, -forward.z, 0.0F, 0.0F, 0.0F, 0.0F, 1.0F);
   }

   private static void reset() {
      WORDS.clear();
      SPAWNED.clear();
      previousLineStart = Long.MIN_VALUE;
      previousLineText = "";
      previousPosition = -1L;
      segments = List.of();
      skySequence = 0L;
   }

   private record Glyph(float x, int index, List<TextRenderable> renderables) {
   }

   private record Segment(String text, long start, long end, String key, boolean precise) {
      Segment(String text,long start,long end,String key){this(text,start,end,key,false);}
   }

   private static final class Word {
      final double x;
      final double y;
      final double z;
      final float yaw;
      final float elevation;
      final float twist;
      final float roll;
      final float yawOffset;
      final float width;
      final float height;
      final float worldScale;
      final long born;
      final long hold;
      final long highlightedFor;
      final boolean skyMode;
      final List<MusicWorldLyricsRenderer.Glyph> glyphs;
      final int glyphCount;
      LyricsService.Word[] glyphTiming;
      long leave = -1L;

      Word(
         double x,
         double y,
         double z,
         float yaw,
         float elevation,
         float twist,
         float roll,
         float yawOffset,
         float width,
         float height,
         float worldScale,
         long born,
         long hold,
         long highlightedFor,
         boolean skyMode,
         List<MusicWorldLyricsRenderer.Glyph> glyphs
      ) {
         this.x = x;
         this.y = y;
         this.z = z;
         this.yaw = yaw;
         this.elevation = elevation;
         this.twist = twist;
         this.roll = roll;
         this.yawOffset = yawOffset;
         this.width = width;
         this.height = height;
         this.worldScale = worldScale;
         this.born = born;
         this.hold = hold;
         this.highlightedFor = highlightedFor;
         this.skyMode = skyMode;
         this.glyphs = glyphs;
         this.glyphCount = glyphs.size();
         this.glyphTiming = new LyricsService.Word[glyphs.size()];
      }
   }
}
