package de.dualhud;

import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.TextureContents;
import net.minecraft.client.renderer.texture.TextureProvider2d;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.ResourceManager;

import java.io.IOException;

/**
 * Minecraft 26.4 runtime texture provider. Keep the original encoded image
 * for resource reloads; each preparation owns a fresh native image.
 * Minecraft's provider owns and releases the resulting GPU resources.
 */
final class RuntimeTexture extends TextureProvider2d {
    private final byte[] imageBytes;

    private RuntimeTexture(byte[] imageBytes) {
        this.imageBytes = imageBytes.clone();
    }

    @Override
    public TextureContents prepareState(ResourceManager resources, Identifier id) throws IOException {
        return new TextureContents(NativeImage.read(imageBytes), null);
    }

    static void register(Minecraft client, Identifier id, byte[] imageBytes) {
        var manager = client.getTextureManager();
        manager.release(id);
        manager.registerProvider(id, new RuntimeTexture(imageBytes));
        manager.getTexture(id);
    }
}
