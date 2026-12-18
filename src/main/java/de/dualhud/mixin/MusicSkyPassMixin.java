package de.dualhud.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.framegraph.FrameGraphBuilder;
import com.mojang.blaze3d.framegraph.FramePass;
import com.mojang.blaze3d.framegraph.FrameGraphBuilder.Inspector;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.resource.GraphicsResourceAllocator;
import com.mojang.blaze3d.resource.ResourceHandle;
import de.dualhud.world.MusicWorldLyricsRenderer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.state.level.LevelRenderState;
import net.minecraft.client.renderer.LevelTargetBundle;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(LevelRenderer.class)
public abstract class MusicSkyPassMixin {
   @Shadow
   @Final
   private LevelTargetBundle targets;

   @Shadow @Final private LevelRenderState levelRenderState;

   @WrapOperation(
      method = "renderLevel",
      at = @At(
         value = "INVOKE",
         target = "Lcom/mojang/blaze3d/framegraph/FrameGraphBuilder;execute(Lcom/mojang/blaze3d/resource/GraphicsResourceAllocator;Lcom/mojang/blaze3d/framegraph/FrameGraphBuilder$Inspector;)V"
      )
   )
   private void musicdisplay$renderSurfaceLyrics(FrameGraphBuilder frame, GraphicsResourceAllocator allocator, Inspector inspector, Operation<Void> original) {
      if (MusicWorldLyricsRenderer.enabled()) {
         FramePass pass = frame.addPass("musicdisplay_surface_lyrics");
         this.targets.main = pass.readsAndWrites(this.targets.main);
         ResourceHandle<RenderTarget> main = this.targets.main;
         pass.executes(() -> MusicWorldLyricsRenderer.render(main.get(), this.levelRenderState.cameraRenderState));
      }

      original.call(frame, allocator, inspector);
   }
}
