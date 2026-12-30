package com.pearhub.hud.modules;

import com.pearhub.core.config.ModuleConfig;
import com.pearhub.hud.HUDModule;
import com.pearhub.ui.UiDrawHelper;
import net.minecraft.client.Minecraft;
import net.minecraft.client.settings.KeyBinding;
import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;

/**
 * Legal ToggleSprint module that toggles holding the vanilla sprint keybind.
 * Supports editable text that can be split into two independent styled parts (labelText + stateText),
 * plus an option to hide the on-screen text while keeping sprint toggling active.
 */
public class ToggleSprintModule extends HUDModule {

    private boolean sprintToggled = true;
    private boolean lastKeyDown = false;

    public ToggleSprintModule() {
        super("togglesprint", "ToggleSprint", "Sprint toggleable con texto editable y dividible en dos partes", 8.0f, 396.0f, true);
    }

    @Override
    protected void applyDefaults(ModuleConfig cfg) {
        super.applyDefaults(cfg);
        cfg.setExtra("showText", "true");
        cfg.setExtra("labelText", "[Sprinting");
        cfg.setExtra("stateText", " (Toggled)]");
        cfg.setExtra("splitEnabled", "false");
        cfg.setExtra("splitLayout", "inline"); // "inline" | "stacked"
        cfg.setExtra("stateColor", "#76C945");
    }

    public boolean isSprintToggled() {
        return sprintToggled;
    }

    public void setSprintToggled(boolean sprintToggled) {
        this.sprintToggled = sprintToggled;
    }

    @Override
    public void onClientTick() {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc == null || mc.gameSettings == null || mc.thePlayer == null) {
            return;
        }
        ModuleConfig cfg = getConfig();
        if (!cfg.enabled) {
            return;
        }

        int keyCode = mc.gameSettings.keyBindSprint.getKeyCode();
        boolean physicalDown = isPhysicalKeyDown(keyCode);

        if (mc.currentScreen == null && physicalDown && !lastKeyDown) {
            sprintToggled = !sprintToggled;
        }
        lastKeyDown = physicalDown;

        if (sprintToggled && mc.currentScreen == null) {
            KeyBinding.setKeyBindState(keyCode, true);
        } else if (!physicalDown) {
            KeyBinding.setKeyBindState(keyCode, false);
        }
    }

    private boolean isPhysicalKeyDown(int keyCode) {
        if (keyCode == 0) {
            return false;
        }
        if (keyCode < 0) {
            int btn = keyCode + 100;
            return btn >= 0 && btn < Mouse.getButtonCount() && Mouse.isButtonDown(btn);
        }
        return Keyboard.isKeyDown(keyCode);
    }

    private String getPartOne(ModuleConfig cfg) {
        String label = cfg.getExtra("labelText", "[Sprinting");
        return label != null ? label : "[Sprinting";
    }

    private String getPartTwo(ModuleConfig cfg, boolean editMode) {
        if (!sprintToggled && !editMode) {
            return " (Off)]";
        }
        String state = cfg.getExtra("stateText", " (Toggled)]");
        return state != null ? state : " (Toggled)]";
    }

    @Override
    protected boolean drawsDefaultFrame() {
        return false;
    }

    @Override
    public boolean supportsLabelToggle() {
        return false;
    }

    @Override
    public boolean supportsBrackets() {
        return false;
    }

    @Override
    public float getBaseWidth() {
        ModuleConfig cfg = getConfig();
        float pad = getPadding(cfg, 6.0f);
        boolean split = cfg.getExtraBool("splitEnabled", false);
        boolean stacked = split && "stacked".equalsIgnoreCase(cfg.getExtra("splitLayout", "inline"));
        String p1 = getPartOne(cfg);
        String p2 = getPartTwo(cfg, true);

        if (stacked) {
            return Math.max(54.0f, Math.max(textWidth(p1), textWidth(p2)) + pad * 2.0f);
        }
        float extraGap = split ? 3.0f : 0.0f;
        return Math.max(64.0f, textWidth(p1) + textWidth(p2) + extraGap + pad * 2.0f);
    }

    @Override
    public float getBaseHeight() {
        ModuleConfig cfg = getConfig();
        float padY = Math.max(2.0f, getPadding(cfg, 5.0f) - 1.0f);
        boolean split = cfg.getExtraBool("splitEnabled", false);
        boolean stacked = split && "stacked".equalsIgnoreCase(cfg.getExtra("splitLayout", "inline"));
        float fh = textHeight();
        if (stacked) {
            return padY * 2.0f + fh * 2.0f + 2.0f;
        }
        return fh + padY * 2.0f;
    }

    @Override
    protected void renderContent(ModuleConfig cfg, boolean editMode) {
        if (!editMode && !cfg.getExtraBool("showText", true)) {
            return;
        }

        float w = getBaseWidth();
        float h = getBaseHeight();
        drawContinuousFrame(cfg, w, h, true);

        float pad = getPadding(cfg, 6.0f);
        float padY = Math.max(2.0f, getPadding(cfg, 5.0f) - 1.0f);
        String p1 = getPartOne(cfg);
        String p2 = getPartTwo(cfg, editMode);
        boolean split = cfg.getExtraBool("splitEnabled", false);
        boolean stacked = split && "stacked".equalsIgnoreCase(cfg.getExtra("splitLayout", "inline"));

        int fg = resolveTextColor(cfg);
        int stateColor = split
                ? UiDrawHelper.parseHexColor(cfg.getExtra("stateColor", "#76C945"), 0xFF76C945)
                : fg;

        if (!sprintToggled && !editMode) {
            stateColor = 0xFF9BA89B;
        }

        if (stacked) {
            drawModuleText(cfg, p1, pad, padY, fg);
            drawModuleText(cfg, p2.trim(), pad, padY + textHeight() + 2.0f, stateColor);
        } else if (split) {
            drawModuleText(cfg, p1, pad, padY, fg);
            float p1W = textWidth(p1);
            drawModuleText(cfg, p2, pad + p1W + 2.0f, padY, stateColor);
        } else {
            drawModuleText(cfg, p1 + p2, pad, padY, fg);
        }
    }
}
