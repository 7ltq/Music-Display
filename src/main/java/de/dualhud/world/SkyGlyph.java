package de.dualhud.world;

import net.minecraft.client.gui.font.TextRenderable;
import org.joml.Matrix4f;

public record SkyGlyph(TextRenderable renderable, Matrix4f pose, int argb, int argbBottom, int layer, boolean overlay, boolean occluded) {
   public static final int LAYER_GLOW = 0;
   public static final int LAYER_BLUR = 1;
   public static final int LAYER_TEXT = 2;

   public SkyGlyph(TextRenderable renderable, Matrix4f pose, int argb, int argbBottom, int layer, boolean overlay) {
      this(renderable, pose, argb, argbBottom, layer, overlay, false);
   }

   public SkyGlyph(TextRenderable renderable, Matrix4f pose, int argb, int layer, boolean overlay) {
      this(renderable, pose, argb, argb, layer, overlay, false);
   }

   public boolean depthTested() {
      return !this.overlay || this.occluded;
   }
}

