package de.dualhud;
import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;
final class RuntimeTexture {
 static void register(Minecraft client, Identifier id, byte[] bytes) {
  try { client.getTextureManager().register(id, new DynamicTexture(() -> "Music Display artwork", NativeImage.read(bytes))); }
  catch (java.io.IOException e) { throw new IllegalStateException("Could not decode artwork",e); }
 }
}

