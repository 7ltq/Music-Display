package de.dualhud;
public final class VisualPlayerPreview implements net.fabricmc.api.ClientModInitializer {
    private boolean opened;
    @Override public void onInitializeClient() {
        if(!Boolean.getBoolean("dualmusichud.playerPreview"))return;
        net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents.END_CLIENT_TICK.register(mc->{
            if(!opened && mc.gui.screen() instanceof net.minecraft.client.gui.screens.TitleScreen && mc.gui.overlay()==null) {
                opened=true;
                if(Boolean.getBoolean("dualmusichud.miniPreview")) {
                    DualMusicHud.config().miniGlass=true;
                    MusicGlass.mini=main.walksy.lib.api.config.value.LiquidGlass.FROSTED;
                    mc.gui.setScreen(new HudDragScreen(null));
                } else mc.gui.setScreen(new MediaControlScreen(null));
            }
        });
    }
}
