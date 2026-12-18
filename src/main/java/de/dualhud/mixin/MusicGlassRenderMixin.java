package de.dualhud.mixin;

import de.dualhud.MusicGlass;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.render.GuiRenderer;
import main.walksy.lib.core.mixin.core.render.msdf.GameRendererAccessor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(GuiRenderer.class)
public abstract class MusicGlassRenderMixin {
    @Inject(method="render",at=@At("HEAD"))
    private void musicdisplay$prepareHudGlass(CallbackInfo ci) {
        if((Object)this==((GameRendererAccessor)Minecraft.getInstance().gameRenderer).walksylib$guiRenderer())
            MusicGlass.prepareHudGlass();
    }
}
