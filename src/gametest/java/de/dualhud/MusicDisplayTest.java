package de.dualhud;

import com.mojang.blaze3d.platform.InputConstants;
import de.dualhud.world.MusicWorldLyricsRenderer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.MouseButtonInfo;

public final class MusicDisplayTest implements FabricClientGameTest {
    private static final Path ROOT = Path.of(System.getenv("APPDATA"));
    private static final Path DIR = ROOT.resolve("DualMusicHUD");

    private static void check(boolean ok, String message) {
        if (!ok) throw new AssertionError(message);
    }

    private static void setLyrics(String field, Object value) throws Exception {
        var f = LyricsService.class.getDeclaredField(field);
        f.setAccessible(true);
        f.set(null, value);
    }

    private static void fixture(String mode) throws Exception {
        var config = DualMusicHud.config();
        config.inWorldLyrics = true;
        config.worldLyricsMode = mode;
        setLyrics("current", "OrbitStudio120000");
        setLyrics("requested", "OrbitStudio120000");
        setLyrics("retryAfterMs", Long.MAX_VALUE);
        List<LyricsService.Line> lyrics = new ArrayList<>();
        for (long i = 0; i < 120000; i += 2400) {
            lyrics.add(new LyricsService.Line(i, "Hello мир music display", List.of(i, i+600, i+1200, i+1800)));
        }
        setLyrics("lines", lyrics);
        setLyrics("plainLines", List.of());
        Files.writeString(DIR.resolve("media.json"),
            "{\"provider\":\"Spotify\",\"title\":\"Orbit\",\"artist\":\"Studio\",\"durationMs\":120000,\"positionMs\":0,\"playing\":true}");
    }

    // At the default 854x480 test resolution, the album cover is 90 GUI units wide.
    private static void verifyCommands(String seek) throws Exception {
        try (var files = Files.list(DIR.resolve("commands"))) {
            List<String> commands = new ArrayList<>();
            for (var f : files.toList()) {
                commands.add(Files.readString(f));
                Files.delete(f);
            }
            check(commands.size() == 4 && commands.containsAll(List.of("previous","toggle","next",seek)),
                "Unexpected player commands " + commands);
        }
    }

    @Override public void runTest(ClientGameTestContext c) {
        try {
            exercise(c);
        } catch (Exception ex) {
            throw new AssertionError(ex);
        }
    }

    private void exercise(ClientGameTestContext c) throws Exception {
        check(ROOT.endsWith("isolated-media") && Boolean.getBoolean("dualmusichud.snapshot"), "Isolation required");
        c.runOnClient(mc -> {
            Files.createDirectories(DIR);
            if (Boolean.getBoolean("dualmusichud.live")) {
                var media = DIR.resolve("media.json");
                check(Files.isRegularFile(media) && System.currentTimeMillis() - Files.getLastModifiedTime(media).toMillis() < 60000, "Windows snapshot missing");
                Files.setLastModifiedTime(media, java.nio.file.attribute.FileTime.fromMillis(System.currentTimeMillis()));
                var track = MediaBridge.get(DualMusicHud.config());
                check(track != null && track.provider().equals("Spotify") && !track.title().isBlank()
                    && !track.artist().isBlank() && track.durationMs() > 0, "Spotify metadata");
                check(ArtworkTexture.available(mc), "Spotify cover");
                System.out.println("MUSIC_QA Spotify metadata and cover OK, playing=" + track.playing());
            }
        });
        if (Boolean.getBoolean("dualmusichud.live")) {
            c.setScreen(() -> new MediaControlScreen(null));
            c.waitTicks(45);
            c.runOnClient(mc -> {
                System.out.println("MUSIC_QA live lyrics timed=" + LyricsService.hasSyncedLyrics()
                    + " plain=" + LyricsService.hasPlainLyrics());
                mc.gui.screen().onClose();
            });
        }
        WordTimingTest.run(c);
        GuideTest.run(c);
        c.runOnClient(mc -> fixture("AROUND_YOU"));
        WordTimingTest.layoutRegression(c);
        PlayerFeaturesTest.run(c);
        c.runOnClient(mc -> fixture("AROUND_YOU"));
        c.runOnClient(mc -> {
            setLyrics("lines", List.of(new LyricsService.Line(30000, "Vocals return", List.of())));
            var track = new MediaBridge.Track("Spotify", "Orbit", "Studio", "", 0, 120000, true);
            check(InterludeDots.visible(track, 0), "Intro dots missing");
            check(InterludeDots.visible(track, 29999), "Dots disappear before vocals");
            check(!InterludeDots.visible(track, 30000), "Dots overlap vocals");
            check(!InterludeDots.visible(new MediaBridge.Track("Spotify", "Orbit", "Studio", "", 0, 120000, false), 0), "Paused dots");
            long[] interval = InterludeDots.interval(15000, 120000);
            check(interval[0] == 0 && interval[1] == 30000, "Intro interval");
            for (int i = 0; i < 3; i++) {
                float previous = 1;
                for (int ms = 0; ms <= 30000; ms += 100) {
                    float progress = InterludeDots.progress(ms, 0, 30000);
                    float size = InterludeDots.size(i, progress);
                    check(size >= 1 && size <= 1.41f, "Dot growth outside bounds");
                    previous = size;
                }
                check(InterludeDots.brightness(i, (i + 1) / 3f) > .99, "Dot never lights");
                check(InterludeDots.size(i, 1) > 1.34, "Dot never grows");
            }
            check(InterludeDots.brightness(2, .5f) == 0, "Last dot starts too early");
            check(InterludeDots.brightness(0, .9f) == 1, "First dot repeats");
            check(InterludeDots.progress(5000, 0, 30000) < InterludeDots.progress(15000, 0, 30000), "Seek timing");
            var a = CloudPaletteRaster.generate(AlbumPalette.SPOTIFY, 0);
            var b = CloudPaletteRaster.generate(AlbumPalette.SPOTIFY, 2);
            double change = 0;
            for (int y=0;y<a.getHeight();y+=4) for(int x=0;x<a.getWidth();x+=4) {
                int ca=a.getRGB(x,y), cb=b.getRGB(x,y);
                for(int shift:new int[]{0,8,16}) change+=Math.abs((ca>>>shift&255)-(cb>>>shift&255));
            }
            check(change/(192*108*3) > 5, "Background movement too subtle");
            System.out.println("MUSIC_QA instrumental transitions, single countdown and gradient motion OK");
        });
        c.setScreen(() -> new MediaControlScreen(null));
        for (int step = 0; step < 3; step++) {
            final int point = step * 9000 + 5000;
            c.runOnClient(mc -> {
                var f = MediaBridge.class.getDeclaredField("lastRead");
                f.setAccessible(true);
                f.setLong(null, 0);
                var id = MediaBridge.class.getDeclaredField("lastIdentity");
                id.setAccessible(true);
                id.set(null, "");
                Files.writeString(DIR.resolve("media.json"),
                    "{\"provider\":\"Spotify\",\"title\":\"Orbit\",\"artist\":\"Studio\",\"durationMs\":120000,\"positionMs\":" + point + ",\"playing\":true}");
            });
            c.waitTicks(3);
            c.takeScreenshot("countdown-" + step);
        }
        c.setScreen(() -> WalksyNativeSettings.create(null));
        c.waitTicks(15);
        c.takeScreenshot("instrumental-preview");
        c.setScreen(() -> new HudDragScreen(null));
        c.waitTicks(4);
        c.takeScreenshot("instrumental-mini");
        c.runOnClient(mc -> fixture("AROUND_YOU"));
        c.waitTicks(5);
        c.setScreen(() -> WalksyNativeSettings.create(null));
        c.waitTicks(20);
        c.runOnClient(mc -> check(mc.gui.screen().getClass().getName().endsWith("WalksyLibPanelScreen"), "Native Walksy settings"));
        c.takeScreenshot("walksy");
        c.setScreen(() -> new HudDragScreen(null));
        c.waitTicks(8);
        c.takeScreenshot("edit");
        int oldX = c.computeOnClient(mc -> DualMusicHud.hudBounds(mc.gui.screen().width, mc.gui.screen().height)[0]);
        c.getInput().pressKey(InputConstants.KEY_LEFT);
        c.waitTicks(2);
        c.runOnClient(mc -> {
            mc.gui.screen().onClose();
            var cfg = DualMusicHud.config();
            var reloaded = new HudConfig(FabricLoader.getInstance().getConfigDir().resolve("dual-music-hud.properties"));
            check(cfg.x == oldX - 1 && reloaded.x == cfg.x && reloaded.y == cfg.y && "FREE".equals(reloaded.anchor), "HUD persistence");
        });
        c.setScreen(() -> new MediaControlScreen(null));
        c.waitTicks(16);
        c.takeScreenshot("expanded");
        c.runOnClient(mc -> {
            var player = (MediaControlScreen) mc.gui.screen();
            Files.writeString(DIR.resolve("bridge-queue-heartbeat.txt"), "test");
            var left = new MouseButtonInfo(InputConstants.MOUSE_BUTTON_LEFT, 0);
            var am=MediaControlScreen.class.getDeclaredMethod("artSize");am.setAccessible(true);
            var ym=MediaControlScreen.class.getDeclaredMethod("buttonY");ym.setAccessible(true);
            int art=(Integer)am.invoke(player),by=(Integer)ym.invoke(player),bw=Math.max(36,(art-12)/3);
            for (int i=0;i<3;i++) {
                int x=22+i*(bw+6)+bw/2;
                var press=new MouseButtonEvent(x,by+10,left);
                check(player.mouseClicked(press,false),"Expanded press");
                if(i==0)try(var commands=Files.list(DIR.resolve("commands"))){check(commands.findAny().isEmpty(),"No command before release");}
                check(player.mouseReleased(press),"Expanded release");
            }
            var seek = new MouseButtonEvent(22+art/2, by-34, left);
            check(player.mouseClicked(seek, false) && player.mouseReleased(seek), "Expanded seek");
            verifyCommands("seek:60000");
            check(WalksyUiBridge.width("Music", 12, false) > 0, "Walksy fonts");
            setLyrics("lines", List.of());
            setLyrics("plainLines", List.of("Hello world", "Привет мир", "Text without timestamps"));
            check(LyricsService.hasPlainLyrics(), "Plain fallback");
        });
        c.waitTicks(8);
        c.takeScreenshot("plain");
        c.runOnClient(mc -> mc.gui.screen().onClose());
        try (var world = c.worldBuilder().create()) {
            c.runOnClient(mc -> {
                DualMusicHud.config().scale = 0.6F;
                DualMusicHud.config().anchor = "BOTTOM_RIGHT";
            });
            c.getInput().lookAt(0, -10);
            for (var mode : List.of("AROUND_YOU", "SKY")) {
                c.runOnClient(mc -> fixture(mode));
                c.waitTicks(14);
                c.runOnClient(mc -> {
                    check(MusicWorldLyricsRenderer.enabled(), "World renderer disabled");
                    var f = MusicWorldLyricsRenderer.class.getDeclaredField("FRAME_GLYPHS");
                    f.setAccessible(true);
                    check(!((List<?>) f.get(null)).isEmpty(), mode + " missing glyphs");
                });
                c.takeScreenshot(mode);
                System.out.println("MUSIC_QA " + mode + " glyphs OK");
            }
            c.getInput().pressKey(InputConstants.KEY_I);
            c.waitForScreen(MediaControlScreen.class);
            c.runOnClient(mc -> mc.gui.screen().onClose());
            c.waitTicks(3);
            c.getInput().pressKey(InputConstants.KEY_O);
            c.waitTicks(6);
            c.runOnClient(mc -> {
                check(mc.gui.screen().getClass().getName().endsWith("WalksyLibPanelScreen"), "Settings shortcut " + mc.gui.screen());
                mc.gui.screen().onClose();
            });
            c.waitTicks(6);
            c.runOnClient(mc -> {
                var cfg = DualMusicHud.config();
                fixture("SKY");
                cfg.anchor = "FREE";
                cfg.x = cfg.y = 12;
                cfg.scale = 1;
                Files.writeString(DIR.resolve("bridge-queue-heartbeat.txt"), "test");
                for (int x : new int[]{154,186,218}) {
                    check(DualMusicHud.handleChatMouseClick(12+x,100,InputConstants.MOUSE_BUTTON_LEFT,800,600),"Mini player press");
                    check(DualMusicHud.handleChatMouseRelease(12+x,100,800,600),"Mini player release");
                }
                check(DualMusicHud.handleChatMouseClick(119,82,InputConstants.MOUSE_BUTTON_LEFT,800,600), "Seek start");
                check(DualMusicHud.handleChatMouseDrag(203,82,800,600), "Seek drag");
                check(DualMusicHud.handleChatMouseRelease(278,82,800,600), "Seek release");
                verifyCommands("seek:120000");
            });
        }
        System.out.println("MUSIC_QA PASS");
    }
}
