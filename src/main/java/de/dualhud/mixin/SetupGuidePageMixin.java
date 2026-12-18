package de.dualhud.mixin;

import de.dualhud.FirstRunGuide;
import main.walksy.lib.api.config.option.Option;
import main.walksy.lib.core.gui.widget.options.OptionPageWidget;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = OptionPageWidget.class, remap = false)
abstract class SetupGuidePageMixin {
    @Shadow(remap = false) @Final private Option<String> option;

    @Inject(method = "step", at = @At("HEAD"), cancellable = true, remap = false)
    private void musicdisplay$finishAtEnd(int delta, CallbackInfo info) {
        if (FirstRunGuide.handleGuidePageStep(option, delta)) info.cancel();
    }
}

