package com.pearhub.hud;

import com.pearhub.core.PearHub;
import com.pearhub.core.PearHubUIHooks;
import com.pearhub.core.config.CrosshairConfig;
import com.pearhub.core.config.PearHubProfile;
import com.pearhub.hud.modules.ArmorStatusModule;
import com.pearhub.hud.modules.CPSModule;
import com.pearhub.hud.modules.ComboDisplayModule;
import com.pearhub.hud.modules.CoordsModule;
import com.pearhub.hud.modules.CustomTextModule;
import com.pearhub.hud.modules.DirectionHUDModule;
import com.pearhub.hud.modules.FPSModule;
import com.pearhub.hud.modules.KeystrokesModule;
import com.pearhub.hud.modules.PingModule;
import com.pearhub.hud.modules.PotionsModule;
import com.pearhub.hud.modules.ReachDisplayModule;
import com.pearhub.hud.modules.ScoreboardModule;
import com.pearhub.hud.modules.ToggleSprintModule;
import com.pearhub.ui.CrosshairRenderer;
import com.pearhub.ui.HUDEditorScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.entity.Entity;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Central HUD coordinator connected to PearHub's native ClientEventListener contract
 * (Minecraft 1.7.10 vanilla + PearHub Native Loader). Tracks real-time FPS and 1-second
 * sliding window LMB/RMB CPS, manages custom crosshair replacement, vanilla scoreboard
 * suppression, and renders all enabled HUD modules and Custom Text widgets.
 */
public class HUDManager implements PearHubUIHooks.ClientEventListener {

    private static final HUDManager INSTANCE = new HUDManager();

    private final Map<String, HUDModule> modulesById = new LinkedHashMap<String, HUDModule>();
    private final List<HUDModule> modules = new ArrayList<HUDModule>();
    private final CustomTextModule customTextModule = new CustomTextModule();
    private final CrosshairRenderer crosshairRenderer = new CrosshairRenderer();

    private final Deque<Long> leftClicks = new ArrayDeque<Long>();
    private final Deque<Long> rightClicks = new ArrayDeque<Long>();
    private final Deque<Long> frameTimestamps = new ArrayDeque<Long>();

    private ScoreboardModule scoreboardModule;
    private ReachDisplayModule reachModule;
    private ComboDisplayModule comboModule;
    private boolean initialized = false;

    private HUDManager() {
    }

    public static HUDManager getInstance() {
        return INSTANCE;
    }

    public void init() {
        if (initialized) {
            return;
        }
        initialized = true;

        registerModule(new FPSModule());
        registerModule(new CPSModule());
        registerModule(new KeystrokesModule());
        registerModule(new PingModule());
        registerModule(new CoordsModule());
        registerModule(new ArmorStatusModule());
        registerModule(new PotionsModule());
        scoreboardModule = new ScoreboardModule();
        registerModule(scoreboardModule);
        registerModule(new ToggleSprintModule());
        reachModule = new ReachDisplayModule();
        registerModule(reachModule);
        comboModule = new ComboDisplayModule();
        registerModule(comboModule);
        registerModule(new DirectionHUDModule());

        PearHubUIHooks.registerEventListener(this);
    }

    private void registerModule(HUDModule module) {
        modulesById.put(module.getId(), module);
        modules.add(module);
    }

    public List<HUDModule> getModules() {
        return Collections.unmodifiableList(modules);
    }

    public HUDModule getModule(String id) {
        return modulesById.get(id);
    }

    public CustomTextModule getCustomTextModule() {
        return customTextModule;
    }

    public CrosshairRenderer getCrosshairRenderer() {
        return crosshairRenderer;
    }

    public int getLeftCps() {
        pruneOld(leftClicks, System.currentTimeMillis());
        return leftClicks.size();
    }

    public int getRightCps() {
        pruneOld(rightClicks, System.currentTimeMillis());
        return rightClicks.size();
    }

    public int getCurrentFps() {
        long now = System.currentTimeMillis();
        pruneOld(frameTimestamps, now);
        return frameTimestamps.size();
    }

    private void pruneOld(Deque<Long> deque, long nowMs) {
        while (!deque.isEmpty() && (nowMs - deque.peekFirst().longValue()) > 1000L) {
            deque.pollFirst();
        }
    }

    @Override
    public void onClientTick() {
        for (int i = 0; i < modules.size(); i++) {
            modules.get(i).onClientTick();
        }
    }

    @Override
    public void onRenderFrame() {
        long now = System.currentTimeMillis();
        frameTimestamps.addLast(Long.valueOf(now));
        pruneOld(frameTimestamps, now);
    }

    @Override
    public void onMouseButton(int button, boolean pressed) {
        if (!pressed) {
            return;
        }
        Minecraft mc = Minecraft.getMinecraft();
        if (mc == null || mc.currentScreen != null) {
            return;
        }
        long now = System.currentTimeMillis();
        if (button == 0) {
            leftClicks.addLast(Long.valueOf(now));
            pruneOld(leftClicks, now);
        } else if (button == 1) {
            rightClicks.addLast(Long.valueOf(now));
            pruneOld(rightClicks, now);
        }
    }

    @Override
    public void onKeyInput(int keyCode, boolean pressed) {
        // Right Shift menu shortcut is dispatched by PearHubRuntimeHooks directly to PearHubUIHooks.openMainScreen().
    }

    @Override
    public void onEntityAttack(Entity target) {
        if (reachModule != null) {
            reachModule.onEntityAttack(target);
        }
        if (comboModule != null) {
            comboModule.onEntityAttack(target);
        }
    }

    @Override
    public void onRenderOverlayPre(float partialTicks) {
        if (scoreboardModule != null) {
            scoreboardModule.beginVanillaSuppression();
        }
    }

    @Override
    public void onRenderOverlayPost(float partialTicks) {
        try {
            Minecraft mc = Minecraft.getMinecraft();
            if (mc == null || mc.thePlayer == null || mc.gameSettings == null) {
                return;
            }
            if (mc.gameSettings.hideGUI) {
                return;
            }

            // Render custom crosshair when enabled (respects dynamicHideInF5 inside CrosshairRenderer)
            CrosshairConfig crosshair = getCrosshairConfig();
            if (crosshair != null && crosshair.enabled) {
                crosshairRenderer.renderInGame(crosshair);
            }

            // Avoid duplicating HUD modules while HUDEditorScreen renders them interactively
            if (mc.currentScreen instanceof HUDEditorScreen) {
                return;
            }
            if (mc.gameSettings.showDebugInfo) {
                return;
            }

            for (int i = 0; i < modules.size(); i++) {
                modules.get(i).render(false);
            }
            customTextModule.renderAll(false);
        } finally {
            if (scoreboardModule != null) {
                scoreboardModule.endVanillaSuppression();
            }
        }
    }

    @Override
    public boolean shouldCancelVanillaCrosshair() {
        CrosshairConfig crosshair = getCrosshairConfig();
        if (crosshair == null || !crosshair.enabled) {
            return false;
        }
        Minecraft mc = Minecraft.getMinecraft();
        // When dynamicHideInF5 is enabled in third-person view, keep vanilla crosshair suppressed
        // while CrosshairRenderer skips rendering so F5 shows no crosshair at all.
        if (crosshair.dynamicHideInF5 && mc != null && mc.gameSettings != null && mc.gameSettings.thirdPersonView != 0) {
            return true;
        }
        return true;
    }

    private CrosshairConfig getCrosshairConfig() {
        PearHub hub = PearHub.getInstance();
        if (hub != null && hub.getProfileManager() != null) {
            PearHubProfile profile = hub.getProfileManager().getActiveProfile();
            if (profile != null) {
                return profile.crosshair;
            }
        }
        return null;
    }
}
