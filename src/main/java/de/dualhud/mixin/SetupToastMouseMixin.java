package de.dualhud.mixin;

import de.dualhud.FirstRunGuide;
import net.minecraft.client.Minecraft;
import net.minecraft.client.MouseHandler;
import net.minecraft.client.input.MouseButtonInfo;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(MouseHandler.class)
abstract class SetupToastMouseMixin {
    @Inject(method = "onButton", at = @At("HEAD"), cancellable = true)
    private void musicdisplay$openGuide(long window, MouseButtonInfo button, int action, CallbackInfo info) {
        var client = Minecraft.getInstance();
        if (window == client.getWindow().handle() && FirstRunGuide.handleNoticeButton(button, action,
                client.mouseHandler.getScaledXPos(client.getWindow()), client.mouseHandler.getScaledYPos(client.getWindow()))) {
            info.cancel();
        }
    }
}

