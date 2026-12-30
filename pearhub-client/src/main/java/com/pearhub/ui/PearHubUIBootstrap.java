package com.pearhub.ui;

import com.pearhub.core.PearHubUIHooks;
import com.pearhub.core.ThemeManager;
import com.pearhub.core.config.PearHubProfile;
import com.pearhub.font.FontManager;
import com.pearhub.hud.HUDManager;
import net.minecraft.client.Minecraft;

/**
 * Reflection entry point invoked by com.pearhub.core.PearHub.bootstrapClient() during native client initialization.
 * Initializes FontManager, HUDManager (registering the native ClientEventListener), and registers
 * the ClientUIBridge with PearHubUIHooks.
 */
public final class PearHubUIBootstrap {

    private static boolean initialized = false;

    private PearHubUIBootstrap() {
    }

    public static void init() {
        if (initialized) {
            return;
        }
        initialized = true;

        FontManager.getInstance().init();
        HUDManager.getInstance().init();

        PearHubUIHooks.register(new PearHubUIHooks.ClientUIBridge() {
            @Override
            public void openMainScreen() {
                Minecraft mc = Minecraft.getMinecraft();
                if (mc != null) {
                    mc.displayGuiScreen(new PearHubMainScreen());
                }
            }

            @Override
            public void openHudEditor() {
                Minecraft mc = Minecraft.getMinecraft();
                if (mc != null) {
                    mc.displayGuiScreen(new HUDEditorScreen(mc.currentScreen));
                }
            }

            @Override
            public void openCrosshairPainter() {
                Minecraft mc = Minecraft.getMinecraft();
                if (mc != null) {
                    mc.displayGuiScreen(new CrosshairPainterScreen(mc.currentScreen));
                }
            }

            @Override
            public void onProfileLoaded(PearHubProfile profile) {
                FontManager.getInstance().markDirty();
            }

            @Override
            public void onThemeChanged(ThemeManager.Theme theme) {
                // Screens read ThemeManager dynamically each frame; nothing cached to invalidate.
            }
        });
    }
}
