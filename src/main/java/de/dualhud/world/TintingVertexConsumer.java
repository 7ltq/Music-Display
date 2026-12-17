package de.dualhud.world;

import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.util.ARGB;

public final class TintingVertexConsumer implements VertexConsumer {
   private VertexConsumer delegate;
   private int top = -1;
   private int bottom = -1;
   private int vertex;

   public TintingVertexConsumer wrap(VertexConsumer delegate, int argb) {
      return this.wrap(delegate, argb, argb);
   }

   public TintingVertexConsumer wrap(VertexConsumer delegate, int argbTop, int argbBottom) {
      this.delegate = delegate;
      this.top = argbTop;
      this.bottom = argbBottom;
      this.vertex = 0;
      return this;
   }

   @Override
   public VertexConsumer addVertex(float x, float y, float z) {
      this.delegate.addVertex(x, y, z);
      this.vertex++;
      return this;
   }

   @Override
   public VertexConsumer setColor(int r, int g, int b, int a) {
      int corner = this.vertex - 1 & 3;
      int tint = corner != 1 && corner != 2 ? this.top : this.bottom;
      float outAlpha = a / 255.0F * ARGB.alpha(tint) / 255.0F;
      this.delegate
         .setColor(
            channel(r * ARGB.red(tint) / 255.0F * outAlpha),
            channel(g * ARGB.green(tint) / 255.0F * outAlpha),
            channel(b * ARGB.blue(tint) / 255.0F * outAlpha),
            channel(255.0F * outAlpha)
         );
      return this;
   }

   @Override
   public VertexConsumer setColor(int color) {
      return this.setColor(ARGB.red(color), ARGB.green(color), ARGB.blue(color), ARGB.alpha(color));
   }

   @Override
   public VertexConsumer setUv(float u, float v) {
      this.delegate.setUv(u, v);
      return this;
   }

   @Override
   public VertexConsumer setUv1(int u, int v) {
      this.delegate.setUv1(u, v);
      return this;
   }

   @Override
   public VertexConsumer setUv2(int u, int v) {
      this.delegate.setUv2(u, v);
      return this;
   }

   @Override
   public VertexConsumer setUv3(float u, float v) {
      return this;
   }

   @Override
   public VertexConsumer setNormal(float x, float y, float z) {
      this.delegate.setNormal(x, y, z);
      return this;
   }

   @Override
   public VertexConsumer setLineWidth(float width) {
      this.delegate.setLineWidth(width);
      return this;
   }

   private static int channel(float value) {
      return Math.max(0, Math.min(255, Math.round(value)));
   }
}
