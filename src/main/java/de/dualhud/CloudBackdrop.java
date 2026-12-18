package de.dualhud;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Supplier;
import main.walksy.lib.api.render.PreviewCanvas;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;

public final class CloudBackdrop {
   private static final ExecutorService WORKER = Executors.newSingleThreadExecutor(r -> {
      Thread t = new Thread(r, "music-display-cloud-init");
      t.setDaemon(true);
      return t;
   });
   private static final int MARGIN = 160;
   private static final CloudBackdrop.Layer MINI_A = new CloudBackdrop.Layer("mini_cloud_a");
   private static final CloudBackdrop.Layer MINI_B = new CloudBackdrop.Layer("mini_cloud_b");
   private static final CloudBackdrop.Layer BIG_A = new CloudBackdrop.Layer("big_cloud_a");
   private static final CloudBackdrop.Layer BIG_B = new CloudBackdrop.Layer("big_cloud_b");
   private static final CloudBackdrop.Layer PREVIEW_A = new CloudBackdrop.Layer("preview_cloud_a");
   private static final CloudBackdrop.Layer PREVIEW_B = new CloudBackdrop.Layer("preview_cloud_b");
   private static final Identifier[] MOTION_IDS = new Identifier[]{
      Identifier.fromNamespaceAndPath("dualmusichud", "motion_a"), Identifier.fromNamespaceAndPath("dualmusichud", "motion_b")
   };
   private static int motionFront = -1;
   private static int motionPrevious = -1;
   private static long motionSwapNs;
   private static long motionSubmitNs;
   private static CompletableFuture<byte[]> motionPending;
   private static String motionPendingPalette = "";
   private static String motionTargetKey = "";
   private static AlbumPalette motionSource;
   private static AlbumPalette motionTarget;
   private static long motionPaletteNs;

   private CloudBackdrop() {
   }

   private static boolean animate() {
      HudConfig config = DualMusicHud.config();
      return config != null && config.animatedGradient && config.dynamicGradient;
   }

   private static float phase() {
      return animate() ? (float)(System.nanoTime() * 1.0E-9) : 0.0F;
   }

   private static float xOffset(float t, int margin, int layer) {
      return margin * 0.5F + margin * 0.49F * (float)Math.sin(t * (layer == 0 ? 0.72F : -0.88F) + layer * 1.8F);
   }

   private static float yOffset(float t, int margin, int layer) {
      return margin * 0.5F + margin * 0.49F * (float)Math.cos(t * (layer == 0 ? 0.66F : 1.07F) + layer * 2.0F);
   }

   private static byte[] cardBytes(AlbumPalette palette, int width, int height, int opacity, double t) {
      try {
         return CloudPaletteRaster.cardPng(palette, width + MARGIN, height + MARGIN, 0, opacity, false, t);
      } catch (Exception ex) {
         DiagnosticLog.record("CLOUD_CARD " + ex);
         return null;
      }
   }

   private static void card(GuiGraphicsExtractor g, Minecraft mc, AlbumPalette palette, int width, int height, int radius, int opacity, boolean walksy) {
      if (width > 0 && height > 0) {
         int tw = Math.max(8, Math.min(1024, width + MARGIN));
         int th = Math.max(8, Math.min(512, height + MARGIN));
         String key = palette.toString() + ":" + width + ":" + height + ":" + opacity;
         CloudBackdrop.Layer a = walksy ? MINI_A : BIG_A;
         CloudBackdrop.Layer b = walksy ? MINI_B : BIG_B;
         a.ensure(mc, key, () -> cardBytes(palette, width, height, opacity, 0.0));
         b.ensure(mc, key, () -> cardBytes(palette, width, height, opacity, 7.0));
         boolean ra = a.ready(key);
         boolean rb = b.ready(key);
         if (!ra && !rb) {
            main.walksy.lib.core.render.GuiContext.graphics(g).fillRoundedGradient(0,0,width,height,palette.primary(),palette.primary(),palette.secondary(),palette.secondary(),radius);
         } else {
            float t = phase();
            float u1 = xOffset(t, MARGIN, 0);
            float v1 = yOffset(t, MARGIN, 0);
            float u2 = xOffset(t, MARGIN, 1);
            float v2 = yOffset(t, MARGIN, 1);
            if (ra && !WalksyUiBridge.blitRoundedScrollingCard(g, a.id, u1, v1, width, height, tw, th, radius, -1)) {
               blitCard(g, a.id, width, height, tw, th, u1, v1, -1);
            }

            if (rb && animate()) {
               int layerOpacity = Math.round((0.18F + 0.68F * (0.5F + 0.5F * (float)Math.sin(t * 0.45F))) * 255.0F);
               int tint = layerOpacity << 24 | 16777215;
               if (!WalksyUiBridge.blitRoundedScrollingCard(g, b.id, u2, v2, width, height, tw, th, radius, tint)) {
                  blitCard(g, b.id, width, height, tw, th, u2, v2, tint);
               }
            } else if (!ra && rb && !WalksyUiBridge.blitRoundedScrollingCard(g, b.id, u2, v2, width, height, tw, th, radius, -1)) {
               blitCard(g, b.id, width, height, tw, th, u2, v2, -1);
            }
         }
      }
   }

   private static void blitCard(GuiGraphicsExtractor g, Identifier id, int w, int h, int tw, int th, float u, float v, int tint) {
      g.blit(RenderPipelines.GUI_TEXTURED, id, 0, 0, Math.round(u), Math.round(v), w, h, w, h, tw, th, tint);
   }

   public static boolean drawPreview(PreviewCanvas canvas, Minecraft mc, AlbumPalette palette, float x, float y, float width, float height, float radius) {
      int w = Math.max(8, Math.min(1024, Math.round(width)));
      int h = Math.max(8, Math.min(512, Math.round(height)));
      int r = Math.max(0, Math.min(Math.round(radius), Math.min(w, h) / 2));
      String key = palette.toString() + ":" + w + ":" + h + ":" + r;
      PREVIEW_A.ensure(mc, key, () -> previewBytes(palette, w, h, r, 0.0));
      PREVIEW_B.ensure(mc, key, () -> previewBytes(palette, w, h, r, 5.7));
      boolean a = PREVIEW_A.ready(key);
      boolean b = PREVIEW_B.ready(key);
      if (!a && !b) {
         return false;
      }

      if (a) {
         canvas.blit(PREVIEW_A.id, x, y, width, height, 0.0F, 0.0F, 1.0F, 1.0F, -1);
      }

      if (b) {
         float t = phase();
         int opacity = a ? Math.round((0.10F + 0.80F * (0.5F + 0.5F * (float)Math.sin(t * 0.75F))) * 255.0F) : 255;
         canvas.blit(PREVIEW_B.id, x, y, width, height, 0.0F, 0.0F, 1.0F, 1.0F, opacity << 24 | 16777215);
      }

      return true;
   }

   private static byte[] previewBytes(AlbumPalette p, int w, int h, int radius, double time) {
      try {
         return CloudPaletteRaster.cardPng(p, w, h, radius, 255, false, time);
      } catch (Exception ex) {
         DiagnosticLog.record("PREVIEW_CLOUD " + ex);
         return null;
      }
   }

   public static void drawWalksyCard(GuiGraphicsExtractor g, Minecraft mc, AlbumPalette palette, int width, int height, int radius, int opacity) {
      card(g, mc, palette, width, height, radius, opacity, true);
   }

   public static void drawCard(GuiGraphicsExtractor g, Minecraft mc, AlbumPalette palette, int width, int height, int radius, int opacity, boolean compact) {
      card(g, mc, palette, width, height, radius, opacity, false);
   }

   public static void draw(GuiGraphicsExtractor graphics, Minecraft minecraft, AlbumPalette palette, int width, int height) {
      long now = System.nanoTime();
      String paletteKey = palette.toString();
      if (!paletteKey.equals(motionTargetKey)) {
         motionSource = interpolatedPalette(now);
         motionTarget = palette;
         motionTargetKey = paletteKey;
         motionPaletteNs = now;
         motionSubmitNs = 0L;
      }

      if (motionPending != null && motionPending.isDone()) {
         try {
            byte[] bytes = motionPending.join();
            if (bytes != null && motionPendingPalette.equals(motionTargetKey)) {
               int slot = motionFront < 0 ? 0 : 1 - motionFront;
               RuntimeTexture.register(minecraft, MOTION_IDS[slot], bytes);
               motionPrevious = motionFront;
               motionFront = slot;
               motionSwapNs = now;
            }
         } catch (Exception exception) {
            DiagnosticLog.record("MOTION_FRAME " + exception);
         }

         motionPending = null;
      }

      boolean flowing = animate();
      long frameInterval = flowing ? 85000000L : Long.MAX_VALUE;
      if (motionPending == null && (motionFront < 0 || now - motionSubmitNs >= frameInterval || motionSubmitNs == 0L)) {
         AlbumPalette framePalette = interpolatedPalette(now);
         double seconds = flowing ? now / 1.0E9 : 0.0;
         motionPendingPalette = motionTargetKey;
         motionSubmitNs = now;
         motionPending = CompletableFuture.supplyAsync(() -> backgroundBytes(framePalette, seconds), WORKER);
      }

      if (motionFront < 0) {
         graphics.fillGradient(0, 0, width, height, palette.primary(), palette.secondary());
      } else {
         graphics.enableScissor(0, 0, width, height);

         try {
            if (motionPrevious >= 0) {
               blitMotion(graphics, MOTION_IDS[motionPrevious], width, height, -1);
               float blend = Math.min(1.0F, Math.max(0.0F, (float)(now - motionSwapNs) / 9.0E7F));
               blend = blend * blend * (3.0F - 2.0F * blend);
               blitMotion(graphics, MOTION_IDS[motionFront], width, height, Math.round(blend * 255.0F) << 24 | 16777215);
            } else {
               blitMotion(graphics, MOTION_IDS[motionFront], width, height, -1);
            }
         } finally {
            graphics.disableScissor();
         }

         graphics.fillGradient(0, 0, width, height, 0x04000000, 0x20000000);
      }
   }

   private static AlbumPalette interpolatedPalette(long now) {
      if (motionTarget == null) {
         return AlbumPalette.DEMO;
      }

      if (motionSource == null) {
         return motionTarget;
      }

      float t = Math.min(1.0F, Math.max(0.0F, (float)(now - motionPaletteNs) / 5.0E8F));
      t = t * t * (3.0F - 2.0F * t);
      return new AlbumPalette(
         AlbumPalette.mix(motionSource.primary(), motionTarget.primary(), t),
         AlbumPalette.mix(motionSource.secondary(), motionTarget.secondary(), t),
         AlbumPalette.mix(motionSource.accent(), motionTarget.accent(), t),
         AlbumPalette.mix(motionSource.tertiary(), motionTarget.tertiary(), t),
         AlbumPalette.mix(motionSource.quaternary(), motionTarget.quaternary(), t)
      );
   }

   private static byte[] backgroundBytes(AlbumPalette palette, double time) {
      try {
         return CloudPaletteRaster.png(palette, time);
      } catch (Exception exception) {
         DiagnosticLog.record("MOTION_BACKGROUND " + exception);
         return null;
      }
   }

   private static void blitMotion(GuiGraphicsExtractor graphics, Identifier id, int width, int height, int color) {
      graphics.blit(RenderPipelines.GUI_TEXTURED, id, 0, 0, 0.0F, 0.0F, width, height, 768, 432, 768, 432, color);
   }

   private static final class Layer {
      final Identifier id;
      String key = "";
      String pendingKey = "";
      boolean available;
      CompletableFuture<byte[]> pending;

      Layer(String name) {
         this.id = Identifier.fromNamespaceAndPath("dualmusichud", name);
      }

      void ensure(Minecraft mc, String newKey, Supplier<byte[]> generator) {
         if (this.pending != null && this.pending.isDone()) {
            try {
               byte[] png = this.pending.join();
               if (png != null && this.pendingKey.equals(newKey)) {
                  RuntimeTexture.register(mc, this.id, png);
                  this.key = this.pendingKey;
                  this.available = true;
               }
            } catch (Exception ex) {
               DiagnosticLog.record("CLOUD_INIT " + ex);
            }

            this.pending = null;
         }

         if (this.pending == null && !newKey.equals(this.key)) {
            this.pendingKey = newKey;
            this.pending = CompletableFuture.supplyAsync(generator, CloudBackdrop.WORKER);
         }
      }

      boolean ready(String currentKey) {
         return this.available && this.key.equals(currentKey);
      }
   }
}
