package de.dualhud;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import main.walksy.lib.api.config.value.LiquidGlass;
import main.walksy.lib.core.WalksyLib;
import main.walksy.lib.core.gui.WalksyLibPanelScreen;
import main.walksy.lib.core.gui.style.Theme;
import main.walksy.lib.core.gui.widget.ResetButton;
import main.walksy.lib.core.gui.widget.options.control.LiquidKnob;
import main.walksy.lib.core.render.GuiContext;
import main.walksy.lib.core.render.glass.api.GlassStyle;
public final class MusicGlass {
    enum Part { BUTTON, TRACK, FILL, KNOB, MINI }
    static LiquidGlass buttons=LiquidGlass.CLEAR, slider=LiquidGlass.CLEAR, mini=LiquidGlass.CLEAR;
    static void icon(GuiGraphicsExtractor g,net.minecraft.resources.Identifier id,float x,float y,float size,int color) {
        var stratum=main.walksy.lib.core.render.WLRenderSystem.contentStratum();
        stratum.beginTop();
        try { GuiContext.graphics(g).blitUv(id,x,y,size,size,0,0,1,1,color); }
        finally { stratum.endTop(); }
    }
    private static boolean hudQueued;
    public static void prepareHudGlass() {
        if(hudQueued) { hudQueued=false; main.walksy.lib.core.render.WLRenderSystem.renderGlass(); }
    }
    static boolean draw(GuiGraphicsExtractor g,float x,float y,float w,float h,float radius,Part part,boolean hover) {
        var cfg=DualMusicHud.config();
        if(cfg==null || !cfg.liquidGlass || (part==Part.MINI ? !cfg.miniGlass : !cfg.playerGlass))return false;
        GlassStyle base=switch(part) {
            case BUTTON -> ResetButton.knobStyle(10);
            case TRACK -> LiquidKnob.grayTrackStyle();
            case FILL -> LiquidKnob.accentFillStyle();
            case KNOB -> LiquidKnob.bevelKnobStyle(10);
            case MINI -> WalksyLibPanelScreen.panelStyle();
        };
        LiquidGlass custom=part==Part.MINI?mini:(part==Part.BUTTON?buttons:slider);
        var appearance=WalksyLib.getInstance().getAppearancePage();
        GlassStyle style=appearance.restyle(base);
        // CLEAR is the default. Native appearance controls remain authoritative until customized.
        if(!custom.equals(LiquidGlass.CLEAR)) style=custom.style(10,1).exemptFromAppearance();
        if(part==Part.FILL)style=style.tint(0xFFFFFF,.72f).exemptFromAppearance();
        if(part==Part.TRACK)style=style.tint(0xFFFFFF,.12f).exemptFromAppearance();
        if(part==Part.KNOB)style=style.tint(0xFFFFFF,.9f).exemptFromAppearance();
        float corner=custom.equals(LiquidGlass.CLEAR)?appearance.cornerRadius(style,radius,w,h):custom.cornerRadius(1,w,h);
        if(part==Part.KNOB)corner=Math.min(w,h)*.5f;
        var stratum=main.walksy.lib.core.render.WLRenderSystem.contentStratum();
        boolean top=part!=Part.MINI;
        if(!top)hudQueued=true;
        if(top)stratum.beginTop();
        try { GuiContext.graphics(g).glass().dimensions(x,y,w,h).cornerRadius(corner).style(style).hover(hover?1:0).extract(); } finally { if(top)stratum.endTop(); }
        return true;
    }
}
