package com.pearhub.ui;

import com.pearhub.core.PearHub;
import com.pearhub.core.ProfileManager;
import com.pearhub.core.ThemeManager;
import com.pearhub.core.config.CrosshairConfig;
import com.pearhub.core.config.CustomTextConfig;
import com.pearhub.core.config.FontConfig;
import com.pearhub.core.config.FpsNetworkConfig;
import com.pearhub.core.config.ModuleConfig;
import com.pearhub.core.config.PearHubProfile;
import com.pearhub.core.input.RawInputManager;
import com.pearhub.font.FontManager;
import com.pearhub.hud.HUDManager;
import com.pearhub.hud.HUDModule;
import net.minecraft.client.gui.GuiScreen;
import org.lwjgl.input.Mouse;
import org.lwjgl.opengl.GL11;

import java.util.List;
import java.util.UUID;

/**
 * Main PearHub in-game configuration screen (opened with Right Shift).
 * Minimalist rounded dark/light UI with bitten-pear left sidebar and 6 tabs:
 * HUD, Crosshair, Textos, Fuentes, FPS & Red, Perfiles.
 */
public class PearHubMainScreen extends GuiScreen {

    private enum Tab {
        HUD("HUD"),
        CROSSHAIR("Crosshair"),
        TEXTOS("Textos"),
        FUENTES("Fuentes"),
        FPS_RED("FPS & Red"),
        PERFILES("Perfiles");

        final String label;

        Tab(String label) {
            this.label = label;
        }
    }

    private static final int WINDOW_W = 520;
    private static final int WINDOW_H = 330;
    private static final int SIDEBAR_W = 128;

    private static final int[] COLOR_SWATCHES = new int[] {
            0xFFF4F7F4, 0xFF76C945, 0xFF5CE65C, 0xFF56CCF2,
            0xFFF2C94C, 0xFFEB5757, 0xFFBB6BD9, 0xFF121512
    };

    private Tab activeTab = Tab.HUD;
    private float scrollOffset = 0.0f;
    private float maxScroll = 0.0f;

    // Active selections for sub-editors
    private String selectedModuleId = "fps";
    private String editingModuleId = null;
    private String selectedTextId = null;
    private int lastClickButton = 0;

    private static final int[] BG_SWATCHES = new int[] {
            0x000E110E, 0x00161B16, 0x00000000, 0x00122014,
            0x001E251E, 0x00241A1A, 0x001A1E2A, 0x00FFFFFF
    };
    private static final String[] CROSSHAIR_STYLE_IDS = new String[] { "CROSS", "DOT", "CIRCLE", "SQUARE", "TSHAPE", "CUSTOM" };
    private static final String[] CROSSHAIR_STYLE_LABELS = new String[] { "Cruz", "Punto", "Circulo", "Cuad.", "T-Shape", "Pintor" };

    // Text inputs
    private UiTextField toggleSprintPart1Field;
    private UiTextField toggleSprintPart2Field;
    private UiTextField customTextBodyField;
    private UiTextField customTextColorField;
    private UiTextField profileNameField;

    // Active slider drag identifier
    private String draggingSliderId = null;
    private float draggingSliderX = 0.0f;
    private float draggingSliderW = 100.0f;

    private String statusBanner = "";

    private static final long TOOLTIP_DELAY_MS = 280L;
    private String frameTooltipKey = null;
    private String frameTooltipText = null;
    private String hoveredTooltipKey = null;
    private long tooltipHoverStartMs = 0L;
    private boolean pointerInsideContent = false;

    @Override
    public boolean doesGuiPauseGame() {
        return false;
    }

    private PearHubProfile getProfile() {
        return PearHub.getInstance().getProfileManager().getActiveProfile();
    }

    private ThemeManager getTheme() {
        return PearHub.getInstance().getThemeManager();
    }

    @Override
    public void initGui() {
        super.initGui();
        toggleSprintPart1Field = new UiTextField(0, 0, 120, 18, "[Sprinting");
        toggleSprintPart1Field.setMaxLength(32);

        toggleSprintPart2Field = new UiTextField(0, 0, 120, 18, " (Toggled)]");
        toggleSprintPart2Field.setMaxLength(32);

        customTextBodyField = new UiTextField(0, 0, 180, 18, "Texto personalizado...");
        customTextBodyField.setMaxLength(48);

        customTextColorField = new UiTextField(0, 0, 82, 18, "#F4F7F4");
        customTextColorField.setMaxLength(7);

        profileNameField = new UiTextField(0, 0, 150, 18, "Nombre del perfil...");
        profileNameField.setMaxLength(24);

        syncFieldsFromProfile();
    }

    private void syncFieldsFromProfile() {
        PearHubProfile profile = getProfile();
        if (profile == null) {
            return;
        }
        HUDModule tsMod = HUDManager.getInstance().getModule("togglesprint");
        if (tsMod != null) {
            ModuleConfig tsCfg = tsMod.getConfig();
            toggleSprintPart1Field.setText(tsCfg.getExtra("labelText", "[Sprinting"));
            toggleSprintPart2Field.setText(tsCfg.getExtra("stateText", " (Toggled)]"));
        }
        CustomTextConfig sel = findSelectedCustomText(profile);
        if (sel != null) {
            customTextBodyField.setText(sel.text);
            customTextColorField.setText(UiDrawHelper.formatHexRgb(sel.textColor));
        }
    }

    @Override
    public void updateScreen() {
        super.updateScreen();
        if (toggleSprintPart1Field != null) toggleSprintPart1Field.tick();
        if (toggleSprintPart2Field != null) toggleSprintPart2Field.tick();
        if (customTextBodyField != null) customTextBodyField.tick();
        if (customTextColorField != null) customTextColorField.tick();
        if (profileNameField != null) profileNameField.tick();
    }

    private float computeUiScale() {
        float availW = Math.max(160.0f, width - 16.0f);
        float availH = Math.max(120.0f, height - 16.0f);
        float sx = availW / WINDOW_W;
        float sy = availH / WINDOW_H;
        return Math.max(0.45f, Math.min(1.0f, Math.min(sx, sy)));
    }

    private float getOriginX(float scale) {
        return (width - WINDOW_W * scale) * 0.5f;
    }

    private float getOriginY(float scale) {
        return (height - WINDOW_H * scale) * 0.5f;
    }

    private int toLocalX(int screenX, float scale) {
        return Math.round((screenX - getOriginX(scale)) / scale);
    }

    private int toLocalY(int screenY, float scale) {
        return Math.round((screenY - getOriginY(scale)) / scale);
    }

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        ThemeManager theme = getTheme();
        PearHubProfile profile = getProfile();
        FontManager fm = FontManager.getInstance();

        UiDrawHelper.drawRect(0.0f, 0.0f, width, height, theme.getOverlayBackdrop());

        float scale = computeUiScale();
        float ox = getOriginX(scale);
        float oy = getOriginY(scale);
        int lmx = toLocalX(mouseX, scale);
        int lmy = toLocalY(mouseY, scale);

        float wx = 0.0f;
        float wy = 0.0f;

        GL11.glPushMatrix();
        try {
            GL11.glTranslatef(ox, oy, 0.0f);
            GL11.glScalef(scale, scale, 1.0f);

            UiDrawHelper.drawDropShadow(wx, wy, WINDOW_W, WINDOW_H, 10.0f);
            UiDrawHelper.drawRoundedRect(wx, wy, WINDOW_W, WINDOW_H, 10.0f, theme.getBackground());
            UiDrawHelper.drawRoundedBorder(wx, wy, WINDOW_W, WINDOW_H, 10.0f, 1.0f, theme.getBorder());

            drawSidebar(wx, wy, lmx, lmy, theme, fm);

            float contentX = wx + SIDEBAR_W + 14.0f;
            float contentY = wy + 42.0f;
            float contentW = WINDOW_W - SIDEBAR_W - 28.0f;
            float contentH = WINDOW_H - 54.0f;

            // Top header inside content pane
            String headerTitle = (activeTab == Tab.HUD && editingModuleId != null)
                    ? ("Ajustes: " + (HUDManager.getInstance().getModule(editingModuleId) != null
                    ? HUDManager.getInstance().getModule(editingModuleId).getDisplayName() : editingModuleId))
                    : activeTab.label;
            fm.drawString(headerTitle, contentX, wy + 15.0f, theme.getTextPrimary(), false);

            // Quick "Editor HUD" button in header
            float hudBtnW = 92.0f;
            float hudBtnX = wx + WINDOW_W - hudBtnW - 14.0f;
            UiDrawHelper.drawButton(hudBtnX, wy + 10.0f, hudBtnW, 20.0f, "Editor HUD", true,
                    UiDrawHelper.isHovered(lmx, lmy, hudBtnX, wy + 10.0f, hudBtnW, 20.0f), theme);

            // Subtle separator line
            UiDrawHelper.drawRect(contentX, wy + 36.0f, contentW, 1.0f, theme.getBorder());

            // Scrollable clipped content area (scissor expects screen coordinates)
            frameTooltipKey = null;
            frameTooltipText = null;
            pointerInsideContent = UiDrawHelper.isHovered(lmx, lmy, contentX, contentY, contentW, contentH);
            UiDrawHelper.beginScissorFloat(
                    ox + (contentX - 2.0f) * scale,
                    oy + contentY * scale,
                    (contentW + 4.0f) * scale,
                    contentH * scale
            );

            float drawY = contentY - scrollOffset;
            float totalContentH = 0.0f;
            switch (activeTab) {
                case HUD:
                    totalContentH = renderHudTab(contentX, drawY, contentW, lmx, lmy, theme, fm, false);
                    break;
                case CROSSHAIR:
                    totalContentH = renderCrosshairTab(contentX, drawY, contentW, lmx, lmy, theme, fm, false);
                    break;
                case TEXTOS:
                    totalContentH = renderTextosTab(contentX, drawY, contentW, lmx, lmy, theme, fm, profile, false);
                    break;
                case FUENTES:
                    totalContentH = renderFuentesTab(contentX, drawY, contentW, lmx, lmy, theme, fm, profile, false);
                    break;
                case FPS_RED:
                    totalContentH = renderFpsNetworkTab(contentX, drawY, contentW, lmx, lmy, theme, fm, profile, false);
                    break;
                case PERFILES:
                    totalContentH = renderPerfilesTab(contentX, drawY, contentW, lmx, lmy, theme, fm, profile, false);
                    break;
            }

            UiDrawHelper.endScissor();

            maxScroll = Math.max(0.0f, totalContentH - contentH + 12.0f);
            if (scrollOffset > maxScroll) {
                scrollOffset = maxScroll;
            }

            // Scrollbar thumb when scrollable
            if (maxScroll > 0.0f) {
                float barX = wx + WINDOW_W - 7.0f;
                float thumbH = Math.max(24.0f, contentH * (contentH / (totalContentH + 12.0f)));
                float thumbY = contentY + (contentH - thumbH) * (scrollOffset / maxScroll);
                UiDrawHelper.drawRoundedRect(barX, thumbY, 3.0f, thumbH, 1.5f, theme.getBorder());
            }

            if (!statusBanner.isEmpty()) {
                fm.drawString(statusBanner, contentX, wy + WINDOW_H - 12.0f, theme.getAccent(), false);
            }
        } finally {
            GL11.glPopMatrix();
        }

        if (frameTooltipKey == null || frameTooltipText == null) {
            hoveredTooltipKey = null;
            tooltipHoverStartMs = 0L;
        } else {
            long now = System.currentTimeMillis();
            if (!frameTooltipKey.equals(hoveredTooltipKey)) {
                hoveredTooltipKey = frameTooltipKey;
                tooltipHoverStartMs = now;
            } else if ((now - tooltipHoverStartMs) >= TOOLTIP_DELAY_MS) {
                UiDrawHelper.drawTooltip(frameTooltipText, mouseX, mouseY, width, height, theme);
            }
        }
    }

    private void queueTooltip(String key, String text) {
        if (pointerInsideContent && key != null && text != null && !text.isEmpty()) {
            frameTooltipKey = key;
            frameTooltipText = text;
        }
    }

    private void drawSidebar(float wx, float wy, int mouseX, int mouseY, ThemeManager theme, FontManager fm) {
        UiDrawHelper.drawRoundedRect(wx + 1.0f, wy + 1.0f, SIDEBAR_W - 1.0f, WINDOW_H - 2.0f, 9.0f, theme.getSurface());
        UiDrawHelper.drawRect(wx + SIDEBAR_W, wy + 1.0f, 1.0f, WINDOW_H - 2.0f, theme.getBorder());

        // Brand header with bitten pear logo
        UiDrawHelper.drawPearLogo(wx + 14.0f, wy + 14.0f, 24.0f);
        fm.drawString("PearHub", wx + 43.0f, wy + 17.0f, theme.getTextPrimary(), false);
        fm.drawString("1.7.10", wx + 43.0f, wy + 29.0f, theme.getAccent(), false);

        // Navigation tabs
        Tab[] tabs = Tab.values();
        float ty = wy + 56.0f;
        for (int i = 0; i < tabs.length; i++) {
            Tab tab = tabs[i];
            boolean selected = (tab == activeTab);
            boolean hov = UiDrawHelper.isHovered(mouseX, mouseY, wx + 10.0f, ty, SIDEBAR_W - 20.0f, 24.0f);
            if (selected) {
                UiDrawHelper.drawRoundedRect(wx + 10.0f, ty, SIDEBAR_W - 20.0f, 24.0f, 5.0f, theme.getSurfaceElevated());
                UiDrawHelper.drawRoundedRect(wx + 10.0f, ty + 5.0f, 3.0f, 14.0f, 1.5f, theme.getAccent());
            } else if (hov) {
                UiDrawHelper.drawRoundedRect(wx + 10.0f, ty, SIDEBAR_W - 20.0f, 24.0f, 5.0f,
                        UiDrawHelper.withAlpha(theme.getSurfaceElevated(), 140));
            }
            int color = selected ? theme.getAccent() : (hov ? theme.getTextPrimary() : theme.getTextMuted());
            fm.drawString(tab.label, wx + 20.0f, ty + 7.5f, color, false);
            ty += 28.0f;
        }

        // Theme switch (Modo Noche / Modo Dia) at bottom of sidebar
        float themeY = wy + WINDOW_H - 54.0f;
        String themeText = theme.isDark() ? "Modo Noche" : "Modo Dia";
        fm.drawString(themeText, wx + 14.0f, themeY + 3.0f, theme.getTextMuted(), false);
        UiDrawHelper.drawToggleSwitch(wx + SIDEBAR_W - 40.0f, themeY + 1.0f, 28.0f, 13.0f, !theme.isDark(),
                UiDrawHelper.isHovered(mouseX, mouseY, wx + SIDEBAR_W - 40.0f, themeY + 1.0f, 28.0f, 13.0f), theme);

        // Close & save button
        float closeY = wy + WINDOW_H - 30.0f;
        UiDrawHelper.drawButton(wx + 12.0f, closeY, SIDEBAR_W - 24.0f, 19.0f, "Guardar y Cerrar", false,
                UiDrawHelper.isHovered(mouseX, mouseY, wx + 12.0f, closeY, SIDEBAR_W - 24.0f, 19.0f), theme);
    }

    // ==================== TAB 1: HUD ====================

    private void drawGearIcon(float cx, float cy, int color) {
        UiDrawHelper.drawRoundedBorder(cx - 4.0f, cy - 4.0f, 8.0f, 8.0f, 4.0f, 1.3f, color);
        UiDrawHelper.drawRect(cx - 1.0f, cy - 5.5f, 2.0f, 1.8f, color);
        UiDrawHelper.drawRect(cx - 1.0f, cy + 3.7f, 2.0f, 1.8f, color);
        UiDrawHelper.drawRect(cx - 5.5f, cy - 1.0f, 1.8f, 2.0f, color);
        UiDrawHelper.drawRect(cx + 3.7f, cy - 1.0f, 1.8f, 2.0f, color);
        UiDrawHelper.drawRoundedRect(cx - 1.4f, cy - 1.4f, 2.8f, 2.8f, 1.4f, color);
    }

    private float renderHudTab(float x, float y, float w, int mx, int my, ThemeManager theme, FontManager fm, boolean handleClick) {
        if (editingModuleId != null) {
            HUDModule editing = HUDManager.getInstance().getModule(editingModuleId);
            if (editing != null) {
                return renderModuleSettingsPanel(editing, x, y, w, mx, my, theme, fm, handleClick);
            }
            editingModuleId = null;
        }

        float startY = y;
        List<HUDModule> modules = HUDManager.getInstance().getModules();
        FontConfig globalFont = getProfile().font;
        String currentGlobalFont = (globalFont.selectedFont == null || globalFont.selectedFont.trim().isEmpty())
                ? FontManager.VANILLA_FONT : globalFont.selectedFont.trim();
        List<String> globalFontOptions = FontManager.getInstance().getAvailableFontNames();

        // Compact global HUD font selector bar
        float barH = 22.0f;
        float prevBtnX = x + 84.0f;
        float pillX = prevBtnX + 22.0f;
        float pillW = Math.min(130.0f, w - 134.0f);
        float nextBtnX = pillX + pillW + 4.0f;
        if (handleClick) {
            if (lastClickButton == 0 && UiDrawHelper.isHovered(mx, my, prevBtnX, y + 2.0f, 18.0f, 18.0f)) {
                globalFont.selectedFont = cycleOption(globalFontOptions, currentGlobalFont, -1);
                FontManager.getInstance().markDirty();
                statusBanner = "Fuente HUD: " + globalFont.selectedFont;
                return 0.0f;
            }
            if (lastClickButton == 0 && UiDrawHelper.isHovered(mx, my, nextBtnX, y + 2.0f, 18.0f, 18.0f)) {
                globalFont.selectedFont = cycleOption(globalFontOptions, currentGlobalFont, 1);
                FontManager.getInstance().markDirty();
                statusBanner = "Fuente HUD: " + globalFont.selectedFont;
                return 0.0f;
            }
            if (lastClickButton == 0 && UiDrawHelper.isHovered(mx, my, pillX, y + 2.0f, pillW, 18.0f)) {
                activeTab = Tab.FUENTES;
                scrollOffset = 0.0f;
                return 0.0f;
            }
        } else {
            UiDrawHelper.drawRoundedRect(x, y, w, barH, 5.0f, theme.getSurface());
            UiDrawHelper.drawRoundedBorder(x, y, w, barH, 5.0f, 1.0f, theme.getBorder());
            fm.drawString("Fuente HUD:", x + 10.0f, y + 7.0f, theme.getTextMuted(), false);
            UiDrawHelper.drawButton(prevBtnX, y + 2.0f, 18.0f, 18.0f, "<", false,
                    UiDrawHelper.isHovered(mx, my, prevBtnX, y + 2.0f, 18.0f, 18.0f), theme);
            UiDrawHelper.drawButton(pillX, y + 2.0f, pillW, 18.0f, currentGlobalFont, false,
                    UiDrawHelper.isHovered(mx, my, pillX, y + 2.0f, pillW, 18.0f), theme);
            UiDrawHelper.drawButton(nextBtnX, y + 2.0f, 18.0f, 18.0f, ">", false,
                    UiDrawHelper.isHovered(mx, my, nextBtnX, y + 2.0f, 18.0f, 18.0f), theme);
            fm.drawString("Ver todas", nextBtnX + 26.0f, y + 7.0f, theme.getAccent(), false);
        }
        y += barH + 6.0f;

        // Hint line
        if (!handleClick) {
            fm.drawString("Clic derecho o icono de engranaje para configurar cada mod", x, y, theme.getTextMuted(), false);
        }
        y += 14.0f;

        // 2-column grid of compact module cards with individual gear button
        float gap = 8.0f;
        float cardW = (w - gap) * 0.5f;
        float cardH = 40.0f;

        for (int i = 0; i < modules.size(); i++) {
            HUDModule m = modules.get(i);
            int col = i % 2;
            int row = i / 2;
            float cx = x + col * (cardW + gap);
            float cy = y + row * (cardH + 6.0f);
            boolean selected = m.getId().equals(selectedModuleId);
            boolean hov = UiDrawHelper.isHovered(mx, my, cx, cy, cardW, cardH);

            float swX = cx + cardW - 35.0f;
            float swY = cy + 13.0f;
            float gearX = swX - 22.0f;
            float gearY = cy + 11.0f;
            boolean gearHov = UiDrawHelper.isHovered(mx, my, gearX, gearY, 18.0f, 18.0f);

            if (handleClick) {
                if (lastClickButton == 1 && hov) {
                    selectedModuleId = m.getId();
                    editingModuleId = m.getId();
                    scrollOffset = 0.0f;
                    statusBanner = "";
                    syncFieldsFromProfile();
                    return 0.0f;
                }
                if (lastClickButton == 0 && gearHov) {
                    selectedModuleId = m.getId();
                    editingModuleId = m.getId();
                    scrollOffset = 0.0f;
                    statusBanner = "";
                    syncFieldsFromProfile();
                    return 0.0f;
                }
                if (lastClickButton == 0 && UiDrawHelper.isHovered(mx, my, swX - 2.0f, swY - 2.0f, 32.0f, 18.0f)) {
                    m.setEnabled(!m.isEnabled());
                    return 0.0f;
                }
                if (lastClickButton == 0 && hov) {
                    selectedModuleId = m.getId();
                    syncFieldsFromProfile();
                    return 0.0f;
                }
            } else {
                UiDrawHelper.drawRoundedRect(cx, cy, cardW, cardH, 6.0f, theme.getSurface());
                UiDrawHelper.drawRoundedBorder(cx, cy, cardW, cardH, 6.0f, 1.0f,
                        selected ? theme.getAccent() : (hov ? theme.getTextMuted() : theme.getBorder()));
                fm.drawString(m.getDisplayName(), cx + 10.0f, cy + 9.0f, theme.getTextPrimary(), false);
                String sub = m.isEnabled() ? String.format("Activo  %.2fx", m.getScale()) : "Desactivado";
                fm.drawString(sub, cx + 10.0f, cy + 22.0f, m.isEnabled() ? theme.getAccent() : theme.getTextMuted(), false);

                UiDrawHelper.drawRoundedRect(gearX, gearY, 18.0f, 18.0f, 4.0f,
                        gearHov ? theme.getSurfaceElevated() : UiDrawHelper.withAlpha(theme.getBackground(), 120));
                drawGearIcon(gearX + 9.0f, gearY + 9.0f, gearHov ? theme.getAccent() : theme.getTextMuted());

                UiDrawHelper.drawToggleSwitch(swX, swY, 27.0f, 14.0f, m.isEnabled(),
                        UiDrawHelper.isHovered(mx, my, swX, swY, 27.0f, 14.0f), theme);
                if (hov) {
                    queueTooltip("mod_card_" + m.getId(),
                            m.getDisplayName() + "\n" + m.getDescription() + " Clic derecho o engranaje para configurar.");
                }
            }
        }

        int rows = (modules.size() + 1) / 2;
        y += rows * (cardH + 6.0f) + 8.0f;
        return y - startY;
    }

    private float renderModuleSettingsPanel(HUDModule sel, float x, float y, float w, int mx, int my,
                                            ThemeManager theme, FontManager fm, boolean handleClick) {
        float startY = y;
        ModuleConfig cfg = sel.getConfig();
        float halfW = (w - 28.0f) * 0.5f;

        // Toolbar: Back + Reset
        if (handleClick) {
            if (UiDrawHelper.isHovered(mx, my, x, y, 74.0f, 20.0f)) {
                editingModuleId = null;
                scrollOffset = 0.0f;
                statusBanner = "";
                return 0.0f;
            }
            if (UiDrawHelper.isHovered(mx, my, x + w - 92.0f, y, 92.0f, 20.0f)) {
                sel.resetToDefaults();
                syncFieldsFromProfile();
                statusBanner = "Ajustes reseteados: " + sel.getDisplayName();
                return 0.0f;
            }
        } else {
            UiDrawHelper.drawButton(x, y, 74.0f, 20.0f, "< Volver", false,
                    UiDrawHelper.isHovered(mx, my, x, y, 74.0f, 20.0f), theme);
            fm.drawString(sel.getDescription(), x + 82.0f, y + 6.0f, theme.getTextMuted(), false);
            UiDrawHelper.drawButton(x + w - 92.0f, y, 92.0f, 20.0f, "Resetear", false,
                    UiDrawHelper.isHovered(mx, my, x + w - 92.0f, y, 92.0f, 20.0f), theme);
        }
        y += 28.0f;

        // Card 1: General styling (only options supported by this module)
        boolean showLabelOpt = sel.supportsLabelToggle();
        boolean showBracketsOpt = sel.supportsBrackets();
        boolean showPaddingOpt = sel.supportsPadding();
        boolean hasFormatRow = showLabelOpt || showBracketsOpt;
        float card1H = hasFormatRow ? 200.0f : 181.0f;
        if (!handleClick) {
            UiDrawHelper.drawRoundedRect(x, y, w, card1H, 6.0f, theme.getSurface());
            UiDrawHelper.drawRoundedBorder(x, y, w, card1H, 6.0f, 1.0f, theme.getBorder());
            fm.drawString("General", x + 10.0f, y + 7.0f, theme.getAccent(), false);
        }

        float iy = y + 22.0f;
        if (drawOrClickToggle(x + 10.0f, iy, halfW, "Activado", sel.isEnabled(), mx, my, theme, fm, handleClick)) {
            sel.setEnabled(!sel.isEnabled());
            return 0.0f;
        }
        boolean textShadow = cfg.getExtraBool("textShadow", true);
        if (drawOrClickToggle(x + 18.0f + halfW, iy, halfW, "Sombra de texto", textShadow, mx, my, theme, fm, handleClick)) {
            cfg.setExtra("textShadow", String.valueOf(!textShadow));
            return 0.0f;
        }
        iy += 19.0f;

        // Scale slider
        float slX = x + 98.0f;
        float slW = w - 112.0f;
        if (handleClick) {
            if (UiDrawHelper.isHovered(mx, my, slX - 4.0f, iy - 2.0f, slW + 8.0f, 15.0f)) {
                startSliderDrag("mod_scale", slX, slW, mx);
                return 0.0f;
            }
        } else {
            fm.drawString(String.format("Escala: %.2fx", sel.getScale()), x + 10.0f, iy + 2.0f, theme.getTextMuted(), false);
            UiDrawHelper.drawSlider(slX, iy, slW, 11.0f, (sel.getScale() - 0.5f) / 2.5f,
                    UiDrawHelper.isHovered(mx, my, slX, iy, slW, 11.0f), theme);
        }
        iy += 19.0f;

        // Text color + Chroma toggle
        boolean chroma = cfg.getExtraBool("chroma", false);
        if (!handleClick) {
            fm.drawString("Color texto:", x + 10.0f, iy + 3.0f, theme.getTextMuted(), false);
        }
        for (int c = 0; c < COLOR_SWATCHES.length; c++) {
            float sx = x + 78.0f + c * 14.0f;
            if (handleClick) {
                if (UiDrawHelper.isHovered(mx, my, sx, iy + 2.0f, 12.0f, 12.0f)) {
                    cfg.textColor = COLOR_SWATCHES[c];
                    cfg.setExtra("chroma", "false");
                    return 0.0f;
                }
            } else {
                UiDrawHelper.drawRoundedRect(sx, iy + 2.0f, 12.0f, 12.0f, 2.5f, COLOR_SWATCHES[c]);
                if (!chroma && (cfg.textColor & 0xFFFFFF) == (COLOR_SWATCHES[c] & 0xFFFFFF)) {
                    UiDrawHelper.drawRoundedBorder(sx - 1.0f, iy + 1.0f, 14.0f, 14.0f, 3.0f, 1.0f, theme.getAccent());
                }
            }
        }
        if (drawOrClickToggle(x + 206.0f, iy, w - 216.0f, "Chroma RGB", chroma, mx, my, theme, fm, handleClick,
                "mod_chroma", "Ciclo de color arcoiris dinamico en el texto del modulo.")) {
            cfg.setExtra("chroma", String.valueOf(!chroma));
            return 0.0f;
        }
        iy += 19.0f;

        // Background toggle + swatches
        if (drawOrClickToggle(x + 10.0f, iy, 102.0f, "Fondo", cfg.showBackground, mx, my, theme, fm, handleClick)) {
            cfg.showBackground = !cfg.showBackground;
            return 0.0f;
        }
        int bgAlpha = (cfg.backgroundColor >>> 24) & 0xFF;
        for (int c = 0; c < BG_SWATCHES.length; c++) {
            float sx = x + 124.0f + c * 14.0f;
            int col = UiDrawHelper.withAlpha(BG_SWATCHES[c], 255);
            if (handleClick) {
                if (UiDrawHelper.isHovered(mx, my, sx, iy + 2.0f, 12.0f, 12.0f)) {
                    cfg.backgroundColor = UiDrawHelper.withAlpha(BG_SWATCHES[c], Math.max(25, bgAlpha));
                    return 0.0f;
                }
            } else {
                UiDrawHelper.drawRoundedRect(sx, iy + 2.0f, 12.0f, 12.0f, 2.5f, col);
                if ((cfg.backgroundColor & 0xFFFFFF) == (BG_SWATCHES[c] & 0xFFFFFF)) {
                    UiDrawHelper.drawRoundedBorder(sx - 1.0f, iy + 1.0f, 14.0f, 14.0f, 3.0f, 1.0f, theme.getAccent());
                }
            }
        }
        iy += 19.0f;

        // Background opacity slider
        if (handleClick) {
            if (UiDrawHelper.isHovered(mx, my, slX - 4.0f, iy - 2.0f, slW + 8.0f, 15.0f)) {
                startSliderDrag("mod_bg_alpha", slX, slW, mx);
                return 0.0f;
            }
        } else {
            fm.drawString("Opac. fondo: " + Math.round((bgAlpha / 255.0f) * 100.0f) + "%", x + 10.0f, iy + 2.0f, theme.getTextMuted(), false);
            UiDrawHelper.drawSlider(slX, iy, slW, 11.0f, bgAlpha / 255.0f,
                    UiDrawHelper.isHovered(mx, my, slX, iy, slW, 11.0f), theme);
        }
        iy += 19.0f;

        // Border toggle + swatches
        String borderLabel = sel.getBorderOptionLabel();
        String borderTip = "keystrokes".equals(sel.getId())
                ? "Dibuja el borde individualmente en cada tecla (W, A, S, D, LMB, RMB y Espacio)."
                : "Dibuja un contorno continuo alrededor de este modulo.";
        if (drawOrClickToggle(x + 10.0f, iy, 114.0f, borderLabel, cfg.showBorder, mx, my, theme, fm, handleClick,
                "mod_border_" + sel.getId(), borderTip)) {
            cfg.showBorder = !cfg.showBorder;
            return 0.0f;
        }
        for (int c = 0; c < COLOR_SWATCHES.length; c++) {
            float sx = x + 132.0f + c * 14.0f;
            if (handleClick) {
                if (UiDrawHelper.isHovered(mx, my, sx, iy + 2.0f, 12.0f, 12.0f)) {
                    cfg.borderColor = COLOR_SWATCHES[c];
                    return 0.0f;
                }
            } else {
                UiDrawHelper.drawRoundedRect(sx, iy + 2.0f, 12.0f, 12.0f, 2.5f, COLOR_SWATCHES[c]);
                if ((cfg.borderColor & 0xFFFFFF) == (COLOR_SWATCHES[c] & 0xFFFFFF)) {
                    UiDrawHelper.drawRoundedBorder(sx - 1.0f, iy + 1.0f, 14.0f, 14.0f, 3.0f, 1.0f, theme.getAccent());
                }
            }
        }
        iy += 19.0f;

        // Border thickness (+ Padding slider only for modules that support padding)
        float bTh = Math.max(1.0f, Math.min(3.0f, cfg.borderThickness));
        if (showPaddingOpt) {
            float miniLabel = 58.0f;
            float miniSlW = halfW - miniLabel - 4.0f;
            float padVal = 5.0f;
            try { padVal = Math.max(2.0f, Math.min(12.0f, Float.parseFloat(cfg.getExtra("padding", "5")))); }
            catch (NumberFormatException ignored) {}

            if (handleClick) {
                if (UiDrawHelper.isHovered(mx, my, x + 10.0f + miniLabel - 4.0f, iy - 2.0f, miniSlW + 8.0f, 15.0f)) {
                    startSliderDrag("mod_border_th", x + 10.0f + miniLabel, miniSlW, mx);
                    return 0.0f;
                }
                if (UiDrawHelper.isHovered(mx, my, x + 18.0f + halfW + miniLabel - 4.0f, iy - 2.0f, miniSlW + 8.0f, 15.0f)) {
                    startSliderDrag("mod_padding", x + 18.0f + halfW + miniLabel, miniSlW, mx);
                    return 0.0f;
                }
            } else {
                fm.drawString(String.format("Grosor: %.1f", bTh), x + 10.0f, iy + 2.0f, theme.getTextMuted(), false);
                UiDrawHelper.drawSlider(x + 10.0f + miniLabel, iy, miniSlW, 11.0f, (bTh - 1.0f) / 2.0f,
                        UiDrawHelper.isHovered(mx, my, x + 10.0f + miniLabel, iy, miniSlW, 11.0f), theme);

                fm.drawString("Pad: " + Math.round(padVal) + "px", x + 18.0f + halfW, iy + 2.0f, theme.getTextMuted(), false);
                UiDrawHelper.drawSlider(x + 18.0f + halfW + miniLabel, iy, miniSlW, 11.0f, (padVal - 2.0f) / 10.0f,
                        UiDrawHelper.isHovered(mx, my, x + 18.0f + halfW + miniLabel, iy, miniSlW, 11.0f), theme);
            }
        } else {
            if (handleClick) {
                if (UiDrawHelper.isHovered(mx, my, slX - 4.0f, iy - 2.0f, slW + 8.0f, 15.0f)) {
                    startSliderDrag("mod_border_th", slX, slW, mx);
                    return 0.0f;
                }
            } else {
                fm.drawString(String.format("Grosor borde: %.1f", bTh), x + 10.0f, iy + 2.0f, theme.getTextMuted(), false);
                UiDrawHelper.drawSlider(slX, iy, slW, 11.0f, (bTh - 1.0f) / 2.0f,
                        UiDrawHelper.isHovered(mx, my, slX, iy, slW, 11.0f), theme);
            }
        }
        iy += 19.0f;

        // Show label & Brackets toggles (rendered only when supported by the module)
        if (hasFormatRow) {
            if (showLabelOpt) {
                boolean showLabel = cfg.getExtraBool("showLabel", true);
                if (drawOrClickToggle(x + 10.0f, iy, showBracketsOpt ? halfW : (w - 20.0f), "Mostrar etiqueta", showLabel, mx, my, theme, fm, handleClick)) {
                    cfg.setExtra("showLabel", String.valueOf(!showLabel));
                    return 0.0f;
                }
            }
            if (showBracketsOpt) {
                boolean brackets = cfg.getExtraBool("brackets", false);
                float bx = showLabelOpt ? (x + 18.0f + halfW) : (x + 10.0f);
                float bw = showLabelOpt ? halfW : (w - 20.0f);
                if (drawOrClickToggle(bx, iy, bw, "Corchetes [ ]", brackets, mx, my, theme, fm, handleClick)) {
                    cfg.setExtra("brackets", String.valueOf(!brackets));
                    return 0.0f;
                }
            }
            iy += 20.0f;
        } else {
            iy += 1.0f;
        }

        // Per-module font selector
        List<String> modFontOptions = FontManager.getInstance().getModuleFontOptions();
        String curModFont = sel.getModuleFont(cfg);
        float mfPrevX = x + 78.0f;
        float mfPillX = mfPrevX + 22.0f;
        float mfPillW = w - 134.0f;
        float mfNextX = mfPillX + mfPillW + 4.0f;
        if (handleClick) {
            if (UiDrawHelper.isHovered(mx, my, mfPrevX, iy, 18.0f, 16.0f)) {
                cfg.setExtra("font", cycleOption(modFontOptions, curModFont, -1));
                return 0.0f;
            }
            if (UiDrawHelper.isHovered(mx, my, mfNextX, iy, 18.0f, 16.0f)) {
                cfg.setExtra("font", cycleOption(modFontOptions, curModFont, 1));
                return 0.0f;
            }
        } else {
            fm.drawString("Fuente:", x + 10.0f, iy + 4.0f, theme.getTextMuted(), false);
            UiDrawHelper.drawButton(mfPrevX, iy, 18.0f, 16.0f, "<", false,
                    UiDrawHelper.isHovered(mx, my, mfPrevX, iy, 18.0f, 16.0f), theme);
            UiDrawHelper.drawButton(mfPillX, iy, mfPillW, 16.0f, curModFont, false, false, theme);
            UiDrawHelper.drawButton(mfNextX, iy, 18.0f, 16.0f, ">", false,
                    UiDrawHelper.isHovered(mx, my, mfNextX, iy, 18.0f, 16.0f), theme);
        }

        y += card1H + 8.0f;

        // Card 2: Module-specific options
        String id = sel.getId();
        boolean hasSpecific = "coords".equals(id) || "cps".equals(id) || "armor".equals(id)
                || "scoreboard".equals(id) || "keystrokes".equals(id) || "potions".equals(id)
                || "togglesprint".equals(id) || "reach".equals(id) || "combo".equals(id)
                || "direction".equals(id);
        if (hasSpecific) {
            float specH = "togglesprint".equals(id) ? 104.0f
                    : ("armor".equals(id) || "keystrokes".equals(id) || "potions".equals(id)
                    || "reach".equals(id) || "combo".equals(id) ? 68.0f : 48.0f);
            if (!handleClick) {
                UiDrawHelper.drawRoundedRect(x, y, w, specH, 6.0f, theme.getSurface());
                UiDrawHelper.drawRoundedBorder(x, y, w, specH, 6.0f, 1.0f, theme.getBorder());
                fm.drawString("Opciones de " + sel.getDisplayName(), x + 10.0f, y + 7.0f, theme.getAccent(), false);
            }
            float sy = y + 23.0f;

            if ("coords".equals(id)) {
                boolean showBiome = cfg.getExtraBool("showBiome", true);
                if (drawOrClickToggle(x + 10.0f, sy, w - 20.0f, "Mostrar bioma actual", showBiome, mx, my, theme, fm, handleClick)) {
                    cfg.setExtra("showBiome", String.valueOf(!showBiome));
                    return 0.0f;
                }
            } else if ("cps".equals(id)) {
                boolean showRmb = cfg.getExtraBool("showRightClick", true);
                if (drawOrClickToggle(x + 10.0f, sy, w - 20.0f, "Mostrar clic derecho (LMB | RMB)", showRmb, mx, my, theme, fm, handleClick)) {
                    cfg.setExtra("showRightClick", String.valueOf(!showRmb));
                    return 0.0f;
                }
            } else if ("potions".equals(id)) {
                boolean showIcon = cfg.getExtraBool("showIcon", true);
                if (drawOrClickToggle(x + 10.0f, sy, halfW, "Mostrar icono", showIcon, mx, my, theme, fm, handleClick)) {
                    cfg.setExtra("showIcon", String.valueOf(!showIcon));
                    return 0.0f;
                }
                boolean showName = cfg.getExtraBool("showLabel", true);
                if (drawOrClickToggle(x + 18.0f + halfW, sy, halfW, "Mostrar nombre", showName, mx, my, theme, fm, handleClick)) {
                    cfg.setExtra("showLabel", String.valueOf(!showName));
                    return 0.0f;
                }
                sy += 20.0f;
                boolean showDur = cfg.getExtraBool("showDuration", true);
                if (drawOrClickToggle(x + 10.0f, sy, halfW, "Mostrar duracion", showDur, mx, my, theme, fm, handleClick)) {
                    cfg.setExtra("showDuration", String.valueOf(!showDur));
                    return 0.0f;
                }
            } else if ("scoreboard".equals(id)) {
                boolean hideRed = cfg.getExtraBool("hideRedNumbers", !cfg.getExtraBool("showNumbers", false));
                if (drawOrClickToggle(x + 10.0f, sy, w - 20.0f, "Ocultar numeros rojos de la derecha", hideRed, mx, my, theme, fm, handleClick)) {
                    boolean nextHide = !hideRed;
                    cfg.setExtra("hideRedNumbers", String.valueOf(nextHide));
                    cfg.setExtra("showNumbers", String.valueOf(!nextHide));
                    return 0.0f;
                }
            } else if ("armor".equals(id)) {
                boolean horiz = "horizontal".equalsIgnoreCase(cfg.getExtra("orientation", "vertical"));
                if (drawOrClickToggle(x + 10.0f, sy, halfW, "Orientacion horizontal", horiz, mx, my, theme, fm, handleClick)) {
                    cfg.setExtra("orientation", horiz ? "vertical" : "horizontal");
                    return 0.0f;
                }
                boolean showDur = cfg.getExtraBool("showDurability", true);
                if (drawOrClickToggle(x + 18.0f + halfW, sy, halfW, "Mostrar durabilidad", showDur, mx, my, theme, fm, handleClick)) {
                    cfg.setExtra("showDurability", String.valueOf(!showDur));
                    return 0.0f;
                }
                sy += 20.0f;
                boolean barMode = "bar".equalsIgnoreCase(cfg.getExtra("durabilityMode", "number"));
                if (drawOrClickToggle(x + 10.0f, sy, halfW, "Modo barra", barMode, mx, my, theme, fm, handleClick)) {
                    cfg.setExtra("durabilityMode", barMode ? "number" : "bar");
                    return 0.0f;
                }
                boolean held = cfg.getExtraBool("showHeldItem", true);
                if (drawOrClickToggle(x + 18.0f + halfW, sy, halfW, "Item en mano", held, mx, my, theme, fm, handleClick)) {
                    cfg.setExtra("showHeldItem", String.valueOf(!held));
                    return 0.0f;
                }
            } else if ("keystrokes".equals(id)) {
                boolean showMouse = cfg.getExtraBool("showMouseButtons", true);
                if (drawOrClickToggle(x + 10.0f, sy, halfW, "Botones LMB / RMB", showMouse, mx, my, theme, fm, handleClick)) {
                    cfg.setExtra("showMouseButtons", String.valueOf(!showMouse));
                    return 0.0f;
                }
                boolean showSpace = cfg.getExtraBool("showSpaceBar", true);
                if (drawOrClickToggle(x + 18.0f + halfW, sy, halfW, "Barra Espacio", showSpace, mx, my, theme, fm, handleClick)) {
                    cfg.setExtra("showSpaceBar", String.valueOf(!showSpace));
                    return 0.0f;
                }
                sy += 20.0f;
                boolean showCps = cfg.getExtraBool("showCpsInKeys", true);
                if (drawOrClickToggle(x + 10.0f, sy, halfW, "Mostrar CPS en raton", showCps, mx, my, theme, fm, handleClick)) {
                    cfg.setExtra("showCpsInKeys", String.valueOf(!showCps));
                    return 0.0f;
                }
                int pressedCol = UiDrawHelper.parseHexColor(cfg.getExtra("pressedColor", "#76C945"), 0xFF76C945);
                if (!handleClick) fm.drawString("Pulso:", x + 18.0f + halfW, sy + 2.0f, theme.getTextMuted(), false);
                for (int c = 0; c < 6; c++) {
                    float sx = x + 56.0f + halfW + c * 14.0f;
                    if (handleClick) {
                        if (UiDrawHelper.isHovered(mx, my, sx, sy + 1.0f, 12.0f, 12.0f)) {
                            cfg.setExtra("pressedColor", UiDrawHelper.formatHexRgb(COLOR_SWATCHES[c]));
                            return 0.0f;
                        }
                    } else {
                        UiDrawHelper.drawRoundedRect(sx, sy + 1.0f, 12.0f, 12.0f, 2.5f, COLOR_SWATCHES[c]);
                        if ((pressedCol & 0xFFFFFF) == (COLOR_SWATCHES[c] & 0xFFFFFF)) {
                            UiDrawHelper.drawRoundedBorder(sx - 1.0f, sy, 14.0f, 14.0f, 3.0f, 1.0f, theme.getAccent());
                        }
                    }
                }
            } else if ("togglesprint".equals(id)) {
                boolean showText = cfg.getExtraBool("showText", true);
                if (drawOrClickToggle(x + 10.0f, sy, halfW, "Mostrar texto HUD", showText, mx, my, theme, fm, handleClick)) {
                    cfg.setExtra("showText", String.valueOf(!showText));
                    return 0.0f;
                }
                boolean split = cfg.getExtraBool("splitEnabled", false);
                if (drawOrClickToggle(x + 18.0f + halfW, sy, halfW, "Dividir en 2 partes", split, mx, my, theme, fm, handleClick)) {
                    cfg.setExtra("splitEnabled", String.valueOf(!split));
                    return 0.0f;
                }
                sy += 19.0f;
                boolean stacked = "stacked".equalsIgnoreCase(cfg.getExtra("splitLayout", "inline"));
                if (drawOrClickToggle(x + 10.0f, sy, halfW, "En 2 lineas", stacked, mx, my, theme, fm, handleClick)) {
                    cfg.setExtra("splitLayout", stacked ? "inline" : "stacked");
                    return 0.0f;
                }
                sy += 19.0f;
                float fw = (w - 30.0f) * 0.5f;
                toggleSprintPart1Field.setBounds(x + 10.0f, sy + 11.0f, fw, 18.0f);
                toggleSprintPart2Field.setBounds(x + 20.0f + fw, sy + 11.0f, fw, 18.0f);
                if (handleClick) {
                    toggleSprintPart1Field.mouseClicked(mx, my, 0);
                    toggleSprintPart2Field.mouseClicked(mx, my, 0);
                } else {
                    fm.drawString("Parte 1 (Etiqueta):", x + 10.0f, sy, theme.getTextMuted(), false);
                    fm.drawString("Parte 2 (Estado):", x + 20.0f + fw, sy, theme.getTextMuted(), false);
                    toggleSprintPart1Field.draw(theme);
                    toggleSprintPart2Field.draw(theme);
                }
            } else if ("reach".equals(id)) {
                int dec = Math.max(1, Math.min(3, cfg.getExtraInt("decimals", 2)));
                if (!handleClick) {
                    fm.drawString("Decimales:", x + 10.0f, sy + 3.0f, theme.getTextMuted(), false);
                }
                for (int d = 1; d <= 3; d++) {
                    float bx = x + 70.0f + (d - 1) * 28.0f;
                    if (handleClick) {
                        if (UiDrawHelper.isHovered(mx, my, bx, sy - 1.0f, 24.0f, 16.0f)) {
                            cfg.setExtra("decimals", String.valueOf(d));
                            return 0.0f;
                        }
                    } else {
                        UiDrawHelper.drawButton(bx, sy - 1.0f, 24.0f, 16.0f, String.valueOf(d), dec == d,
                                UiDrawHelper.isHovered(mx, my, bx, sy - 1.0f, 24.0f, 16.0f), theme);
                    }
                }
                boolean autoHide = cfg.getExtraBool("autoHide", false);
                if (drawOrClickToggle(x + 18.0f + halfW, sy, halfW, "Ocultar al expirar", autoHide, mx, my, theme, fm, handleClick)) {
                    cfg.setExtra("autoHide", String.valueOf(!autoHide));
                    return 0.0f;
                }
                sy += 21.0f;
                int timeout = Math.max(1, Math.min(10, cfg.getExtraInt("timeoutSeconds", 3)));
                if (handleClick) {
                    if (UiDrawHelper.isHovered(mx, my, slX - 4.0f, sy - 2.0f, slW + 8.0f, 15.0f)) {
                        startSliderDrag("reach_timeout", slX, slW, mx);
                        return 0.0f;
                    }
                } else {
                    fm.drawString("Timeout: " + timeout + "s", x + 10.0f, sy + 2.0f, theme.getTextMuted(), false);
                    UiDrawHelper.drawSlider(slX, sy, slW, 11.0f, (timeout - 1.0f) / 9.0f,
                            UiDrawHelper.isHovered(mx, my, slX, sy, slW, 11.0f), theme);
                }
            } else if ("combo".equals(id)) {
                boolean autoHide = cfg.getExtraBool("autoHide", false);
                if (drawOrClickToggle(x + 10.0f, sy, w - 20.0f, "Ocultar cuando combo es 0", autoHide, mx, my, theme, fm, handleClick)) {
                    cfg.setExtra("autoHide", String.valueOf(!autoHide));
                    return 0.0f;
                }
                sy += 21.0f;
                int timeout = Math.max(2, Math.min(10, cfg.getExtraInt("timeoutSeconds", 4)));
                if (handleClick) {
                    if (UiDrawHelper.isHovered(mx, my, slX - 4.0f, sy - 2.0f, slW + 8.0f, 15.0f)) {
                        startSliderDrag("combo_timeout", slX, slW, mx);
                        return 0.0f;
                    }
                } else {
                    fm.drawString("Timeout: " + timeout + "s", x + 10.0f, sy + 2.0f, theme.getTextMuted(), false);
                    UiDrawHelper.drawSlider(slX, sy, slW, 11.0f, (timeout - 2.0f) / 8.0f,
                            UiDrawHelper.isHovered(mx, my, slX, sy, slW, 11.0f), theme);
                }
            } else if ("direction".equals(id)) {
                boolean barStyle = !"text".equalsIgnoreCase(cfg.getExtra("style", "bar"));
                if (drawOrClickToggle(x + 10.0f, sy, halfW, "Estilo brujula (barra)", barStyle, mx, my, theme, fm, handleClick)) {
                    cfg.setExtra("style", barStyle ? "text" : "bar");
                    return 0.0f;
                }
                boolean showDeg = cfg.getExtraBool("showDegrees", true);
                if (drawOrClickToggle(x + 18.0f + halfW, sy, halfW, "Mostrar grados", showDeg, mx, my, theme, fm, handleClick)) {
                    cfg.setExtra("showDegrees", String.valueOf(!showDeg));
                    return 0.0f;
                }
            }
            y += specH + 8.0f;
        }
        return y - startY;
    }

    // ==================== TAB 2: CROSSHAIR ====================

    private float renderCrosshairTab(float x, float y, float w, int mx, int my, ThemeManager theme, FontManager fm, boolean handleClick) {
        float startY = y;
        CrosshairConfig cfg = getProfile().crosshair;

        // Summary card with live preview + open painter CTA
        float cardH = 88.0f;
        if (!handleClick) {
            UiDrawHelper.drawRoundedRect(x, y, w, cardH, 6.0f, theme.getSurface());
            UiDrawHelper.drawRoundedBorder(x, y, w, cardH, 6.0f, 1.0f, theme.getBorder());

            float prev = 58.0f;
            UiDrawHelper.drawRoundedRect(x + 14.0f, y + 15.0f, prev, prev, 5.0f, 0xFF1A1F1A);
            UiDrawHelper.drawRect(x + 14.0f + prev * 0.5f, y + 15.0f, prev * 0.5f, prev, 0xFFDCE3DA);
            UiDrawHelper.drawRoundedBorder(x + 14.0f, y + 15.0f, prev, prev, 5.0f, 1.0f, theme.getBorder());
            HUDManager.getInstance().getCrosshairRenderer().renderAt(cfg, x + 14.0f + prev * 0.5f, y + 15.0f + prev * 0.5f, 1.5f);

            fm.drawString("Mirilla Personalizada", x + 86.0f, y + 16.0f, theme.getTextPrimary(), false);
            String meta = "Cuadricula " + cfg.gridSize + "x" + cfg.gridSize + "  |  Preset: "
                    + (cfg.activePreset != null && !cfg.activePreset.isEmpty() ? cfg.activePreset : "Personal");
            fm.drawString(meta, x + 86.0f, y + 30.0f, theme.getTextMuted(), false);
        }

        float btnX = x + 86.0f;
        float btnY = y + 50.0f;
        if (handleClick) {
            if (UiDrawHelper.isHovered(mx, my, btnX, btnY, 152.0f, 22.0f)) {
                mc.displayGuiScreen(new CrosshairPainterScreen(this));
                return 0.0f;
            }
        } else {
            UiDrawHelper.drawButton(btnX, btnY, 152.0f, 22.0f, "Abrir Pintor de Mirilla", true,
                    UiDrawHelper.isHovered(mx, my, btnX, btnY, 152.0f, 22.0f), theme);
        }

        y += cardH + 8.0f;

        // Quick style buttons inside Crosshair tab
        String curStyle = (cfg.style == null ? "CROSS" : cfg.style).toUpperCase();
        float styleGap = 4.0f;
        float styleW = (w - styleGap * (CROSSHAIR_STYLE_IDS.length - 1)) / CROSSHAIR_STYLE_IDS.length;
        for (int i = 0; i < CROSSHAIR_STYLE_IDS.length; i++) {
            float sx = x + i * (styleW + styleGap);
            if (handleClick) {
                if (UiDrawHelper.isHovered(mx, my, sx, y, styleW, 18.0f)) {
                    cfg.style = CROSSHAIR_STYLE_IDS[i];
                    return 0.0f;
                }
            } else {
                boolean sel = CROSSHAIR_STYLE_IDS[i].equals(curStyle);
                UiDrawHelper.drawButton(sx, y, styleW, 18.0f, CROSSHAIR_STYLE_LABELS[i], sel,
                        UiDrawHelper.isHovered(mx, my, sx, y, styleW, 18.0f), theme);
            }
        }
        y += 26.0f;

        if ("CUSTOM".equalsIgnoreCase(curStyle)) {
            if (!handleClick) {
                fm.drawString("Resolucion:", x, y + 4.0f, theme.getTextMuted(), false);
            }
            int[] sizes = new int[] { 16, 32, 64 };
            float rx = x + 70.0f;
            for (int i = 0; i < sizes.length; i++) {
                int sz = sizes[i];
                if (handleClick) {
                    if (UiDrawHelper.isHovered(mx, my, rx, y, 54.0f, 17.0f)) {
                        cfg.resize(sz);
                        statusBanner = "Cuadricula: " + sz + "x" + sz;
                        return 0.0f;
                    }
                } else {
                    UiDrawHelper.drawButton(rx, y, 54.0f, 17.0f, sz + "x" + sz, cfg.gridSize == sz,
                            UiDrawHelper.isHovered(mx, my, rx, y, 54.0f, 17.0f), theme);
                }
                rx += 58.0f;
            }
            y += 24.0f;
        }

        if (drawOrClickToggle(x, y, w, "Activar mirilla personalizada", cfg.enabled, mx, my, theme, fm, handleClick)) {
            cfg.enabled = !cfg.enabled;
            return 0.0f;
        }
        y += 22.0f;
        if (drawOrClickToggle(x, y, w, "Borde negro de 1px", cfg.outline, mx, my, theme, fm, handleClick)) {
            cfg.outline = !cfg.outline;
            return 0.0f;
        }
        y += 22.0f;
        if (drawOrClickToggle(x, y, w, "Ocultar dinamicamente en F5", cfg.dynamicHideInF5, mx, my, theme, fm, handleClick)) {
            cfg.dynamicHideInF5 = !cfg.dynamicHideInF5;
            return 0.0f;
        }
        y += 24.0f;

        float slX = x + 110.0f;
        float slW = w - 110.0f;
        if (handleClick) {
            if (UiDrawHelper.isHovered(mx, my, slX - 4.0f, y - 2.0f, slW + 8.0f, 16.0f)) {
                startSliderDrag("crosshair_opacity", slX, slW, mx);
                return 0.0f;
            }
        } else {
            fm.drawString("Opacidad: " + Math.round(cfg.opacity * 100.0f) + "%", x, y + 2.0f, theme.getTextMuted(), false);
            UiDrawHelper.drawSlider(slX, y, slW, 12.0f, cfg.opacity,
                    UiDrawHelper.isHovered(mx, my, slX, y, slW, 12.0f), theme);
        }
        y += 24.0f;

        return y - startY;
    }

    // ==================== TAB 3: TEXTOS ====================

    private float renderTextosTab(float x, float y, float w, int mx, int my, ThemeManager theme, FontManager fm,
                                  PearHubProfile profile, boolean handleClick) {
        float startY = y;

        // Top action bar: "+ Añadir Texto"
        if (handleClick) {
            if (UiDrawHelper.isHovered(mx, my, x, y, 114.0f, 20.0f)) {
                CustomTextConfig created = new CustomTextConfig();
                created.id = "txt_" + UUID.randomUUID().toString().substring(0, 6);
                created.text = "PearHub";
                created.enabled = true;
                created.x = 120.0f;
                created.y = 40.0f + (profile.customTexts.size() * 20.0f);
                created.scale = 1.0f;
                created.textColor = 0xFFF4F7F4;
                created.backgroundColor = 0xAA0E110E;
                created.showBackground = true;
                created.showBorder = false;
                created.borderColor = 0xFF76C945;
                profile.customTexts.add(created);
                selectedTextId = created.id;
                syncFieldsFromProfile();
                statusBanner = "Texto personalizado creado";
                return 0.0f;
            }
        } else {
            UiDrawHelper.drawButton(x, y, 114.0f, 20.0f, "+ Anadir Texto", true,
                    UiDrawHelper.isHovered(mx, my, x, y, 114.0f, 20.0f), theme);
            fm.drawString("Widgets activos: " + profile.customTexts.size(), x + 124.0f, y + 6.0f, theme.getTextMuted(), false);
        }
        y += 28.0f;

        if (profile.customTexts.isEmpty()) {
            if (!handleClick) {
                UiDrawHelper.drawRoundedRect(x, y, w, 44.0f, 6.0f, theme.getSurface());
                UiDrawHelper.drawRoundedBorder(x, y, w, 44.0f, 6.0f, 1.0f, theme.getBorder());
                fm.drawCenteredString("Aun no tienes textos personalizados. Usa '+ Anadir Texto'.",
                        x + w * 0.5f, y + 18.0f, theme.getTextMuted(), false);
            }
            return (y + 50.0f) - startY;
        }

        // List of custom text widgets
        for (int i = 0; i < profile.customTexts.size(); i++) {
            CustomTextConfig item = profile.customTexts.get(i);
            boolean selected = item.id != null && item.id.equals(selectedTextId);
            float rowH = 26.0f;
            float swX = x + w - 84.0f;
            float delX = x + w - 48.0f;

            if (handleClick) {
                if (UiDrawHelper.isHovered(mx, my, delX, y + 4.0f, 42.0f, 18.0f)) {
                    profile.customTexts.remove(i);
                    if (selected) {
                        selectedTextId = profile.customTexts.isEmpty() ? null : profile.customTexts.get(0).id;
                    }
                    syncFieldsFromProfile();
                    statusBanner = "Texto eliminado";
                    return 0.0f;
                }
                if (UiDrawHelper.isHovered(mx, my, swX, y + 6.0f, 28.0f, 14.0f)) {
                    item.enabled = !item.enabled;
                    return 0.0f;
                }
                if (UiDrawHelper.isHovered(mx, my, x, y, w - 90.0f, rowH)) {
                    selectedTextId = item.id;
                    syncFieldsFromProfile();
                    return 0.0f;
                }
            } else {
                UiDrawHelper.drawRoundedRect(x, y, w, rowH, 5.0f, theme.getSurface());
                UiDrawHelper.drawRoundedBorder(x, y, w, rowH, 5.0f, 1.0f,
                        selected ? theme.getAccent() : theme.getBorder());
                fm.drawString(item.text != null ? item.text : "Texto", x + 10.0f, y + 8.5f, item.textColor, false);
                UiDrawHelper.drawToggleSwitch(swX, y + 6.0f, 28.0f, 14.0f, item.enabled,
                        UiDrawHelper.isHovered(mx, my, swX, y + 6.0f, 28.0f, 14.0f), theme);
                UiDrawHelper.drawButton(delX, y + 4.0f, 42.0f, 18.0f, "Borrar", false,
                        UiDrawHelper.isHovered(mx, my, delX, y + 4.0f, 42.0f, 18.0f), theme);
            }
            y += rowH + 5.0f;
        }

        // Selected widget editor panel
        CustomTextConfig sel = findSelectedCustomText(profile);
        if (sel != null) {
            y += 4.0f;
            float panelH = 118.0f;
            if (!handleClick) {
                UiDrawHelper.drawRoundedRect(x, y, w, panelH, 6.0f, theme.getSurface());
                UiDrawHelper.drawRoundedBorder(x, y, w, panelH, 6.0f, 1.0f, theme.getBorder());
                fm.drawString("Editar texto seleccionado", x + 10.0f, y + 8.0f, theme.getAccent(), false);
            }

            float ey = y + 24.0f;
            customTextBodyField.setBounds(x + 10.0f, ey, w - 118.0f, 18.0f);
            customTextColorField.setBounds(x + w - 98.0f, ey, 88.0f, 18.0f);
            if (handleClick) {
                customTextBodyField.mouseClicked(mx, my, 0);
                customTextColorField.mouseClicked(mx, my, 0);
            } else {
                customTextBodyField.draw(theme);
                customTextColorField.draw(theme);
            }

            ey += 26.0f;
            float slX = x + 90.0f;
            float slW = w - 104.0f;
            float safeScale = sel.scale <= 0.0f ? 1.0f : sel.scale;
            if (handleClick) {
                if (UiDrawHelper.isHovered(mx, my, slX - 4.0f, ey - 2.0f, slW + 8.0f, 16.0f)) {
                    startSliderDrag("text_scale", slX, slW, mx);
                    return 0.0f;
                }
            } else {
                fm.drawString(String.format("Escala: %.2fx", safeScale), x + 10.0f, ey + 2.0f, theme.getTextMuted(), false);
                UiDrawHelper.drawSlider(slX, ey, slW, 12.0f, (safeScale - 0.5f) / 2.5f,
                        UiDrawHelper.isHovered(mx, my, slX, ey, slW, 12.0f), theme);
            }

            ey += 22.0f;
            float halfW = (w - 30.0f) * 0.5f;
            if (drawOrClickToggle(x + 10.0f, ey, halfW, "Fondo", sel.showBackground, mx, my, theme, fm, handleClick)) {
                sel.showBackground = !sel.showBackground;
                return 0.0f;
            }
            if (drawOrClickToggle(x + 20.0f + halfW, ey, halfW, "Borde continuo", sel.showBorder, mx, my, theme, fm, handleClick)) {
                sel.showBorder = !sel.showBorder;
                return 0.0f;
            }

            ey += 20.0f;
            if (!handleClick) {
                fm.drawString("Color:", x + 10.0f, ey + 3.0f, theme.getTextMuted(), false);
            }
            for (int c = 0; c < COLOR_SWATCHES.length; c++) {
                float sx = x + 52.0f + c * 15.0f;
                if (handleClick) {
                    if (UiDrawHelper.isHovered(mx, my, sx, ey + 2.0f, 12.0f, 12.0f)) {
                        sel.textColor = COLOR_SWATCHES[c];
                        customTextColorField.setText(UiDrawHelper.formatHexRgb(sel.textColor));
                        return 0.0f;
                    }
                } else {
                    UiDrawHelper.drawRoundedRect(sx, ey + 2.0f, 12.0f, 12.0f, 2.5f, COLOR_SWATCHES[c]);
                }
            }

            y += panelH + 6.0f;
        }

        return y - startY;
    }

    // ==================== TAB 4: FUENTES ====================

    private float renderFuentesTab(float x, float y, float w, int mx, int my, ThemeManager theme, FontManager fm,
                                   PearHubProfile profile, boolean handleClick) {
        float startY = y;
        FontConfig cfg = profile.font;

        // Live preview box + rescan button
        float prevH = 44.0f;
        if (handleClick) {
            if (UiDrawHelper.isHovered(mx, my, x + w - 98.0f, y + 12.0f, 88.0f, 20.0f)) {
                FontManager.getInstance().rescanFonts();
                statusBanner = "Carpeta pearhub/fonts/ reescaneada";
                return 0.0f;
            }
        } else {
            UiDrawHelper.drawRoundedRect(x, y, w, prevH, 6.0f, theme.getSurface());
            UiDrawHelper.drawRoundedBorder(x, y, w, prevH, 6.0f, 1.0f, theme.getBorder());
            fm.drawString("Vista previa: PearHub 1.7.10 - 144 FPS", x + 10.0f, y + 10.0f, theme.getTextPrimary());
            fm.drawString("Carpeta: pearhub/fonts/ (.ttf / .otf)", x + 10.0f, y + 25.0f, theme.getTextMuted(), false);
            UiDrawHelper.drawButton(x + w - 98.0f, y + 12.0f, 88.0f, 20.0f, "Reescanear", false,
                    UiDrawHelper.isHovered(mx, my, x + w - 98.0f, y + 12.0f, 88.0f, 20.0f), theme);
        }
        y += prevH + 10.0f;

        // Size slider
        float slX = x + 100.0f;
        float slW = w - 100.0f;
        float curSize = Math.max(10.0f, Math.min(28.0f, cfg.fontSize > 0 ? cfg.fontSize : 18.0f));
        if (handleClick) {
            if (UiDrawHelper.isHovered(mx, my, slX - 4.0f, y - 2.0f, slW + 8.0f, 16.0f)) {
                startSliderDrag("font_size", slX, slW, mx);
                return 0.0f;
            }
        } else {
            fm.drawString("Tamano: " + Math.round(curSize) + " px", x, y + 2.0f, theme.getTextMuted(), false);
            UiDrawHelper.drawSlider(slX, y, slW, 12.0f, (curSize - 10.0f) / 18.0f,
                    UiDrawHelper.isHovered(mx, my, slX, y, slW, 12.0f), theme);
        }
        y += 22.0f;

        // Shadow & Anti-Aliasing toggles
        float halfW = (w - 12.0f) * 0.5f;
        if (drawOrClickToggle(x, y, halfW, "Sombra en texto", cfg.shadow, mx, my, theme, fm, handleClick)) {
            cfg.shadow = !cfg.shadow;
            return 0.0f;
        }
        if (drawOrClickToggle(x + halfW + 12.0f, y, halfW, "Anti-Aliasing", cfg.antiAliasing, mx, my, theme, fm, handleClick)) {
            cfg.antiAliasing = !cfg.antiAliasing;
            FontManager.getInstance().markDirty();
            return 0.0f;
        }
        y += 26.0f;

        if (!handleClick) {
            fm.drawString("Fuentes disponibles:", x, y, theme.getTextPrimary(), false);
        }
        y += 14.0f;

        List<String> fonts = FontManager.getInstance().getAvailableFontNames();
        for (int i = 0; i < fonts.size(); i++) {
            String fontName = fonts.get(i);
            boolean active = fontName.equalsIgnoreCase(cfg.selectedFont);
            boolean hov = UiDrawHelper.isHovered(mx, my, x, y, w, 24.0f);
            if (handleClick) {
                if (hov) {
                    cfg.selectedFont = fontName;
                    FontManager.getInstance().markDirty();
                    statusBanner = "Fuente seleccionada: " + fontName;
                    return 0.0f;
                }
            } else {
                UiDrawHelper.drawRoundedRect(x, y, w, 24.0f, 5.0f, active ? theme.getSurfaceElevated() : theme.getSurface());
                UiDrawHelper.drawRoundedBorder(x, y, w, 24.0f, 5.0f, 1.0f, active ? theme.getAccent() : theme.getBorder());
                fm.drawString(fontName, x + 10.0f, y + 7.5f, active ? theme.getAccent() : theme.getTextPrimary(), false);
                String tag = FontManager.VANILLA_FONT.equalsIgnoreCase(fontName) ? "Minecraft"
                        : (FontManager.getInstance().isCustomFileFont(fontName) ? ".ttf/.otf" : "Incluida");
                float tagX = active ? (x + w - 98.0f) : (x + w - 54.0f);
                fm.drawString(tag, tagX, y + 7.5f, theme.getTextMuted(), false);
                if (active) {
                    fm.drawString("Activa", x + w - 42.0f, y + 7.5f, theme.getAccent(), false);
                }
            }
            y += 28.0f;
        }

        return y - startY;
    }

    // ==================== TAB 5: FPS & RED ====================

    private float renderFpsNetworkTab(float x, float y, float w, int mx, int my, ThemeManager theme, FontManager fm,
                                      PearHubProfile profile, boolean handleClick) {
        float startY = y;
        FpsNetworkConfig cfg = profile.fpsNetwork;
        RawInputManager rawInput = PearHub.getInstance().getRawInputManager();
        float halfW = (w - 14.0f) * 0.5f;

        // Section 1: Input & Combat
        if (!handleClick) {
            fm.drawString("Combate e Input", x, y, theme.getAccent(), false);
        }
        y += 14.0f;

        if (drawOrClickToggle(x, y, halfW, "MouseDelayFix", cfg.mouseDelayFix, mx, my, theme, fm, handleClick,
                "fps_mousedelay", "MouseDelayFix (100% legal)\nElimina 1 tick de retraso en getLook al apuntar. Impacto FPS: nulo. Activalo siempre para registro de golpes limpio.")) {
            cfg.mouseDelayFix = !cfg.mouseDelayFix;
            return 0.0f;
        }
        if (drawOrClickToggle(x + halfW + 14.0f, y, halfW, "HitDelayFix", cfg.hitDelayFix, mx, my, theme, fm, handleClick,
                "fps_hitdelay", "HitDelayFix (100% legal)\nQuita la penalizacion cliente leftClickCounter de 1.7.10 tras fallar un clic. Impacto FPS: nulo. Recomendado en PvP.")) {
            cfg.hitDelayFix = !cfg.hitDelayFix;
            return 0.0f;
        }
        y += 22.0f;

        if (drawOrClickToggle(x, y, halfW, "RawInput (Mouse)", cfg.rawInput, mx, my, theme, fm, handleClick,
                "fps_rawinput", "RawInput (JInput)\nLee el sensor del mouse directo sin aceleracion ni filtros de Windows. Impacto FPS: minimo. Ideal para sensibilidades bajas.")) {
            cfg.rawInput = !cfg.rawInput;
            if (rawInput != null) {
                rawInput.setEnabled(cfg.rawInput);
            }
            return 0.0f;
        }
        // RawInput rescan button + status text
        float rescanX = x + halfW + 14.0f;
        if (handleClick) {
            if (UiDrawHelper.isHovered(mx, my, rescanX, y - 1.0f, 92.0f, 17.0f)) {
                if (rawInput != null) {
                    rawInput.rescanDevices();
                    statusBanner = "RawInput: " + rawInput.getStatusText();
                }
                return 0.0f;
            }
        } else {
            boolean rescanHov = UiDrawHelper.isHovered(mx, my, rescanX, y - 1.0f, 92.0f, 17.0f);
            UiDrawHelper.drawButton(rescanX, y - 1.0f, 92.0f, 17.0f, "Reescanear", false, rescanHov, theme);
            if (rescanHov) {
                queueTooltip("fps_raw_rescan", "Reescanear dispositivos\nVuelve a detectar ratones USB si conectaste uno despues de abrir el juego.");
            }
            String status = rawInput != null ? rawInput.getStatusText() : "No disponible";
            fm.drawString(status, rescanX + 98.0f, y + 3.0f, theme.getTextMuted(), false);
        }
        y += 26.0f;

        // Section 2: Network
        if (!handleClick) {
            fm.drawString("Red (TCP / Paquetes)", x, y, theme.getAccent(), false);
        }
        y += 14.0f;

        if (drawOrClickToggle(x, y, halfW, "TCP_NODELAY", cfg.tcpNoDelay, mx, my, theme, fm, handleClick,
                "fps_tcp", "TCP_NODELAY\nDesactiva el algoritmo de Nagle en Netty para enviar paquetes pequeños al instante. Reduce jitter y latencia. Recomendado siempre.")) {
            cfg.tcpNoDelay = !cfg.tcpNoDelay;
            return 0.0f;
        }
        if (drawOrClickToggle(x + halfW + 14.0f, y, halfW, "FastPacketFlush", cfg.fastPacketFlush, mx, my, theme, fm, handleClick,
                "fps_flush", "FastPacketFlush\nFuerza flush inmediato en ataques (C02) y movimiento (C03). Reduce latencia percibida; desactivalo solo si tienes subidas inestables.")) {
            cfg.fastPacketFlush = !cfg.fastPacketFlush;
            return 0.0f;
        }
        y += 26.0f;

        // Section 3: Environment & Particles
        if (!handleClick) {
            fm.drawString("Vegetacion y Particulas (Boost FPS)", x, y, theme.getAccent(), false);
        }
        y += 14.0f;

        if (drawOrClickToggle(x, y, halfW, "Ocultar pasto alto", cfg.hideTallGrass, mx, my, theme, fm, handleClick,
                "fps_grass", "Ocultar pasto alto\nNo renderiza hierba alta ni helechos. Impacto FPS: bajo-medio (+5-15% en praderas) y mejora visibilidad en PvP.")) {
            cfg.hideTallGrass = !cfg.hideTallGrass;
            return 0.0f;
        }
        if (drawOrClickToggle(x + halfW + 14.0f, y, halfW, "Ocultar flores", cfg.hideFlowers, mx, my, theme, fm, handleClick,
                "fps_flowers", "Ocultar flores\nOmite flores simples y dobles al dibujar bloques. Impacto FPS: bajo; util para limpiar la pantalla en biomas densos.")) {
            cfg.hideFlowers = !cfg.hideFlowers;
            return 0.0f;
        }
        y += 20.0f;

        if (drawOrClickToggle(x, y, halfW, "Ocultar enredaderas", cfg.hideVines, mx, my, theme, fm, handleClick,
                "fps_vines", "Ocultar enredaderas\nEvita dibujar planos alfa de lianas. Impacto FPS: bajo-medio en junglas y mapas de PvP con muros verdes.")) {
            cfg.hideVines = !cfg.hideVines;
            return 0.0f;
        }
        if (drawOrClickToggle(x + halfW + 14.0f, y, halfW, "Sin explosiones", cfg.hideExplosionParticles, mx, my, theme, fm, handleClick,
                "fps_explosions", "Sin explosiones\nBloquea particulas grandes de TNT/explosiones. Impacto FPS: alto en SkyWars/BedWars; evita caidas bruscas de frametime.")) {
            cfg.hideExplosionParticles = !cfg.hideExplosionParticles;
            return 0.0f;
        }
        y += 20.0f;

        if (drawOrClickToggle(x, y, halfW, "Sin part. agua", cfg.hideWaterParticles, mx, my, theme, fm, handleClick,
                "fps_water", "Sin particulas de agua\nElimina gotas, salpicaduras y burbujas. Impacto FPS: bajo-medio junto a rios o agua en movimiento.")) {
            cfg.hideWaterParticles = !cfg.hideWaterParticles;
            return 0.0f;
        }
        if (drawOrClickToggle(x + halfW + 14.0f, y, halfW, "Sin part. humo", cfg.hideSmokeParticles, mx, my, theme, fm, handleClick,
                "fps_smoke", "Sin particulas de humo\nOculta humo de antorchas, fuego y nubes bajas. Impacto FPS: medio en hubs o bases llenas de hornos y fuego.")) {
            cfg.hideSmokeParticles = !cfg.hideSmokeParticles;
            return 0.0f;
        }
        y += 20.0f;

        if (drawOrClickToggle(x, y, halfW, "Sin part. criticos", cfg.hideCritParticles, mx, my, theme, fm, handleClick,
                "fps_crit", "Sin particulas de criticos\nQuita estrellas de golpe critico y encantamiento. Impacto FPS: bajo; apagalo si prefieres ver la confirmacion visual.")) {
            cfg.hideCritParticles = !cfg.hideCritParticles;
            return 0.0f;
        }
        y += 26.0f;

        // Section 4: Chunks, Sky, Fog, Entity Culling
        if (!handleClick) {
            fm.drawString("Renderizado y Entidades", x, y, theme.getAccent(), false);
        }
        y += 14.0f;

        // Chunk update mode selector: LAZY / SMOOTH / INSTANT
        String[] chunkModes = new String[] { "LAZY", "SMOOTH", "INSTANT" };
        String[] chunkTips = new String[] {
                "Chunks: LAZY (33 ms)\nActualiza chunks cada ~33 ms. Maximiza FPS y estabilidad de frametime en PCs modestas; leve retraso al romper bloques.",
                "Chunks: SMOOTH (8 ms)\nEquilibrio entre fluidez y respuesta al construir o romper bloques. Recomendado para la mayoria de equipos.",
                "Chunks: INSTANT (0 ms)\nReconstruye chunks sin limite. Respuesta visual inmediata, pero puede generar tirones al cargar zonas nuevas."
        };
        if (!handleClick) {
            fm.drawString("Modo Chunks:", x, y + 4.0f, theme.getTextMuted(), false);
        }
        float modeX = x + 90.0f;
        for (int i = 0; i < chunkModes.length; i++) {
            String mode = chunkModes[i];
            boolean sel = mode.equalsIgnoreCase(cfg.chunkUpdateMode);
            if (handleClick) {
                if (UiDrawHelper.isHovered(mx, my, modeX, y, 66.0f, 18.0f)) {
                    cfg.chunkUpdateMode = mode;
                    return 0.0f;
                }
            } else {
                boolean hov = UiDrawHelper.isHovered(mx, my, modeX, y, 66.0f, 18.0f);
                UiDrawHelper.drawButton(modeX, y, 66.0f, 18.0f, mode, sel, hov, theme);
                if (hov) {
                    queueTooltip("fps_chunk_" + mode, chunkTips[i]);
                }
            }
            modeX += 72.0f;
        }
        y += 24.0f;

        if (drawOrClickToggle(x, y, halfW, "Desactivar niebla", cfg.disableFog, mx, my, theme, fm, handleClick,
                "fps_fog", "Desactivar niebla\nApaga GL_FOG para mayor claridad a distancia. Impacto FPS: bajo (sobre todo GPU). Dejalo apagado si prefieres el estilo vanilla.")) {
            cfg.disableFog = !cfg.disableFog;
            return 0.0f;
        }
        if (drawOrClickToggle(x + halfW + 14.0f, y, halfW, "Desactivar cielo", cfg.disableSky, mx, my, theme, fm, handleClick,
                "fps_sky", "Desactivar cielo\nOmite sol, luna y boveda celeste. Impacto FPS: bajo-medio en GPUs integradas; apagalo si usas skies de texture packs.")) {
            cfg.disableSky = !cfg.disableSky;
            return 0.0f;
        }
        y += 20.0f;

        if (drawOrClickToggle(x, y, halfW, "Entity Culling", cfg.entityCulling, mx, my, theme, fm, handleClick,
                "fps_culling", "Entity Culling\nNo renderiza jugadores ni mobs fuera de la distancia configurada. Impacto FPS: alto en lobbies y eventos multitudinarios.")) {
            cfg.entityCulling = !cfg.entityCulling;
            return 0.0f;
        }
        y += 22.0f;

        // Entity Render Distance slider (16..128)
        int dist = Math.max(16, Math.min(128, cfg.entityRenderDistance > 0 ? cfg.entityRenderDistance : 64));
        float slX = x + 132.0f;
        float slW = w - 132.0f;
        if (handleClick) {
            if (UiDrawHelper.isHovered(mx, my, slX - 4.0f, y - 2.0f, slW + 8.0f, 16.0f)) {
                startSliderDrag("entity_dist", slX, slW, mx);
                return 0.0f;
            }
        } else {
            boolean rowHov = UiDrawHelper.isHovered(mx, my, x, y - 2.0f, w, 16.0f);
            fm.drawString("Dist. Entidades: " + dist + "m", x, y + 2.0f, theme.getTextMuted(), false);
            UiDrawHelper.drawSlider(slX, y, slW, 12.0f, (dist - 16.0f) / 112.0f,
                    UiDrawHelper.isHovered(mx, my, slX, y, slW, 12.0f), theme);
            if (rowHov) {
                queueTooltip("fps_ent_dist", "Distancia de entidades\nRadio maximo para renderizar mobs/jugadores con Entity Culling activo. 32-48m da gran boost en lobbies; 64m+ para UHC.");
            }
        }
        y += 24.0f;

        return y - startY;
    }

    // ==================== TAB 6: PERFILES ====================

    private float renderPerfilesTab(float x, float y, float w, int mx, int my, ThemeManager theme, FontManager fm,
                                    PearHubProfile profile, boolean handleClick) {
        float startY = y;
        ProfileManager pm = PearHub.getInstance().getProfileManager();
        String activeName = pm.getActiveProfileName();

        // Create / Duplicate toolbar
        profileNameField.setBounds(x, y, w - 144.0f, 20.0f);
        float createX = x + w - 138.0f;
        float dupX = x + w - 68.0f;

        if (handleClick) {
            profileNameField.mouseClicked(mx, my, 0);
            if (UiDrawHelper.isHovered(mx, my, createX, y, 64.0f, 20.0f)) {
                String name = profileNameField.getText().trim();
                if (!name.isEmpty()) {
                    pm.createProfile(name);
                    pm.loadProfile(name);
                    syncFieldsFromProfile();
                    statusBanner = "Perfil creado: " + name;
                }
                return 0.0f;
            }
            if (UiDrawHelper.isHovered(mx, my, dupX, y, 68.0f, 20.0f)) {
                String target = profileNameField.getText().trim();
                if (!target.isEmpty()) {
                    pm.duplicateProfile(activeName, target);
                    pm.loadProfile(target);
                    syncFieldsFromProfile();
                    statusBanner = "Perfil duplicado: " + target;
                }
                return 0.0f;
            }
        } else {
            profileNameField.draw(theme);
            UiDrawHelper.drawButton(createX, y, 64.0f, 20.0f, "Crear", true,
                    UiDrawHelper.isHovered(mx, my, createX, y, 64.0f, 20.0f), theme);
            UiDrawHelper.drawButton(dupX, y, 68.0f, 20.0f, "Duplicar", false,
                    UiDrawHelper.isHovered(mx, my, dupX, y, 68.0f, 20.0f), theme);
        }
        y += 30.0f;

        List<String> profiles = pm.listProfiles();
        for (int i = 0; i < profiles.size(); i++) {
            String name = profiles.get(i);
            boolean active = name.equalsIgnoreCase(activeName);
            float rowH = 28.0f;
            float delX = x + w - 58.0f;

            if (handleClick) {
                if (!active && profiles.size() > 1 && UiDrawHelper.isHovered(mx, my, delX, y + 5.0f, 50.0f, 18.0f)) {
                    pm.deleteProfile(name);
                    statusBanner = "Perfil eliminado: " + name;
                    return 0.0f;
                }
                if (UiDrawHelper.isHovered(mx, my, x, y, w - 64.0f, rowH)) {
                    pm.saveActiveProfile();
                    pm.loadProfile(name);
                    syncFieldsFromProfile();
                    statusBanner = "Perfil cargado: " + name;
                    return 0.0f;
                }
            } else {
                UiDrawHelper.drawRoundedRect(x, y, w, rowH, 5.0f, active ? theme.getSurfaceElevated() : theme.getSurface());
                UiDrawHelper.drawRoundedBorder(x, y, w, rowH, 5.0f, 1.0f, active ? theme.getAccent() : theme.getBorder());
                fm.drawString(name, x + 12.0f, y + 9.5f, active ? theme.getAccent() : theme.getTextPrimary(), false);
                if (active) {
                    fm.drawString("ACTIVO", x + w - 48.0f, y + 9.5f, theme.getAccent(), false);
                } else if (profiles.size() > 1) {
                    UiDrawHelper.drawButton(delX, y + 5.0f, 50.0f, 18.0f, "Borrar", false,
                            UiDrawHelper.isHovered(mx, my, delX, y + 5.0f, 50.0f, 18.0f), theme);
                }
            }
            y += rowH + 6.0f;
        }

        return y - startY;
    }

    // ==================== INPUT HANDLING ====================

    private boolean drawOrClickToggle(float x, float y, float w, String label, boolean value,
                                      int mx, int my, ThemeManager theme, FontManager fm, boolean handleClick) {
        return drawOrClickToggle(x, y, w, label, value, mx, my, theme, fm, handleClick, null, null);
    }

    private boolean drawOrClickToggle(float x, float y, float w, String label, boolean value,
                                      int mx, int my, ThemeManager theme, FontManager fm, boolean handleClick,
                                      String tooltipKey, String tooltipText) {
        float swW = 28.0f;
        float swH = 13.0f;
        float swX = x + w - swW;
        if (handleClick) {
            return UiDrawHelper.isHovered(mx, my, x, y - 1.0f, w, 16.0f);
        }
        fm.drawString(label, x, y + 2.0f, theme.getTextPrimary(), false);
        UiDrawHelper.drawToggleSwitch(swX, y + 1.0f, swW, swH, value,
                UiDrawHelper.isHovered(mx, my, swX, y + 1.0f, swW, swH), theme);
        if (tooltipKey != null && UiDrawHelper.isHovered(mx, my, x, y - 1.0f, w, 16.0f)) {
            queueTooltip(tooltipKey, tooltipText);
        }
        return false;
    }

    @Override
    protected void mouseClicked(int mouseX, int mouseY, int mouseButton) {
        if (mouseButton != 0 && mouseButton != 1) {
            return;
        }
        lastClickButton = mouseButton;
        ThemeManager theme = getTheme();
        PearHubProfile profile = getProfile();
        FontManager fm = FontManager.getInstance();

        float scale = computeUiScale();
        int lmx = toLocalX(mouseX, scale);
        int lmy = toLocalY(mouseY, scale);

        float wx = 0.0f;
        float wy = 0.0f;

        if (mouseButton == 0) {
            // Sidebar tabs
            Tab[] tabs = Tab.values();
            float ty = wy + 56.0f;
            for (int i = 0; i < tabs.length; i++) {
                if (UiDrawHelper.isHovered(lmx, lmy, wx + 10.0f, ty, SIDEBAR_W - 20.0f, 24.0f)) {
                    activeTab = tabs[i];
                    editingModuleId = null;
                    scrollOffset = 0.0f;
                    statusBanner = "";
                    syncFieldsFromProfile();
                    return;
                }
                ty += 28.0f;
            }

            // Theme toggle in sidebar
            float themeY = wy + WINDOW_H - 54.0f;
            if (UiDrawHelper.isHovered(lmx, lmy, wx + 10.0f, themeY - 2.0f, SIDEBAR_W - 20.0f, 20.0f)) {
                theme.toggleTheme();
                if (profile != null) {
                    profile.theme = theme.isDark() ? "dark" : "light";
                }
                return;
            }

            // Save & Close button
            float closeY = wy + WINDOW_H - 30.0f;
            if (UiDrawHelper.isHovered(lmx, lmy, wx + 12.0f, closeY, SIDEBAR_W - 24.0f, 19.0f)) {
                mc.displayGuiScreen(null);
                return;
            }

            // Header "Editor HUD" button
            float hudBtnW = 92.0f;
            float hudBtnX = wx + WINDOW_W - hudBtnW - 14.0f;
            if (UiDrawHelper.isHovered(lmx, lmy, hudBtnX, wy + 10.0f, hudBtnW, 20.0f)) {
                mc.displayGuiScreen(new HUDEditorScreen(this));
                return;
            }
        }

        // Content area dispatch
        float contentX = wx + SIDEBAR_W + 14.0f;
        float contentY = wy + 42.0f;
        float contentW = WINDOW_W - SIDEBAR_W - 28.0f;
        float contentH = WINDOW_H - 54.0f;
        if (!UiDrawHelper.isHovered(lmx, lmy, contentX, contentY, contentW, contentH)) {
            return;
        }

        float drawY = contentY - scrollOffset;
        if (activeTab == Tab.HUD) {
            renderHudTab(contentX, drawY, contentW, lmx, lmy, theme, fm, true);
            return;
        }
        if (mouseButton != 0) {
            return;
        }
        switch (activeTab) {
            case CROSSHAIR:
                renderCrosshairTab(contentX, drawY, contentW, lmx, lmy, theme, fm, true);
                break;
            case TEXTOS:
                renderTextosTab(contentX, drawY, contentW, lmx, lmy, theme, fm, profile, true);
                break;
            case FUENTES:
                renderFuentesTab(contentX, drawY, contentW, lmx, lmy, theme, fm, profile, true);
                break;
            case FPS_RED:
                renderFpsNetworkTab(contentX, drawY, contentW, lmx, lmy, theme, fm, profile, true);
                break;
            case PERFILES:
                renderPerfilesTab(contentX, drawY, contentW, lmx, lmy, theme, fm, profile, true);
                break;
            default:
                break;
        }
    }

    private void startSliderDrag(String id, float sx, float sw, int mouseX) {
        draggingSliderId = id;
        draggingSliderX = sx;
        draggingSliderW = Math.max(1.0f, sw);
        applySliderValue(mouseX);
    }

    private void applySliderValue(int mouseX) {
        if (draggingSliderId == null) {
            return;
        }
        float norm = Math.max(0.0f, Math.min(1.0f, (mouseX - draggingSliderX) / draggingSliderW));
        PearHubProfile profile = getProfile();
        String targetModId = editingModuleId != null ? editingModuleId : selectedModuleId;
        if ("mod_scale".equals(draggingSliderId)) {
            HUDModule m = HUDManager.getInstance().getModule(targetModId);
            if (m != null) {
                m.setScale(0.5f + norm * 2.5f);
            }
        } else if ("mod_bg_alpha".equals(draggingSliderId)) {
            HUDModule m = HUDManager.getInstance().getModule(targetModId);
            if (m != null) {
                ModuleConfig cfg = m.getConfig();
                cfg.backgroundColor = UiDrawHelper.withAlpha(cfg.backgroundColor, Math.round(norm * 255.0f));
            }
        } else if ("mod_border_th".equals(draggingSliderId)) {
            HUDModule m = HUDManager.getInstance().getModule(targetModId);
            if (m != null) {
                m.getConfig().borderThickness = Math.round((1.0f + norm * 2.0f) * 2.0f) * 0.5f;
            }
        } else if ("mod_padding".equals(draggingSliderId)) {
            HUDModule m = HUDManager.getInstance().getModule(targetModId);
            if (m != null) {
                m.getConfig().setExtra("padding", String.valueOf(Math.round(2.0f + norm * 10.0f)));
            }
        } else if ("crosshair_opacity".equals(draggingSliderId)) {
            profile.crosshair.opacity = Math.max(0.1f, norm);
        } else if ("text_scale".equals(draggingSliderId)) {
            CustomTextConfig sel = findSelectedCustomText(profile);
            if (sel != null) {
                sel.scale = 0.5f + norm * 2.5f;
            }
        } else if ("font_size".equals(draggingSliderId)) {
            profile.font.fontSize = Math.round(10.0f + norm * 18.0f);
            FontManager.getInstance().markDirty();
        } else if ("entity_dist".equals(draggingSliderId)) {
            profile.fpsNetwork.entityRenderDistance = Math.round(16.0f + norm * 112.0f);
        } else if ("reach_timeout".equals(draggingSliderId)) {
            HUDModule m = HUDManager.getInstance().getModule(targetModId);
            if (m != null) {
                m.getConfig().setExtra("timeoutSeconds", String.valueOf(Math.round(1.0f + norm * 9.0f)));
            }
        } else if ("combo_timeout".equals(draggingSliderId)) {
            HUDModule m = HUDManager.getInstance().getModule(targetModId);
            if (m != null) {
                m.getConfig().setExtra("timeoutSeconds", String.valueOf(Math.round(2.0f + norm * 8.0f)));
            }
        }
    }

    private String cycleOption(List<String> options, String current, int delta) {
        if (options == null || options.isEmpty()) {
            return FontManager.VANILLA_FONT;
        }
        int idx = 0;
        for (int i = 0; i < options.size(); i++) {
            if (options.get(i).equalsIgnoreCase(current)) {
                idx = i;
                break;
            }
        }
        int next = (idx + delta) % options.size();
        if (next < 0) {
            next += options.size();
        }
        return options.get(next);
    }

    @Override
    protected void mouseClickMove(int mouseX, int mouseY, int clickedMouseButton, long timeSinceLastClick) {
        if (clickedMouseButton == 0 && draggingSliderId != null) {
            applySliderValue(toLocalX(mouseX, computeUiScale()));
        }
    }

    @Override
    protected void mouseReleased(int mouseX, int mouseY, int state) {
        if (state >= 0) {
            draggingSliderId = null;
        }
        super.mouseReleased(mouseX, mouseY, state);
    }

    @Override
    public void handleMouseInput() {
        super.handleMouseInput();
        int wheel = Mouse.getEventDWheel();
        if (wheel != 0 && maxScroll > 0.0f) {
            scrollOffset -= (wheel > 0 ? 18.0f : -18.0f);
            scrollOffset = Math.max(0.0f, Math.min(maxScroll, scrollOffset));
        }
    }

    @Override
    protected void keyTyped(char typedChar, int keyCode) {
        PearHubProfile profile = getProfile();
        if (activeTab == Tab.HUD && "togglesprint".equals(selectedModuleId)) {
            HUDModule tsMod = HUDManager.getInstance().getModule("togglesprint");
            if (toggleSprintPart1Field != null && toggleSprintPart1Field.keyTyped(typedChar, keyCode)) {
                if (tsMod != null) tsMod.getConfig().setExtra("labelText", toggleSprintPart1Field.getText());
                return;
            }
            if (toggleSprintPart2Field != null && toggleSprintPart2Field.keyTyped(typedChar, keyCode)) {
                if (tsMod != null) tsMod.getConfig().setExtra("stateText", toggleSprintPart2Field.getText());
                return;
            }
        }
        if (activeTab == Tab.TEXTOS) {
            CustomTextConfig sel = findSelectedCustomText(profile);
            if (customTextBodyField != null && customTextBodyField.keyTyped(typedChar, keyCode)) {
                if (sel != null) sel.text = customTextBodyField.getText();
                return;
            }
            if (customTextColorField != null && customTextColorField.keyTyped(typedChar, keyCode)) {
                if (sel != null) sel.textColor = UiDrawHelper.parseHexColor(customTextColorField.getText(), sel.textColor);
                return;
            }
        }
        if (activeTab == Tab.PERFILES) {
            if (profileNameField != null && profileNameField.keyTyped(typedChar, keyCode)) {
                return;
            }
        }
        super.keyTyped(typedChar, keyCode);
    }

    private CustomTextConfig findSelectedCustomText(PearHubProfile profile) {
        if (profile == null || profile.customTexts == null || profile.customTexts.isEmpty()) {
            return null;
        }
        if (selectedTextId != null) {
            for (int i = 0; i < profile.customTexts.size(); i++) {
                CustomTextConfig c = profile.customTexts.get(i);
                if (selectedTextId.equals(c.id)) {
                    return c;
                }
            }
        }
        CustomTextConfig first = profile.customTexts.get(0);
        selectedTextId = first.id;
        return first;
    }

    @Override
    public void onGuiClosed() {
        PearHub.getInstance().getProfileManager().saveActiveProfile();
        super.onGuiClosed();
    }
}
