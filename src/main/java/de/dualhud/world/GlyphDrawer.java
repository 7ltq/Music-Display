package de.dualhud.world;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.systems.RenderSystem.AutoStorageIndexBuffer;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.device.GpuDevice;
import com.mojang.renderpearl.api.pipeline.BlendFunction;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.CompareOp;
import com.mojang.renderpearl.api.pipeline.DepthStencilState;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.pipeline.RenderPipeline.Builder;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalDouble;
import java.util.Map.Entry;
import net.minecraft.client.gui.Font.DisplayMode;
import net.minecraft.client.renderer.pipeline.RenderPipelines;
import net.minecraft.client.renderer.BindGroupLayouts;
import net.minecraft.client.renderer.RenderPassLayouts;
import net.minecraft.client.gui.GuiPipeline;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import net.minecraft.client.renderer.StagedVertexBuffer.ExecuteInfo;
import net.minecraft.client.renderer.rendertype.PreparedRenderType;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.resources.Identifier;

final class GlyphDrawer {
   static final int SKY_SLOT = 0;
   static final int FRONT_SLOT = 1;
   private static final RenderPipeline SKY_TEXT = skyPipeline("sky_text", false, true);
   private static final RenderPipeline SKY_TEXT_GRAYSCALE = skyPipeline("sky_text_grayscale", true, true);
   private static final RenderPipeline OVERLAY_TEXT = skyPipeline("overlay_text", false, false);
   private static final RenderPipeline OVERLAY_TEXT_GRAYSCALE = skyPipeline("overlay_text_grayscale", true, false);
   private static final int FULL_BRIGHT = 15728880;
   private static final TintingVertexConsumer TINT = new TintingVertexConsumer();
   private static final GpuBuffer[] vertexBuffers = new GpuBuffer[2];
   private static final ByteBuffer[] uploads = new ByteBuffer[2];

   private GlyphDrawer() {
   }

   private static RenderPipeline skyPipeline(String name, boolean grayscale, boolean depthTest) {
      Builder builder = RenderPipeline.builder(RenderPipelines.GLOBALS_SNIPPET)
         .withBindGroupLayout(BindGroupLayouts.PROJECTION)
         .withBindGroupLayout(BindGroupLayouts.DYNAMIC_TRANSFORMS)
         .withBindGroupLayout(BindGroupLayouts.SAMPLER0)
         .withVertexShader("core/text")
         .withFragmentShader("core/text")
         .withPrimitiveTopology(PrimitiveTopology.QUADS)
         .withVertexBinding(0, DefaultVertexFormat.POSITION_TEX_COLOR)
         .withLocation(Identifier.fromNamespaceAndPath("musicdisplay", "pipeline/" + name))
         .withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT_PREMULTIPLIED_ALPHA))
         .withDepthStencilState(depthTest ? Optional.of(new DepthStencilState(CompareOp.GREATER_THAN_OR_EQUAL, false)) : Optional.empty());
      if (grayscale) {
         builder.withShaderDefine("IS_GRAYSCALE");
      }

      return builder.build();
   }

   static void draw(RenderTarget target, List<SkyGlyph> glyphs, int slot) {
      Map<GlyphDrawer.Group, List<SkyGlyph>> groups = new LinkedHashMap<>();

      for (SkyGlyph glyph : glyphs) {
         RenderType type = glyph.renderable().renderType(DisplayMode.SEE_THROUGH);
         groups.computeIfAbsent(new GlyphDrawer.Group(type, glyph.layer(), glyph.depthTested()), key -> new ArrayList<>()).add(glyph);
      }

      List<Entry<GlyphDrawer.Group, List<SkyGlyph>>> ordered = new ArrayList<>(groups.entrySet());
      ordered.sort(
         Comparator.<Entry<GlyphDrawer.Group, List<SkyGlyph>>>comparingInt(entry -> entry.getKey().depthTested() ? 0 : 1)
            .thenComparingInt(entry -> entry.getKey().layer())
      );
      List<GlyphDrawer.Draw> draws = new ArrayList<>(ordered.size());
      int size = 0;
      int maxIndexCount = 0;

      try (ByteBufferBuilder bytes = new ByteBufferBuilder(65536)) {
         List<MeshData> meshes = new ArrayList<>(ordered.size());
         List<Integer> offsets = new ArrayList<>(ordered.size());

         try {
            for (Entry<GlyphDrawer.Group, List<SkyGlyph>> group : ordered) {
               RenderType type = group.getKey().type();
               BufferBuilder builder = new BufferBuilder(bytes, PrimitiveTopology.QUADS, type.format());

               for (SkyGlyph glyph : group.getValue()) {
                  glyph.renderable().render(glyph.pose(), TINT.wrap(builder, glyph.argb(), glyph.argbBottom()), 15728880, false);
               }

               MeshData mesh = builder.build();
               if (mesh != null) {
                  meshes.add(mesh);
                  int vertexSize = type.format().getVertexSize();
                  size = (size + vertexSize - 1) / vertexSize * vertexSize;
                  offsets.add(size);
                  int indexCount = mesh.drawState().indexCount();
                  draws.add(new GlyphDrawer.Draw(skyRenderType(type, !group.getKey().depthTested(), group.getValue().getFirst().renderable().guiPipeline() == GuiPipeline.TEXT_GRAYSCALE), size / vertexSize, indexCount));
                  maxIndexCount = Math.max(maxIndexCount, indexCount);
                  size += mesh.vertexBuffer().remaining();
               }
            }

            if (draws.isEmpty()) {
               return;
            }

            ByteBuffer data = uploadBuffer(slot, size);

            for (int i = 0; i < meshes.size(); i++) {
               data.position(offsets.get(i));
               data.put(meshes.get(i).vertexBuffer());
            }

            data.position(0).limit(size);
            GpuDevice device = RenderSystem.getDevice();
            ensureVertexBuffer(device, slot, size);
            device.createCommandEncoder().writeToBuffer(vertexBuffers[slot].slice(0L, size), data);
         } finally {
            meshes.forEach(MeshData::close);
         }
      }

      AutoStorageIndexBuffer quadIndices = RenderSystem.getSequentialBuffer(PrimitiveTopology.QUADS);
      GpuBuffer indexBuffer = quadIndices.getBuffer(maxIndexCount);

      try (RenderPass pass = RenderSystem.getDevice()
            .createCommandEncoder()
            .createRenderPass(() -> "Lyrics in the sky", RenderPassLayouts.COLOR_DEPTH, target.getColorTextureView(), Optional.empty(), target.getDepthTextureView(), OptionalDouble.empty())) {
         for (GlyphDrawer.Draw draw : draws) {
            draw.renderType()
               .drawFromBuffer(
                  new ExecuteInfo(vertexBuffers[slot], indexBuffer, quadIndices.type(), draw.baseVertex(), 0, draw.indexCount(), PrimitiveTopology.QUADS), pass
               );
         }
      }
   }

   private static PreparedRenderType skyRenderType(RenderType type, boolean overlay, boolean grayscale) {
      PreparedRenderType prepared = type.prepare();
      RenderPipeline pipeline = overlay ? (grayscale ? OVERLAY_TEXT_GRAYSCALE : OVERLAY_TEXT) : (grayscale ? SKY_TEXT_GRAYSCALE : SKY_TEXT);
      return new PreparedRenderType(prepared.name(), stage -> pipeline, prepared.dynamicTransforms(), prepared.textures());
   }

   private static ByteBuffer uploadBuffer(int slot, int size) {
      if (uploads[slot] == null || uploads[slot].capacity() < size) {
         uploads[slot] = ByteBuffer.allocateDirect(Integer.highestOneBit(Math.max(1024, size - 1)) << 1).order(ByteOrder.nativeOrder());
      }

      uploads[slot].clear();
      return uploads[slot];
   }

   private static void ensureVertexBuffer(GpuDevice device, int slot, int size) {
      if (vertexBuffers[slot] == null || vertexBuffers[slot].size() < size) {
         if (vertexBuffers[slot] != null) {
            vertexBuffers[slot].close();
         }

         int capacity = Integer.highestOneBit(Math.max(1024, size - 1)) << 1;
         vertexBuffers[slot] = device.createBuffer(() -> "Lyrics in the sky vertices", GpuBuffer.USAGE_COPY_DST | GpuBuffer.USAGE_VERTEX, capacity);
      }
   }

   private record Draw(PreparedRenderType renderType, int baseVertex, int indexCount) {
   }

   private record Group(RenderType type, int layer, boolean depthTested) {
   }
}
