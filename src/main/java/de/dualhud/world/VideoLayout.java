package de.dualhud.world;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Random;
import java.util.Set;
import java.util.function.Predicate;

final class VideoLayout {
   private static final Set<String> CLITICS = Set.of(
      "i",
      "a",
      "an",
      "the",
      "my",
      "me",
      "to",
      "of",
      "in",
      "on",
      "at",
      "it",
      "is",
      "be",
      "and",
      "or",
      "so",
      "ich",
      "du",
      "er",
      "es",
      "wir",
      "ihr",
      "sie",
      "der",
      "die",
      "das",
      "den",
      "dem",
      "ein",
      "eine",
      "im",
      "am",
      "zu",
      "um",
      "und",
      "mit",
      "wie",
      "wo",
      "ja",
      "nur"
   );
   static final float SMALL = 0.74F;
   static final float NORMAL = 1.0F;
   static final float LARGE = 1.32F;
   static final float MAX_YAW_OFFSET = 42.0F;
   static final float MIN_DISTANCE = 4.6F;
   static final float MAX_DISTANCE = 9.0F;
   private static final float HIDDEN_PENALTY = 1000.0F;

   private VideoLayout() {
   }

   static List<VideoLayout.Group> groups(String[] words, long seed) {
      List<VideoLayout.Group> groups = new ArrayList<>();
      int i = 0;
      int index = 0;

      while (i < words.length) {
         int count = 1;
         if (i + 1 < words.length && isClitic(words[i]) && !endsPhrase(words[i])) {
            count = 2;
         }

         groups.add(new VideoLayout.Group(i, count, scale(words, i, count, seed, index++)));
         i += count;
      }

      return groups;
   }

   private static float scale(String[] words, int first, int count, long seed, int index) {
      int longest = 0;

      for (int w = first; w < first + count; w++) {
         longest = Math.max(longest, letters(words[w]));
      }

      float roll = Easing.hash(seed, 900 + index);
      if (longest >= 6) {
         return roll < 0.75F ? 1.32F : 1.0F;
      } else if (longest <= 3) {
         return roll < 0.7F ? 0.74F : 1.0F;
      } else {
         return roll < 0.2F ? 1.32F : (roll < 0.45F ? 0.74F : 1.0F);
      }
   }

   private static boolean isClitic(String word) {
      String bare = word.toLowerCase(Locale.ROOT).replaceAll("[^\\p{L}']", "");
      return CLITICS.contains(bare) || bare.length() == 1;
   }

   private static boolean endsPhrase(String word) {
      return word.endsWith(",") || word.endsWith(".") || word.endsWith("!") || word.endsWith("?");
   }

   static int letters(String word) {
      int count = 0;

      for (int i = 0; i < word.length(); i++) {
         if (Character.isLetterOrDigit(word.charAt(i))) {
            count++;
         }
      }

      return count;
   }

   static float gap(VideoLayout.Seen a, VideoLayout.Seen b) {
      float sideways = Math.abs(wrapDegrees(a.yaw() - b.yaw())) - a.halfWidth() - b.halfWidth();
      float upwards = Math.abs(a.elevation() - b.elevation()) - a.halfHeight() - b.halfHeight();
      return Math.max(sideways, upwards);
   }

   static VideoLayout.Spot nextSpot(Random random, List<VideoLayout.Seen> recent, float viewPitch, float widthBlocks, float heightBlocks) {
      return nextSpot(random, recent, viewPitch, widthBlocks, heightBlocks, spot -> false);
   }

   static VideoLayout.Spot nextSpot(
      Random random, List<VideoLayout.Seen> recent, float viewPitch, float widthBlocks, float heightBlocks, Predicate<VideoLayout.Spot> hidden
   ) {
      VideoLayout.Spot best = null;
      float bestScore = -Float.MAX_VALUE;
      float pitch = Math.max(-30.0F, Math.min(30.0F, viewPitch));

      for (int attempt = 0; attempt < 8; attempt++) {
         float yaw = (random.nextFloat() * 2.0F - 1.0F) * 42.0F;
         float distance = 4.6F + (float)Math.sqrt(random.nextFloat()) * 4.4F;
         float height = random.nextFloat() * 2.2F - 0.8F + distance * (float)Math.tan(Math.toRadians(pitch * 0.7F));
         VideoLayout.Seen candidate = seen(yaw, distance, height, widthBlocks, heightBlocks);
         float score = 30.0F;

         for (int i = 0; i < recent.size(); i++) {
            float weight = 1.0F + 0.3F * i / Math.max(1, recent.size() - 1);
            score = Math.min(score, gap(candidate, recent.get(i)) * weight);
         }

         score -= Math.abs(yaw) * 0.05F;
         if (score > bestScore && hidden.test(new VideoLayout.Spot(yaw, distance, height, 0.0F, 0.0F))) {
            score -= 1000.0F;
         }

         if (score > bestScore) {
            bestScore = score;
            float twist = (yaw < 0.0F ? 1.0F : -1.0F) * (8.0F + random.nextFloat() * 22.0F);
            float roll = (random.nextFloat() * 2.0F - 1.0F) * 7.0F;
            best = new VideoLayout.Spot(yaw, distance, height, twist, roll);
         }
      }

      return best;
   }

   static VideoLayout.Seen seen(float yaw, float distance, float height, float widthBlocks, float heightBlocks) {
      float elevation = (float)Math.toDegrees(Math.atan2(height, distance));
      float halfWidth = (float)Math.toDegrees(Math.atan2(widthBlocks / 2.0F, distance));
      float halfHeight = (float)Math.toDegrees(Math.atan2(heightBlocks / 2.0F, distance));
      return new VideoLayout.Seen(yaw, elevation, halfWidth, halfHeight);
   }

   private static float wrapDegrees(float degrees) {
      float wrapped = degrees % 360.0F;
      if (wrapped >= 180.0F) {
         wrapped -= 360.0F;
      }

      if (wrapped < -180.0F) {
         wrapped += 360.0F;
      }

      return wrapped;
   }

   static float elevation(VideoLayout.Spot spot) {
      return (float)Math.toDegrees(Math.atan2(spot.height(), spot.distance()));
   }

   record Group(int first, int count, float scale) {
   }

   record Seen(float yaw, float elevation, float halfWidth, float halfHeight) {
   }

   record Spot(float yawOffset, float distance, float height, float twist, float roll) {
   }
}

