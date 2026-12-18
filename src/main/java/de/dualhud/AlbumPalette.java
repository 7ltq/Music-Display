package de.dualhud;

import java.awt.Color;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.util.Arrays;
import javax.imageio.ImageIO;

public record AlbumPalette(int primary, int secondary, int accent, int tertiary, int quaternary) {
   public static final AlbumPalette DEMO = new AlbumPalette(-11394443, -3519064, -685355);
   public static final AlbumPalette SPOTIFY = new AlbumPalette(-15317713, -14452655, -14756000);
   public static final AlbumPalette APPLE = new AlbumPalette(-11328196, -6408101, -368519);

   public AlbumPalette(int primary, int secondary, int accent) {
      this(primary, secondary, accent, mix(primary, secondary, 0.54F), mix(secondary, accent, 0.38F));
   }

   static AlbumPalette forProvider(String provider) {
      return switch (provider) {
         case "Spotify" -> SPOTIFY;
         case "Apple Music" -> APPLE;
         case "SoundCloud" -> new AlbumPalette(0xFF713A23, 0xFFB66430, 0xFFFF8A36);
         default -> DEMO;
      };
   }

   public int gradient(float position) {
      float p = Math.max(0.0F, Math.min(1.0F, position)) * 4.0F;
      int segment = Math.min(3, (int)p);
      int[] stops = new int[]{this.primary, this.tertiary, this.secondary, this.quaternary, mix(-15790057, this.accent, 0.65F)};
      float t = p - segment;
      t = t * t * (3.0F - 2.0F * t);
      return mix(stops[segment], stops[segment + 1], t);
   }

   public static AlbumPalette fromImage(byte[] bytes, AlbumPalette fallback) {
      if (bytes != null && bytes.length != 0 && bytes.length <= 8000000) {
         try {
            BufferedImage img = ImageIO.read(new ByteArrayInputStream(bytes));
            if (img != null && img.getWidth() >= 1 && img.getHeight() >= 1 && (long)img.getWidth() * img.getHeight() <= 12000000L) {
               int[] weights = new int[32768];
               int[] reds = new int[32768];
               int[] greens = new int[32768];
               int[] blues = new int[32768];
               int stride = Math.max(1, (int)Math.sqrt((long)img.getWidth() * img.getHeight() / 7500.0));

               for (int y = 0; y < img.getHeight(); y += stride) {
                  for (int x = 0; x < img.getWidth(); x += stride) {
                     int rgb = img.getRGB(x, y);
                     if (rgb >>> 24 >= 160) {
                        int r = rgb >>> 16 & 0xFF;
                        int g = rgb >>> 8 & 0xFF;
                        int b = rgb & 0xFF;
                        int bin = r >>> 3 << 10 | g >>> 3 << 5 | b >>> 3;
                        int extra = 1;
                        if (x > img.getWidth() / 8 && x < img.getWidth() * 7 / 8 && y > img.getHeight() / 8 && y < img.getHeight() * 7 / 8) {
                           extra++;
                        }

                        weights[bin] += extra;
                        reds[bin] += r * extra;
                        greens[bin] += g * extra;
                        blues[bin] += b * extra;
                     }
                  }
               }

               int[] bins = new int[32768];
               int count = 0;

               for (int i = 0; i < 32768; i++) {
                  if (weights[i] > 0) {
                     bins[count++] = i;
                  }
               }

               if (count == 0) {
                  return fallback;
               }

               int[] seeds = new int[5];
               int dominant = bins[0];

               for (int k = 1; k < count; k++) {
                  if (weights[bins[k]] > weights[dominant]) {
                     dominant = bins[k];
                  }
               }

               seeds[0] = dominant;

               for (int k = 1; k < 5; k++) {
                  double best = -1.0;
                  int winner = dominant;

                  for (int n = 0; n < count; n++) {
                     int id = bins[n];
                     int c = binColor(id, reds, greens, blues, weights);
                     double distance = Double.MAX_VALUE;

                     for (int j = 0; j < k; j++) {
                        distance = Math.min(distance, colorDistance(c, binColor(seeds[j], reds, greens, blues, weights)));
                     }

                     double score = Math.sqrt(weights[id]) * distance;
                     if (score > best) {
                        best = score;
                        winner = id;
                     }
                  }

                  seeds[k] = winner;
               }

               double[] cr = new double[5];
               double[] cg = new double[5];
               double[] cb = new double[5];

               for (int i = 0; i < 5; i++) {
                  int color = binColor(seeds[i], reds, greens, blues, weights);
                  cr[i] = color >>> 16 & 0xFF;
                  cg[i] = color >>> 8 & 0xFF;
                  cb[i] = color & 0xFF;
               }

               double[] clusterWeight = new double[5];

               for (int iteration = 0; iteration < 7; iteration++) {
                  double[] sumR = new double[5];
                  double[] sumG = new double[5];
                  double[] sumB = new double[5];
                  Arrays.fill(clusterWeight, 0.0);

                  for (int n = 0; n < count; n++) {
                     int id = bins[n];
                     int weight = weights[id];
                     double r = (double)reds[id] / weight;
                     double g = (double)greens[id] / weight;
                     double b = (double)blues[id] / weight;
                     int bestIdx = 0;
                     double bestDist = Double.MAX_VALUE;

                     for (int k = 0; k < 5; k++) {
                        double dr = (r - cr[k]) * 0.55;
                        double dg = (g - cg[k]) * 0.75;
                        double db = (b - cb[k]) * 0.55;
                        double d = dr * dr + dg * dg + db * db;
                        if (d < bestDist) {
                           bestDist = d;
                           bestIdx = k;
                        }
                     }

                     clusterWeight[bestIdx] += weight;
                     sumR[bestIdx] += r * weight;
                     sumG[bestIdx] += g * weight;
                     sumB[bestIdx] += b * weight;
                  }

                  for (int k = 0; k < 5; k++) {
                     if (clusterWeight[k] > 0.0) {
                        cr[k] = sumR[k] / clusterWeight[k];
                        cg[k] = sumG[k] / clusterWeight[k];
                        cb[k] = sumB[k] / clusterWeight[k];
                     }
                  }
               }

               int[] candidates = new int[5];

               for (int k = 0; k < 5; k++) {
                  candidates[k] = argb(cr[k], cg[k], cb[k]);
               }

               double[] scores = new double[5];

               for (int k = 0; k < 5; k++) {
                  double saturation = saturation(candidates[k]);
                  double luminance = luminance(candidates[k]);
                  double visibility = Math.pow(Math.max(0.0, clusterWeight[k]), 0.7);
                  double colorBonus = 0.28 + 1.9 * Math.pow(saturation, 0.72);
                  double brightnessBonus = 0.4 + 0.6 * Math.min(1.0, Math.min(luminance / 0.18, (1.0 - luminance) / 0.15));
                  scores[k] = visibility * colorBonus * brightnessBonus;
               }

               int[] selected = new int[5];
               boolean[] used = new boolean[5];

               for (int i = 0; i < 5; i++) {
                  int best = -1;
                  double bestScore = -1.0;

                  for (int k = 0; k < 5; k++) {
                     if (!used[k] && !(clusterWeight[k] < 1.0)) {
                        double separation = 1.0;

                        for (int j = 0; j < i; j++) {
                           double distance = colorDistance(candidates[k], candidates[selected[j]]);
                           separation = Math.min(separation, 0.22 + 0.78 * Math.min(1.0, distance / 95.0));
                        }

                        double score = scores[k] * separation;
                        if (score > bestScore) {
                           bestScore = score;
                           best = k;
                        }
                     }
                  }

                  if (best < 0) {
                     best = i == 0 ? 0 : selected[i - 1];
                  }

                  selected[i] = best;
                  used[best] = true;
               }

               int[] raw = new int[5];

               for (int i = 0; i < 5; i++) {
                  raw[i] = candidates[selected[i]];
               }

               int primary = grade(raw[0], 1.22, 0.8);
               int secondary = grade(raw[1], 1.3, 0.92);
               int tertiary = grade(raw[2], 1.27, 0.86);
               int quaternary = grade(raw[3], 1.3, 0.89);
               int accent = grade(raw[4], 1.42, 1.02);
               if (colorDistance(primary, secondary) < 23.0) {
                  secondary = grade(raw[2], 1.3, 0.92);
               }

               if (colorDistance(primary, accent) < 23.0) {
                  accent = grade(raw[1], 1.42, 1.02);
               }

               return new AlbumPalette(primary, secondary, accent, tertiary, quaternary);
            } else {
               return fallback;
            }
         } catch (Exception ignored) {
            return fallback;
         }
      } else {
         return fallback;
      }
   }

   private static int argb(double r, double g, double b) {
      return 0xFF000000 | clamp(r) << 16 | clamp(g) << 8 | clamp(b);
   }

   private static int clamp(double v) {
      return Math.max(0, Math.min(255, (int)Math.round(v)));
   }

   private static double saturation(int c) {
      double r = (c >>> 16 & 0xFF) / 255.0;
      double g = (c >>> 8 & 0xFF) / 255.0;
      double b = (c & 0xFF) / 255.0;
      double max = Math.max(r, Math.max(g, b));
      double min = Math.min(r, Math.min(g, b));
      return max == 0.0 ? 0.0 : (max - min) / max;
   }

   private static double luminance(int c) {
      return (0.2126 * (c >>> 16 & 0xFF) + 0.7152 * (c >>> 8 & 0xFF) + 0.0722 * (c & 0xFF)) / 255.0;
   }

   private static int grade(int color, double saturationBoost, double brightnessBoost) {
      int red = color >>> 16 & 0xFF;
      int green = color >>> 8 & 0xFF;
      int blue = color & 0xFF;
      float[] hsb = Color.RGBtoHSB(red, green, blue, null);
      float saturation = (float)Math.min(1.0, hsb[1] * saturationBoost);
      float brightness = (float)Math.min(1.0, Math.max(0.27, Math.pow(hsb[2], 0.88) * brightnessBoost + 0.09));
      return 0xFF000000 | Color.HSBtoRGB(hsb[0], saturation, brightness) & 16777215;
   }

   private static int binColor(int bin, int[] rs, int[] gs, int[] bs, int[] weights) {
      int w = Math.max(1, weights[bin]);
      return 0xFF000000 | rs[bin] / w << 16 | gs[bin] / w << 8 | bs[bin] / w;
   }

   private static double colorDistance(int a, int b) {
      int dr = (a >>> 16 & 0xFF) - (b >>> 16 & 0xFF);
      int dg = (a >>> 8 & 0xFF) - (b >>> 8 & 0xFF);
      int db = (a & 0xFF) - (b & 0xFF);
      return Math.sqrt(0.3 * dr * dr + 0.59 * dg * dg + 0.11 * db * db);
   }

   public static int mix(int a, int b, float amount) {
      float t = Math.max(0.0F, Math.min(1.0F, amount));
      int r = Math.round((a >>> 16 & 0xFF) * (1.0F - t) + (b >>> 16 & 0xFF) * t);
      int g = Math.round((a >>> 8 & 0xFF) * (1.0F - t) + (b >>> 8 & 0xFF) * t);
      int bl = Math.round((a & 0xFF) * (1.0F - t) + (b & 0xFF) * t);
      return 0xFF000000 | r << 16 | g << 8 | bl;
   }

   public static int alpha(int color, int alpha) {
      return Math.max(0, Math.min(255, alpha)) << 24 | color & 16777215;
   }
}

