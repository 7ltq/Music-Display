package de.dualhud.mixin;

import de.dualhud.FirstRunGuide;
import main.walksy.lib.core.gui.WalksyLibPanelScreen;
import main.walksy.lib.core.gui.widget.WLButton;
import main.walksy.lib.core.gui.WLScreen;
import main.walksy.lib.core.mods.Mod;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value=WalksyLibPanelScreen.class, remap=false)
abstract class SetupReplayButtonMixin extends Screen {
    @Shadow private Mod selectedMod;
    @Shadow private int contentX;
    @Shadow private int contentW;
    @Shadow private int contentY;
    @Shadow private main.walksy.lib.core.gui.widget.options.category.CategoryTabBar tabBar;
    private WLButton musicdisplay$replay;
    protected SetupReplayButtonMixin() { super(Component.empty()); }
    @ModifyArg(method="rebuildDetailPane",at=@At(value="INVOKE",target="Lmain/walksy/lib/core/gui/widget/options/category/CategoryTabBar;<init>(Ljava/util/List;Ljava/util/function/Consumer;Ljava/util/function/Supplier;Lmain/walksy/lib/core/gui/modal/PopoverHost;III)V"),index=0,remap=false)
    private java.util.List<main.walksy.lib.api.config.option.Category> musicdisplay$normalTabs(java.util.List<main.walksy.lib.api.config.option.Category> categories) {
        if(selectedMod==null || !selectedMod.getContainer().getMetadata().getId().equals("dualmusichud")) return categories;
        return categories.stream().filter(category -> !category.name().equals("Replay tutorial")).toList();
    }
    @Inject(method="rebuildDetailPane",at=@At("TAIL"),remap=false)
    private void musicdisplay$replayButton(CallbackInfo info) {
        if(musicdisplay$replay!=null) removeWidget(musicdisplay$replay);
        musicdisplay$replay=null;
        if(selectedMod==null || !selectedMod.getContainer().getMetadata().getId().equals("dualmusichud")) return;
        float scale=WLScreen.uiScaleFactor();
        int w=Math.round(112*scale);
        musicdisplay$replay=addRenderableWidget(new WLButton(contentX+contentW-w,tabBar==null ? contentY+Math.round(35*scale) : tabBar.getY(),w,tabBar==null ? Math.round(26*scale) : tabBar.getHeight(),
            "Replay tutorial",button -> FirstRunGuide.replay()));
        musicdisplay$replay.setTextColor(0).setTextSize(13*scale);
        musicdisplay$replay.style().layer(25);
    }
    @Inject(method="extractOverlay",at=@At("TAIL"),remap=false)
    private void musicdisplay$replayLabel(main.walksy.lib.core.render.WLGraphics2D graphics, int mouseX, int mouseY, float delta, CallbackInfo info) {
        if(musicdisplay$replay==null) return;
        var font=main.walksy.lib.core.render.font.Fonts.SFPRO_DISPLAY;
        float size=13*WLScreen.uiScaleFactor();
        var mark=main.walksy.lib.core.render.WLRenderSystem.textMark();
        main.walksy.lib.core.render.WLRenderSystem.contentStratum().beginTop();
        try {
            font.extract(graphics,"Replay tutorial",musicdisplay$replay.getX()+(musicdisplay$replay.getWidth()-font.width("Replay tutorial",size))/2,
                font.topForBaseline(musicdisplay$replay.getY()+musicdisplay$replay.getHeight()/2f+size*.295f,size),size,
                main.walksy.lib.core.gui.style.Theme.get().label());
        } finally {
            main.walksy.lib.core.render.WLRenderSystem.contentStratum().endTop();
            main.walksy.lib.core.render.WLRenderSystem.markTopText(mark);
        }
    }

}

