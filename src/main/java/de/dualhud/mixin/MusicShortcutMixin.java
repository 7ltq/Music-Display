package de.dualhud.mixin;

import com.mojang.blaze3d.platform.InputConstants;
import de.dualhud.DualMusicHud;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Minecraft.class)
abstract class MusicShortcutMixin {
    // Minecraft consumes O globally before Fabric key mappings receive the press.
    // Yield to the mapped music shortcut only in gameplay. Ctrl+O still opens Friends.
    @Inject(method = "handleGlobalKeyPress", cancellable = true, at = @At(
        value = "INVOKE", target = "Lnet/minecraft/client/Minecraft;toggleFriendsScreen()Z"))
    private void musicdisplay$allowShortcut(InputConstants.Key key, boolean controlDown,
                                             CallbackInfoReturnable<Boolean> result) {
        Minecraft client = (Minecraft) (Object) this;
        if (!controlDown && client.player != null && client.gui.screen() == null
                && client.gui.overlay() == null && DualMusicHud.matchesShortcut(key)) {
            result.setReturnValue(false);
        }
    }
}
