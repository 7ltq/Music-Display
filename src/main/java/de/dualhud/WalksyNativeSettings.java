package de.dualhud;

import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import java.lang.reflect.Constructor;


public final class WalksyNativeSettings {
    private WalksyNativeSettings() {}

    public static Screen create(Screen parent) {
        if (FabricLoader.getInstance().isModLoaded("walksylib")) {
            try {
                Class<?> panel=Class.forName("main.walksy.lib.core.gui.WalksyLibPanelScreen");
                Constructor<?> constructor=panel.getConstructor(Screen.class,String.class);
                Object screen=constructor.newInstance(parent,"Music Display");
                screen=panel.getMethod("preselect",String.class).invoke(screen,"dualmusichud");
                return (Screen)screen;
            } catch (ReflectiveOperationException | LinkageError problem) {
                System.err.println("[Music Display] WalksyLib settings could not open: " + problem);
            }
        }
        return new HudSettingsScreen(parent);
    }

    static boolean selectCategory(Screen screen, String name) {
        try {
            Class<?> type = Class.forName("main.walksy.lib.core.gui.WalksyLibPanelScreen");
            if (!type.isInstance(screen)) return false;
            var field = type.getDeclaredField("selectedMod");
            field.setAccessible(true);
            var mod = (main.walksy.lib.core.mods.Mod) field.get(screen);
            if (mod == null) return false;
            var select = type.getDeclaredMethod("selectCategory", main.walksy.lib.api.config.option.Category.class);
            select.setAccessible(true);
            for (var category : mod.getConfig().categories()) {
                if (category.name().equals(name)) {
                    select.invoke(screen, category);
                    return true;
                }
            }
        } catch (ReflectiveOperationException | LinkageError error) {
            DiagnosticLog.record("GUIDE_CATEGORY_UNAVAILABLE " + error);
        }
        return false;
    }

    public static void open(Screen parent){Minecraft.getInstance().gui.setScreen(create(parent));}

    public static void openAppearance() {
        Minecraft mc=Minecraft.getInstance();
        if (FabricLoader.getInstance().isModLoaded("walksylib")) try {
            Class<?> panel=Class.forName("main.walksy.lib.core.gui.WalksyLibPanelScreen");
            Object page=panel.getConstructor(Screen.class,String.class).newInstance(mc.gui.screen(),"WalksyLib Appearance");
            page=panel.getMethod("preselectLibraryPage",String.class).invoke(page,"Appearance");
            mc.gui.setScreen((Screen)page);
            return;
        } catch (ReflectiveOperationException | LinkageError problem) {
            System.err.println("[Music Display] Could not open WalksyLib Appearance: " + problem);
        }
    }
}
