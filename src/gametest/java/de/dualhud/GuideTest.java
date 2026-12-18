package de.dualhud;

import java.util.ArrayList;
import java.util.List;
import main.walksy.lib.core.gui.widget.ScrollPanel;
import main.walksy.lib.core.gui.widget.options.OptionPageWidget;
import main.walksy.lib.core.gui.widget.options.OptionRowWidget;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.MouseButtonInfo;
import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.loader.api.FabricLoader;

final class GuideTest {
    private static void check(boolean value,String message) { if(!value) throw new AssertionError(message); }
    private static MouseButtonEvent click(double x,double y) {
        return new MouseButtonEvent(x,y,new MouseButtonInfo(InputConstants.MOUSE_BUTTON_LEFT,0));
    }
    private static List<AbstractWidget> rows(Screen screen) {
        List<AbstractWidget> result=new ArrayList<>();
        for(var child:screen.children()) if(child instanceof ScrollPanel scroll) result.addAll(scroll.children());
        return result;
    }
    private static AbstractWidget row(Screen screen,String name) throws Exception {
        var field=OptionRowWidget.class.getDeclaredField("option"); field.setAccessible(true);
        for(var widget:rows(screen)) if(widget instanceof OptionRowWidget<?> &&
            ((main.walksy.lib.api.config.option.Option<?>)field.get(widget)).getName().equals(name)) return widget;
        throw new AssertionError("Missing native row " + name);
    }
    private static void reveal(ClientGameTestContext c,String name) throws Exception {
        c.runOnClient(mc -> {
            var target=row(mc.gui.screen(),name);
            for(var child:mc.gui.screen().children()) if(child instanceof ScrollPanel scroll && scroll.children().contains(target))
                scroll.scrollTo(scroll.scrollOffset()+target.getY()-scroll.getY()-12);
        });
        c.waitTicks(4);
    }
    private static void press(ClientGameTestContext c,String name) throws Exception {
        reveal(c,name);
        c.runOnClient(mc -> {
            var widget=row(mc.gui.screen(),name);
            var event=click(widget.getX()+widget.getWidth()*.65,widget.getY()+3);
            check(widget.mouseClicked(event,false),"Button press " + name);
            widget.mouseReleased(event);
        });
        c.waitTicks(4);
    }
    private static void next(ClientGameTestContext c,int expected) throws Exception {
        c.runOnClient(mc -> {
            for(var child:mc.gui.screen().children()) if(child instanceof ScrollPanel scroll && scroll.children().stream().anyMatch(OptionPageWidget.class::isInstance)) scroll.scrollTo(0);
        });
        c.waitTicks(4);
        c.runOnClient(mc -> {
            var widget=rows(mc.gui.screen()).stream().filter(OptionPageWidget.class::isInstance).map(OptionPageWidget.class::cast).findFirst().orElseThrow();
            var arrow=OptionPageWidget.class.getDeclaredField("nextButton"); arrow.setAccessible(true);
            var button=(AbstractWidget)arrow.get(widget);
            var event=click(button.getX()+button.getWidth()/2.0,button.getY()+button.getHeight()/2.0);
            check(widget.mouseClicked(event,false),"Native page arrow"); widget.mouseReleased(event);
        });
        c.waitTicks(5);
        c.runOnClient(mc -> check(DualMusicHud.config().guideStep==expected,"Guide page " + expected + " got " + DualMusicHud.config().guideStep));
    }
    static void run(ClientGameTestContext c) throws Exception {
        c.runOnClient(mc -> {
            var cfg=DualMusicHud.config(); cfg.guideCompleted=false; cfg.guideNoticeAcknowledged=false; cfg.guideStep=0; cfg.save();
            var field=FirstRunGuide.class.getDeclaredField("offered"); field.setAccessible(true); field.setBoolean(null,false);
            main.walksy.lib.core.WalksyLib.getInstance().getToastManager().dismiss(FirstRunGuide.NOTICE_ID);
            main.walksy.lib.core.WalksyLib.getInstance().getAppearancePage().config().options()
                .filter(option -> option.getName().equals("Corner")).findFirst().orElseThrow()
                .setValue(main.walksy.lib.core.toast.ToastCorner.TOP_LEFT);
            mc.gui.setScreen(new TitleScreen());
        });
        c.waitFor(mc -> main.walksy.lib.core.WalksyLib.getInstance().getToastManager().isShowing(FirstRunGuide.NOTICE_ID),100);
        c.waitTicks(130);
        c.runOnClient(mc -> {
            check(mc.gui.screen() instanceof TitleScreen,"Guide interrupted the title screen");
            check(main.walksy.lib.core.WalksyLib.getInstance().getToastManager().isShowing(FirstRunGuide.NOTICE_ID),"Sticky notification expired");
            var sound=FirstRunGuide.class.getDeclaredField("noticeSoundPlayed"); sound.setAccessible(true);
            check(sound.getBoolean(null),"Notification sound was not requested");
            var x=FirstRunGuide.class.getDeclaredField("noticeX"); x.setAccessible(true);
            check(x.getFloat(null)>mc.getWindow().getGuiScaledWidth()/2f,"Notice did not stay top right");
            check(main.walksy.lib.core.WalksyLib.getInstance().getAppearancePage().toastCorner()==main.walksy.lib.core.toast.ToastCorner.TOP_LEFT,"Global notification corner changed");
        });
        c.takeScreenshot("guide-sticky-notification");
        if (Boolean.getBoolean("dualmusichud.qaNoticeHold")) c.waitTicks(600);
        c.runOnClient(mc -> {
            var x=FirstRunGuide.class.getDeclaredField("noticeX"); x.setAccessible(true);
            var y=FirstRunGuide.class.getDeclaredField("noticeY"); y.setAccessible(true);
            var w=FirstRunGuide.class.getDeclaredField("noticeWidth"); w.setAccessible(true);
            var h=FirstRunGuide.class.getDeclaredField("noticeHeight"); h.setAccessible(true);
            var xpos=mc.mouseHandler.getClass().getDeclaredField("xpos"); xpos.setAccessible(true);
            var ypos=mc.mouseHandler.getClass().getDeclaredField("ypos"); ypos.setAccessible(true);
            xpos.setDouble(mc.mouseHandler,(x.getFloat(null)+w.getFloat(null)/2)*mc.getWindow().getWidth()/mc.getWindow().getGuiScaledWidth());
            ypos.setDouble(mc.mouseHandler,(y.getFloat(null)+h.getFloat(null)/2)*mc.getWindow().getHeight()/mc.getWindow().getGuiScaledHeight());
            var button=new MouseButtonInfo(InputConstants.MOUSE_BUTTON_LEFT,0);
            var onButtonPRESS=mc.mouseHandler.getClass().getDeclaredMethod("onButton",long.class,MouseButtonInfo.class,int.class); onButtonPRESS.setAccessible(true); onButtonPRESS.invoke(mc.mouseHandler,mc.getWindow().handle(),button,InputConstants.PRESS);
            var onButtonRELEASE=mc.mouseHandler.getClass().getDeclaredMethod("onButton",long.class,MouseButtonInfo.class,int.class); onButtonRELEASE.setAccessible(true); onButtonRELEASE.invoke(mc.mouseHandler,mc.getWindow().handle(),button,InputConstants.RELEASE);
        });
        c.waitFor(mc -> mc.gui.screen()!=null && mc.gui.screen().getClass().getName().endsWith("WalksyLibPanelScreen"),100);
        c.waitTicks(12);
        c.runOnClient(mc -> check(DualMusicHud.config().guideNoticeAcknowledged,"Notification click not remembered"));
        c.runOnClient(mc -> check(rows(mc.gui.screen()).stream().anyMatch(OptionPageWidget.class::isInstance),"First-run guide did not select native pages"));
        c.takeScreenshot("guide-1-welcome");
        c.runOnClient(mc -> main.walksy.lib.core.WalksyLib.getInstance().getAppearancePage().setAccent(new main.walksy.lib.api.config.value.WLColor(236,85,155)));
        c.waitTicks(4); c.takeScreenshot("guide-theme-pink");
        c.runOnClient(mc -> {
            var appearance=main.walksy.lib.core.WalksyLib.getInstance().getAppearancePage();
            appearance.setLightMode(false);
            appearance.setAccent(new main.walksy.lib.api.config.value.WLColor(69,204,148));
        });
        c.waitTicks(8); c.takeScreenshot("guide-theme-green-dark");
        c.runOnClient(mc -> main.walksy.lib.core.WalksyLib.getInstance().getAppearancePage().config().options()
            .filter(option -> option.getName().equals("Background") && option.getType()==main.walksy.lib.api.config.value.LiquidGlass.class)
            .findFirst().orElseThrow().setValue(main.walksy.lib.api.config.value.LiquidGlass.CLEAR));
        c.waitTicks(8); c.takeScreenshot("guide-glass-clear");
        next(c,1); c.takeScreenshot("guide-2-scale");
        reveal(c,"HUD scale (%)");
        c.runOnClient(mc -> {
            var widget=row(mc.gui.screen(),"HUD scale (%)");
            var field=widget.getClass().getDeclaredField("slider"); field.setAccessible(true); var slider=field.get(widget);
            var x0=slider.getClass().getDeclaredField("x0"); x0.setAccessible(true);
            var x1=slider.getClass().getDeclaredField("x1"); x1.setAccessible(true);
            var y=slider.getClass().getDeclaredField("y"); y.setAccessible(true);
            double x=x0.getFloat(slider)+(x1.getFloat(slider)-x0.getFloat(slider))*.45;
            var event=click(x,y.getFloat(slider));
            check(widget.mouseClicked(event,false),"Scale slider input"); widget.mouseReleased(event);
            check(DualMusicHud.config().scale>.9f,"Scale slider did not change HUD");
        });
        press(c,"Move HUD");
        c.runOnClient(mc -> { check(mc.gui.screen() instanceof HudDragScreen,"Position editor"); mc.gui.screen().onClose(); });
        c.waitTicks(5);
        c.runOnClient(mc -> check(DualMusicHud.config().guideStep==1,"Position editor lost guide page"));
        next(c,2); c.takeScreenshot("guide-3-player");
        press(c,"Try the big HUD");
        c.runOnClient(mc -> { check(mc.gui.screen() instanceof MediaControlScreen,"Big player"); mc.gui.screen().onClose(); });
        c.waitTicks(4);
        next(c,3); c.takeScreenshot("guide-4-lyrics");
        c.runOnClient(mc -> mc.gui.screen().onClose());
        c.runOnClient(mc -> FirstRunGuide.open(false));
        c.waitTicks(6);
        c.runOnClient(mc -> check(DualMusicHud.config().guideStep==3,"Guide resume"));
        next(c,4); c.takeScreenshot("guide-5-finish");
        // The native forward arrow on the final page must complete, not wrap around.
        next(c,4);
        c.runOnClient(mc -> {
            var cfg=new HudConfig(FabricLoader.getInstance().getConfigDir().resolve("dual-music-hud.properties"));
            check(cfg.guideCompleted && cfg.guideStep==4 && cfg.scale==DualMusicHud.config().scale,"Guide persistence");
            mc.gui.setScreen(new TitleScreen());
        });
        c.waitTicks(25);
        c.runOnClient(mc -> check(mc.gui.screen() instanceof TitleScreen,"Completed guide reopened"));
        c.runOnClient(mc -> mc.gui.setScreen(WalksyNativeSettings.create(mc.gui.screen())));
        c.waitTicks(8);
        c.runOnClient(mc -> {
            var button=mc.gui.screen().children().stream().filter(main.walksy.lib.core.gui.widget.WLButton.class::isInstance)
                .map(main.walksy.lib.core.gui.widget.WLButton.class::cast).filter(b -> b.getLabel().equals("Replay tutorial")).findFirst().orElseThrow();
            var event=click(button.getX()+button.getWidth()/2.0,button.getY()+button.getHeight()/2.0);
            button.mouseClicked(event,false); button.mouseReleased(event);
        });
        c.waitTicks(6);
        c.runOnClient(mc -> check(DualMusicHud.config().guideStep==0,"Manual replay"));
        press(c,"Skip guide");
        c.runOnClient(mc -> { DualMusicHud.config().scale=.8f; DualMusicHud.config().save(); });
        System.out.println("MUSIC_QA sticky native notice, sound, top-right input, theme, glass, guide navigation, scale, editor, player, resume, finish and replay OK");
    }
}
