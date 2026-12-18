package de.dualhud;

import java.util.ArrayList;
import java.util.List;
import main.walksy.lib.api.config.option.Category;
import main.walksy.lib.api.config.option.Option;
import main.walksy.lib.api.config.option.OptionGroup;
import main.walksy.lib.api.config.option.Options;
import main.walksy.lib.api.render.PreviewCanvas;
import main.walksy.lib.core.gui.style.Theme;
import main.walksy.lib.core.WalksyLib;
import main.walksy.lib.core.gui.WalksyLibPanelScreen;
import main.walksy.lib.core.toast.WLToast;
import main.walksy.lib.core.toast.ToastHandle;
import net.minecraft.client.input.MouseButtonInfo;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.TitleScreen;

/** A native WalksyLib page sequence, with profile-local progress. */
public final class FirstRunGuide {
    static final String CATEGORY = "Replay tutorial";
    static final String[] STEPS = {"1 / 5 - Welcome", "2 / 5 - Mini HUD", "3 / 5 - Big HUD",
        "4 / 5 - Lyrics", "5 / 5 - Ready"};
    private static Option<String> guidePages;
    private static boolean offered;
    private static int readyTicks;
    public static final String NOTICE_ID = "dualmusichud.setup";
    private static ToastHandle notice;
    private static boolean noticeSoundPlayed;
    private static boolean noticePressed;
    private static float noticeX, noticeY, noticeWidth, noticeHeight;
    private static long noticeFrame;

    private FirstRunGuide() {}
    private static HudConfig cfg() { return WalksyMusicConfig.cfg(); }

    static void tick(Minecraft client) {
        if (offered || cfg().guideCompleted || cfg().guideNoticeAcknowledged) return;
        boolean ready = client.gui.screen() instanceof TitleScreen || (client.player != null && client.level != null);
        if (client.gui.overlay() != null || !ready) {
            readyTicks = 0;
            return;
        }
        if (++readyTicks >= 20) {
            offered = true;
            notice = WalksyLib.getInstance().getToastManager().submit(WLToast.of("Music Display - Setup",
                "Click here to set up your HUD, scale, big player and lyrics.")
                .id(NOTICE_ID).seconds(WLToast.STICKY)
                .icon(net.minecraft.resources.Identifier.fromNamespaceAndPath("dualmusichud", "icon.png"), 0xFFFFFFFF));
        }
    }

    public static boolean isSetupNotice(WLToast toast) {
        return NOTICE_ID.equals(toast.getId());
    }

    public static void noticeBounds(float x, float y, float width, float height, float alpha) {
        if (notice == null || !notice.isShowing() || alpha < .8f) return;
        noticeX = x; noticeY = y; noticeWidth = width; noticeHeight = height;
        noticeFrame = System.nanoTime();
        if (!noticeSoundPlayed) {
            noticeSoundPlayed = true;
            Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_TOAST_IN, 1.0f));
            DiagnosticLog.record("GUIDE_NOTICE_SOUND");
        }
    }

    public static boolean handleNoticeButton(MouseButtonInfo button, int action, double x, double y) {
        if (button.button() != InputConstants.MOUSE_BUTTON_LEFT) return false;
        var mc = Minecraft.getInstance();
        boolean inside = notice != null && notice.isShowing() && mc.gui.overlay() == null
            && !mc.mouseHandler.isMouseGrabbed() && System.nanoTime() - noticeFrame < 500_000_000L
            && x >= noticeX && x <= noticeX + noticeWidth && y >= noticeY && y <= noticeY + noticeHeight;
        if (action == InputConstants.PRESS && inside) {
            noticePressed = true;
            return true;
        }
        if (action == InputConstants.RELEASE && noticePressed) {
            noticePressed = false;
            if (inside) open(false);
            return true;
        }
        return false;
    }

    public static void replay() { open(true); }

    static void open(boolean restart) {
        var client = Minecraft.getInstance();
        if (restart) {
            cfg().guideStep = 0;
            cfg().save();
        }
        offered = true;
        cfg().guideNoticeAcknowledged = true;
        cfg().save();
        if (notice != null) notice.dismiss();
        noticePressed = false;
        var screen = WalksyNativeSettings.create(client.gui.screen());
        client.gui.setScreen(screen);
        if (!WalksyNativeSettings.selectCategory(screen, CATEGORY))
            DiagnosticLog.record("GUIDE_CATEGORY_NOT_SELECTED");
    }

    public static boolean handleGuidePageStep(Option<?> option, int delta) {
        if (option != guidePages) return false;
        if (delta > 0 && cfg().guideStep == STEPS.length - 1) {
            finish();
            return true;
        }
        return delta < 0 && cfg().guideStep == 0;
    }

    static void finish() {
        cfg().guideCompleted = true;
        cfg().guideNoticeAcknowledged = true;
        if (notice != null) notice.dismiss();
        noticePressed = false;
        cfg().save();
        var screen = Minecraft.getInstance().gui.screen();
        if (screen != null) screen.onClose();
    }

    static Category category() {
        var pages = Options.ofPage("Setup", () -> STEPS[cfg().guideStep], STEPS[0], value -> {
            for (int i = 0; i < STEPS.length; i++) if (STEPS[i].equals(value)) {
                cfg().guideStep = i;
                cfg().save();
                break;
            }
        }).description("Use the arrows above to move between steps. You can go back at any time.");
        for (int step = 0; step < STEPS.length; step++) {
            final int index = step;
            List<Option<?>> rows = new ArrayList<>();
            rows.add(Options.ofPreview("Step " + (step + 1), canvas -> draw(canvas, index)).build());
            switch (step) {
                case 0 -> rows.add(Options.ofButton("Skip guide", FirstRunGuide::finish)
                    .description("Dismiss the automatic guide. Open it again from Appearance at any time.").build());
                case 1 -> {
                    rows.add(Options.<Integer>ofNumber("HUD scale (%)", WalksyMusicConfig::scalePercent, 80,
                        value -> WalksyMusicConfig.update(() -> cfg().scale = value / 100f)).range(60, 250, 5)
                        .description("80% is the default. This changes the mini HUD independently of the Minecraft GUI scale.").build());
                    rows.add(Options.<Integer>ofNumber("HUD width", () -> cfg().width, 280,
                        value -> WalksyMusicConfig.update(() -> cfg().width = value)).range(240, 380, 5)
                        .description("More width gives the title and lyrics more space.").build());
                    rows.add(Options.ofButton("Move HUD", () -> {
                        var mc = Minecraft.getInstance();
                        mc.gui.setScreen(new HudDragScreen(mc.gui.screen()));
                    }).description("Drag the HUD or use the arrow keys. Hold Shift to move by 10 pixels. Save to return here.").build());
                }
                case 2 -> rows.add(Options.ofButton("Try the big HUD", () -> {
                    var mc = Minecraft.getInstance();
                    mc.gui.setScreen(new MediaControlScreen(mc.gui.screen()));
                }).description("Close with X to return to the guide. Change your shortcuts in Minecraft Controls.").build());
                case 3 -> {
                    rows.add(Options.ofBoolean("Karaoke animation", () -> cfg().karaokeWave, true,
                        value -> WalksyMusicConfig.update(() -> cfg().karaokeWave = value)).build());
                    rows.add(Options.ofBoolean("3D in-world lyrics", () -> cfg().inWorldLyrics, false,
                        value -> WalksyMusicConfig.update(() -> cfg().inWorldLyrics = value)).build());
                    rows.add(Options.ofEnum("Placement", WalksyMusicConfig::worldMode,
                        WalksyMusicConfig.WorldLyricsMode.AROUND_YOU,
                        value -> WalksyMusicConfig.update(() -> cfg().worldLyricsMode = value.name()),
                        WalksyMusicConfig.WorldLyricsMode.class).build());
                    rows.add(Options.<Integer>ofNumber("Lyrics offset (ms)", () -> cfg().lyricOffsetMs, 0,
                        value -> WalksyMusicConfig.update(() -> cfg().lyricOffsetMs = value)).range(-5000, 5000, 50)
                        .description("Positive values show lyrics earlier. Negative values delay them. Adjust only when needed.").build());
                }
                case 4 -> rows.add(Options.ofButton("Finish setup", FirstRunGuide::finish)
                    .description("Stop opening this guide automatically. Your settings are saved.").build());
            }
            pages.page(STEPS[step], rows.toArray(Option<?>[]::new));
        }
        guidePages = pages.build();
        return Category.builder(CATEGORY).group(OptionGroup.builder("Your music HUD")
            .option(guidePages).build()).build();
    }

    private static void draw(PreviewCanvas c, int step) {
        float s = c.uiScale(), x = c.x() + 10*s, y = c.y() + 10*s;
        float width = c.width() - 20*s, height = c.height() - 20*s;
        var theme = Theme.get();
        var appearance = WalksyLib.getInstance().getAppearancePage();
        var glass = appearance.restyle(WalksyLibPanelScreen.panelStyle()).scaled(s).opacity(c.alpha());
        c.graphics().glass().dimensions(x, y, width, height)
            .cornerRadius(appearance.cornerRadius(glass, 12*s, width, height)).style(glass).extract();
        for (int i=0;i<5;i++) {
            float barWidth = (width-32*s)/5;
            c.graphics().fillRoundedGradient(x+12*s+i*barWidth, y+10*s,
                x+12*s+i*barWidth+barWidth-4*s, y+13*s,
                i<=step ? theme.accent() : theme.separator(), i<=step ? theme.accent() : theme.separator(),
                i<=step ? theme.accent() : theme.separator(), i<=step ? theme.accent() : theme.separator(), s);
        }
        String title = switch (step) {
            case 0 -> "Welcome to Music Display";
            case 1 -> "Your HUD, your size";
            case 2 -> "Meet the big HUD";
            case 3 -> "Make lyrics your own";
            default -> "You are ready";
        };
        float font = Math.min(21*s, (width-24*s)/Math.max(1,c.textWidth(title,21*s)) * 21*s);
        c.text(title,x+12*s,y+37*s,font,theme.label());
        if (step==1) {
            var graphics=c.graphics().context().extractor();
            float fit=Math.min(1,Math.min((width-24*s)/(cfg().width*cfg().scale),
                (height-52*s)/(DualMusicHud.hudHeight()*Math.max(1.6f,cfg().scale))));
            graphics.pose().pushMatrix();
            try {
                graphics.pose().translate(x+12*s,y+43*s).scale(Math.max(.1f,fit));
                DualMusicHud.drawPreview(graphics,Minecraft.getInstance(),0,0);
            } finally { graphics.pose().popMatrix(); }
            c.text("HUD scale " + Math.round(cfg().scale*100) + "% - preview fits inside this card.",x+12*s,y+height-9*s,10*s,theme.secondaryLabel());
            return;
        }
        String body = switch (step) {
            case 0 -> "Play a song in Spotify or Apple Music. Music Display detects supported Windows players automatically. Use the arrows above to set up your HUD in five steps.";
            case 2 -> "Press " + DualMusicHud.controlsKeyName() + " in game for the big HUD with artwork, progress and lyrics. Open chat to use the mini HUD buttons and seek bar. Try the big HUD with the button below.";
            case 3 -> "Around You places words nearby. Sky shows groups of words farther away. Timed lyrics enable karaoke and the three-dot countdown. Lyrics depend on the song. In-world lyrics need a loaded world.";
            default -> "Open settings with " + DualMusicHud.settingsKeyName() + ", big HUD with " + DualMusicHud.controlsKeyName() + ". Find size and position under Edit HUD. Reopen this guide from Appearance or Replay tutorial.";
        };
        float yy=y+61*s;
        for (String line:wrap(c,body,13*s,width-24*s)) {
            c.text(line,x+12*s,yy,13*s,theme.label());
            yy+=20*s;
        }
        if (step==0) {
            var track=MediaBridge.get(cfg());
            String status=track==null ? "Waiting for a supported Windows player" : track.provider()+" detected";
            c.text(status,x+12*s,y+height-10*s,10*s,track==null?theme.secondaryLabel():theme.accent());
        }
    }

    private static List<String> wrap(PreviewCanvas c,String text,float size,float width) {
        List<String> result=new ArrayList<>();
        String line="";
        for(String word:text.split(" ")) {
            String next=line.isEmpty()?word:line+" "+word;
            if(!line.isEmpty() && c.textWidth(next,size)>width) { result.add(line); line=word; }
            else line=next;
        }
        if(!line.isEmpty()) result.add(line);
        return result;
    }
}
