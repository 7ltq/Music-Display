package de.dualhud.world;

final class Easing {
   private Easing() {
   }

   static float clamp01(float x) {
      return x < 0.0F ? 0.0F : (x > 1.0F ? 1.0F : x);
   }

   static float outCubic(float t) {
      float inv = 1.0F - clamp01(t);
      return 1.0F - inv * inv * inv;
   }

   static float outQuint(float t) {
      float inv = 1.0F - clamp01(t);
      return 1.0F - inv * inv * inv * inv * inv;
   }

   static float inCubic(float t) {
      float c = clamp01(t);
      return c * c * c;
   }

   static float inOutSine(float t) {
      return (float)(-(Math.cos(Math.PI * clamp01(t)) - 1.0) / 2.0);
   }

   static float outBack(float t) {
      float c = clamp01(t) - 1.0F;
      float c1 = 1.70158F;
      float c3 = c1 + 1.0F;
      return 1.0F + c3 * c * c * c + c1 * c * c;
   }

   static float outBounce(float t) {
      float x = clamp01(t);
      float n1 = 7.5625F;
      float d1 = 2.75F;
      if (x < 1.0F / d1) {
         return n1 * x * x;
      } else if (x < 2.0F / d1) {
         x -= 1.5F / d1;
         return n1 * x * x + 0.75F;
      } else if (x < 2.5F / d1) {
         x -= 2.25F / d1;
         return n1 * x * x + 0.9375F;
      } else {
         x -= 2.625F / d1;
         return n1 * x * x + 0.984375F;
      }
   }

   static float smoothstep(float edge0, float edge1, float x) {
      float t = clamp01((x - edge0) / (edge1 - edge0));
      return t * t * (3.0F - 2.0F * t);
   }

   static float hash(long seed, int index) {
      long h = seed * -7046029254386353131L + index * -4417276706812531889L;
      h ^= h >>> 31;
      h *= -4658895280553007687L;
      h ^= h >>> 29;
      return (float)(h >>> 40) / 1.6777216E7F;
   }
}

