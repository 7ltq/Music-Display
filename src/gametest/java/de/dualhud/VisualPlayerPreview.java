package de.dualhud;
public final class VisualPlayerPreview implements net.fabricmc.api.ClientModInitializer {
    private boolean opened;
    private long refreshed;
    @Override public void onInitializeClient() {
        if(!Boolean.getBoolean("dualmusichud.playerPreview"))return;
        net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents.END_CLIENT_TICK.register(mc->{
            if(opened && System.currentTimeMillis()-refreshed>500) {
                refreshed=System.currentTimeMillis();
                try {
                    var dir=java.nio.file.Path.of(System.getenv("APPDATA"),"DualMusicHUD");
                    java.nio.file.Files.writeString(dir.resolve("app-volume.json"),"{\"source\":\"Spotify.exe\",\"volume\":75}");
                    java.nio.file.Files.setLastModifiedTime(dir.resolve("media.json"),java.nio.file.attribute.FileTime.fromMillis(refreshed));
                } catch(Exception e){throw new RuntimeException(e);}
            }
            if(!opened && mc.gui.screen() instanceof net.minecraft.client.gui.screens.TitleScreen && mc.gui.overlay()==null) {
                opened=true;
                try {
                    var dir=java.nio.file.Path.of(System.getenv("APPDATA"),"DualMusicHUD");
                    java.nio.file.Files.createDirectories(dir);
                    java.nio.file.Files.writeString(dir.resolve("media.json"),"{\"provider\":\"Spotify\",\"title\":\"Preview song\",\"artist\":\"Test artist\",\"durationMs\":240000,\"positionMs\":60000,\"playing\":false}");
                    java.nio.file.Files.writeString(dir.resolve("app-volume.json"),"{\"source\":\"Spotify.exe\",\"volume\":75}");
                } catch(Exception e){throw new RuntimeException(e);}

                if(Boolean.getBoolean("dualmusichud.miniPreview")) {
                    DualMusicHud.config().miniGlass=true;
                    MusicGlass.mini=main.walksy.lib.api.config.value.LiquidGlass.FROSTED;
                    mc.gui.setScreen(new HudDragScreen(null));
                } else mc.gui.setScreen(new MediaControlScreen(null));
            }
        });
    }
}
