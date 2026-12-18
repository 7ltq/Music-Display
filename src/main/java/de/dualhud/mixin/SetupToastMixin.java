package de.dualhud.mixin;

import de.dualhud.FirstRunGuide;
import main.walksy.lib.core.toast.WLToast;
import main.walksy.lib.core.toast.ToastCorner;
import main.walksy.lib.core.render.WLGraphics2D;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Retain the native notification renderer, appearance and layout. */
@Mixin(targets = "main.walksy.lib.core.toast.ToastCard", remap = false)
abstract class SetupToastMixin {
    @Shadow(remap = false) private WLToast spec;

    @ModifyVariable(method = "extract", at = @At("HEAD"), argsOnly = true, remap = false)
    private ToastCorner musicdisplay$setupCorner(ToastCorner corner) {
        return FirstRunGuide.isSetupNotice(spec) ? ToastCorner.TOP_RIGHT : corner;
    }

    @Inject(method = "extractBody", at = @At("HEAD"), remap = false)
    private void musicdisplay$recordBounds(WLGraphics2D graphics, float x, float y, float width,
                                          float height, float scale, float alpha, CallbackInfo info) {
        if (FirstRunGuide.isSetupNotice(spec)) FirstRunGuide.noticeBounds(x, y, width, height, alpha);
    }
}

