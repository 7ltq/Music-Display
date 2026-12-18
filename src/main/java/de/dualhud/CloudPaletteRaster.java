package de.dualhud;

import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import javax.imageio.ImageIO;

public final class CloudPaletteRaster {
   public static final int WIDTH = 768;
   public static final int HEIGHT = 432;
   private static final int BASE_WIDTH = 256;
   private static final int BASE_HEIGHT = 144;

   private CloudPaletteRaster() {
   }

   public static byte[] png(AlbumPalette palette) throws IOException {
      return png(palette, 0.0);
   }

   public static byte[] png(AlbumPalette palette, double time) throws IOException {
      BufferedImage image = generate(palette, time);
      ByteArrayOutputStream stream = new ByteArrayOutputStream();
      if (!ImageIO.write(image, "png", stream)) {
         throw new IOException("PNG encoder unavailable");
      } else {
         return stream.toByteArray();
      }
   }

   public static BufferedImage generate(AlbumPalette p) {
      return generate(p, 0.0);
   }

   public static BufferedImage generate(AlbumPalette p, double time) {
      BufferedImage image = new BufferedImage(256, 144, 2);
      int[] tones = new int[]{p.primary(), p.secondary(), p.tertiary(), p.quaternary(), p.accent()};
      double[] centerX = new double[]{-0.08, 0.34, 0.89, 0.18, 0.98};
      double[] centerY = new double[]{0.24, 0.74, 0.2, 0.96, 0.66};
      double[] radiusX = new double[]{0.4, 0.5, 0.45, 0.46, 0.45};
      double[] radiusY = new double[]{0.49, 0.51, 0.49, 0.43, 0.49};
      double[] strength = new double[]{1.5, 1.88, 1.55, 1.35, 1.25};
      double motion = time * 0.18;
      double[] movingX = new double[5];
      double[] movingY = new double[5];

      for (int i = 0; i < 5; i++) {
         movingX[i] = centerX[i] + 0.29 * Math.sin(motion * 2.1 + i * 1.47) + 0.09 * Math.cos(motion * 1.3 + i * 2.33);
         movingY[i] = centerY[i] + 0.30 * Math.cos(motion * 1.8 + i * 0.96) + 0.08 * Math.sin(motion * 2.4 + i * 1.21);
      }

      for (int y = 0; y < 144; y++) {
         double v = y / 143.0;

         for (int x = 0; x < 256; x++) {
            double u = x / 255.0;
            double foldX = 0.095 * Math.sin(v * 7.4 + motion * 3.3)
               + 0.056 * Math.sin((u + v) * 10.3 - motion * 2.2)
               + 0.023 * Math.cos((v - u) * 18.1 + motion * 3.6);
            double foldY = 0.09 * Math.cos(u * 6.8 - motion * 3.0)
               + 0.047 * Math.sin((u - v) * 11.7 + motion * 2.5)
               + 0.024 * Math.sin((u + v) * 17.2 - motion * 3.1);
            double wu = u + foldX;
            double wv = v + foldY;
            double red = 2.0;
            double green = 2.4;
            double blue = 4.0;
            double total = 0.07;

            for (int i = 0; i < 5; i++) {
               double dx = (wu - movingX[i]) / radiusX[i];
               double dy = (wv - movingY[i]) / radiusY[i];
               double wave = 1.0 + 0.13 * Math.sin(motion * 3.4 + i * 1.2 + dx * 1.4 - dy * 1.6);
               double weight = strength[i] * wave * Math.exp(-2.05 * (dx * dx + dy * dy));
               red += (tones[i] >>> 16 & 0xFF) * weight;
               green += (tones[i] >>> 8 & 0xFF) * weight;
               blue += (tones[i] & 0xFF) * weight;
               total += weight;
            }

            double shine = 0.045 * Math.sin(15.0 * wu + 10.0 * wv + motion * 4.0) + 0.035 * Math.cos(18.0 * wv - 7.0 * wu - motion * 3.7);
            double ex = Math.abs(u - 0.5) * 2.0;
            double ey = Math.abs(v - 0.5) * 2.0;
            double vignette = 1.0 - 0.25 * Math.min(1.0, (ex * ex + ey * ey) * 0.55);
            int r = clamp((int)Math.round(red / total * (vignette + shine) * 1.26));
            int g = clamp((int)Math.round(green / total * (vignette + shine) * 1.26));
            int b = clamp((int)Math.round(blue / total * (vignette + shine) * 1.26));
            image.setRGB(x, y, 0xFF000000 | r << 16 | g << 8 | b);
         }
      }

      BufferedImage smooth = new BufferedImage(768, 432, 2);
      Graphics2D graphics = smooth.createGraphics();

      try {
         graphics.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
         graphics.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
         graphics.drawImage(image, 0, 0, 768, 432, null);
      } finally {
         graphics.dispose();
      }

      return smooth;
   }

   public static byte[] cardPng(AlbumPalette palette, int width, int height, int radius, int opacity, boolean compact) throws IOException {
      return cardPng(palette, width, height, radius, opacity, compact, 0.0);
   }

   public static byte[] cardPng(AlbumPalette palette, int width, int height, int radius, int opacity, boolean compact, double time) throws IOException {
      int w = Math.max(8, Math.min(1024, width));
      int h = Math.max(8, Math.min(512, height));
      int rad = Math.max(0, Math.min(radius, Math.min(w, h) / 2));
      BufferedImage cloud = generate(palette, time);
      BufferedImage card = new BufferedImage(w, h, 2);

      for (int y = 0; y < h; y++) {
         for (int x = 0; x < w; x++) {
            double fx = x * 767.0 / Math.max(1, w - 1);
            double fy = y * 431.0 / Math.max(1, h - 1);
            int x0 = (int)fx;
            int y0 = (int)fy;
            int x1 = Math.min(767, x0 + 1);
            int y1 = Math.min(431, y0 + 1);
            double u = fx - x0;
            double v = fy - y0;
            int a = cloud.getRGB(x0, y0);
            int b = cloud.getRGB(x1, y0);
            int c = cloud.getRGB(x0, y1);
            int d = cloud.getRGB(x1, y1);
            int rgb = -16777216;

            for (int shift : new int[]{0, 8, 16}) {
               double lo = (a >>> shift & 0xFF) * (1.0 - u) + (b >>> shift & 0xFF) * u;
               double hi = (c >>> shift & 0xFF) * (1.0 - u) + (d >>> shift & 0xFF) * u;
               int channel = clamp((int)Math.round(lo * (1.0 - v) + hi * v));
               if (compact) {
                  channel = clamp((int)Math.round(channel * 0.78 + 2.2));
               }

               rgb |= channel << shift;
            }

            double coverage = 1.0;
            if (rad > 0 && (x < rad || x >= w - rad) && (y < rad || y >= h - rad)) {
               int inside = 0;

               for (int sy = 0; sy < 4; sy++) {
                  for (int sx = 0; sx < 4; sx++) {
                     double px = x + (sx + 0.5) / 4.0;
                     double py = y + (sy + 0.5) / 4.0;
                     double cx = Math.max(rad, Math.min(w - rad, px));
                     double cy = Math.max(rad, Math.min(h - rad, py));
                     double dx = px - cx;
                     double dy = py - cy;
                     if (dx * dx + dy * dy <= (double)rad * rad) {
                        inside++;
                     }
                  }
               }

               coverage = inside / 16.0;
            }

            int finalAlpha = clamp((int)Math.round(opacity * coverage));
            card.setRGB(x, y, finalAlpha == 0 ? 0 : finalAlpha << 24 | rgb & 16777215);
         }
      }

      ByteArrayOutputStream bytes = new ByteArrayOutputStream();
      if (!ImageIO.write(card, "png", bytes)) {
         throw new IOException("PNG encoder unavailable");
      } else {
         return bytes.toByteArray();
      }
   }

   private static int clamp(int value) {
      return Math.min(255, Math.max(0, value));
   }
}

