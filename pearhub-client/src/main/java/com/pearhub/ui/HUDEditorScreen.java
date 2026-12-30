package com.pearhub.ui;

import com.pearhub.core.PearHub;
import com.pearhub.core.ThemeManager;
import com.pearhub.core.config.CustomTextConfig;
import com.pearhub.core.config.PearHubProfile;
import com.pearhub.font.FontManager;
import com.pearhub.hud.HUDManager;
import com.pearhub.hud.HUDModule;
import com.pearhub.hud.modules.CustomTextModule;
import net.minecraft.client.gui.GuiScreen;
import org.lwjgl.input.Mouse;

import java.util.List;

/**
 * Interactive Drag & Drop HUD layout editor for all HUD modules and Custom Text widgets.
 * Supports optional snap-to-grid with alignment guidelines, mouse-wheel scaling,
 * right-click enable/disable toggling, and automatic profile persistence on close.
 */
public class HUDEditorScreen extends GuiScreen {

    private static final float SNAP_THRESHOLD = 5.0f;
    private static final int[] GRID_SIZES = new int[] { 4, 8, 16 };

    private final GuiScreen parentScreen;

    private HUDModule draggingModule = null;
    private CustomTextConfig draggingText = null;
    private HUDModule selectedModule = null;
    private CustomTextConfig selectedText = null;

    private float dragOffsetX = 0.0f;
    private float dragOffsetY = 0.0f;

    private boolean showCenterXGuide = false;
    private boolean showCenterYGuide = false;
    private float snapGuideX = -1.0f;
    private float snapGuideY = -1.0f;

    public HUDEditorScreen(GuiScreen parentScreen) {
        this.parentScreen = parentScreen;
    }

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
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        ThemeManager theme = getTheme();
        PearHubProfile profile = getProfile();

        // Subtle translucent backdrop
        UiDrawHelper.drawRect(0.0f, 0.0f, width, height, UiDrawHelper.withAlpha(0x000000, 95));

        // Optional background grid when snapToGrid is active
        if (profile.snapToGrid) {
            int step = Math.max(4, profile.gridSize);
            int gridColor = UiDrawHelper.withAlpha(theme.getAccent(), 24);
            for (int gx = step; gx < width; gx += step) {
                UiDrawHelper.drawRect(gx, 0.0f, 1.0f, height, gridColor);
            }
            for (int gy = step; gy < height; gy += step) {
                UiDrawHelper.drawRect(0.0f, gy, width, 1.0f, gridColor);
            }
        }

        // Center guidelines & alignment snap guides while dragging
        int guideColor = UiDrawHelper.withAlpha(theme.getAccentHover(), 190);
        if (showCenterXGuide) {
            UiDrawHelper.drawRect(width * 0.5f, 0.0f, 1.0f, height, guideColor);
        }
        if (showCenterYGuide) {
            UiDrawHelper.drawRect(0.0f, height * 0.5f, width, 1.0f, guideColor);
        }
        if (snapGuideX >= 0.0f) {
            UiDrawHelper.drawRect(snapGuideX, 0.0f, 1.0f, height, guideColor);
        }
        if (snapGuideY >= 0.0f) {
            UiDrawHelper.drawRect(0.0f, snapGuideY, width, 1.0f, guideColor);
        }

        HUDManager hud = HUDManager.getInstance();
        List<HUDModule> modules = hud.getModules();
        for (int i = 0; i < modules.size(); i++) {
            HUDModule m = modules.get(i);
            m.render(true);
            float mx = m.getX();
            float my = m.getY();
            float mw = m.getScaledWidth();
            float mh = m.getScaledHeight();

            boolean hovered = UiDrawHelper.isHovered(mouseX, mouseY, mx, my, mw, mh);
            boolean selected = (m == selectedModule || m == draggingModule);

            if (!m.isEnabled()) {
                UiDrawHelper.drawRoundedRect(mx, my, mw, mh, 3.0f, UiDrawHelper.withAlpha(0x000000, 130));
            }
            int outline = selected ? theme.getAccentHover()
                    : (hovered ? theme.getAccent() : (m.isEnabled() ? 0x88FFFFFF : 0x88EB5757));
            UiDrawHelper.drawRoundedBorder(mx - 1.0f, my - 1.0f, mw + 2.0f, mh + 2.0f, 3.0f, 1.0f, outline);

            if (hovered || selected) {
                drawTag(mx, my - 12.0f, m.getDisplayName() + (m.isEnabled() ? "" : " (OFF)")
                        + String.format(" %.2fx", m.getScale()), theme);
            }
        }

        CustomTextModule ctm = hud.getCustomTextModule();
        List<CustomTextConfig> texts = ctm.getWidgets();
        for (int i = 0; i < texts.size(); i++) {
            CustomTextConfig widget = texts.get(i);
            ctm.renderWidget(widget, true);
            float wx = widget.x;
            float wy = widget.y;
            float ww = ctm.getScaledWidth(widget);
            float wh = ctm.getScaledHeight(widget);

            boolean hovered = UiDrawHelper.isHovered(mouseX, mouseY, wx, wy, ww, wh);
            boolean selected = (widget == selectedText || widget == draggingText);

            if (!widget.enabled) {
                UiDrawHelper.drawRoundedRect(wx, wy, ww, wh, 3.0f, UiDrawHelper.withAlpha(0x000000, 130));
            }
            int outline = selected ? theme.getAccentHover()
                    : (hovered ? theme.getAccent() : (widget.enabled ? 0x8876C945 : 0x88EB5757));
            UiDrawHelper.drawRoundedBorder(wx - 1.0f, wy - 1.0f, ww + 2.0f, wh + 2.0f, 3.0f, 1.0f, outline);

            if (hovered || selected) {
                drawTag(wx, wy - 12.0f, "Texto" + (widget.enabled ? "" : " (OFF)")
                        + String.format(" %.2fx", ctm.getSafeScale(widget)), theme);
            }
        }

        drawTopToolbar(mouseX, mouseY, theme, profile);
        drawBottomHint(theme);
    }

    private void drawTag(float x, float y, String label, ThemeManager theme) {
        FontManager fm = FontManager.getInstance();
        float tw = fm.getStringWidth(label) + 8.0f;
        float th = fm.getFontHeight() + 3.0f;
        float ty = Math.max(38.0f, y);
        UiDrawHelper.drawRoundedRect(x, ty, tw, th, 2.5f, theme.getSurface());
        UiDrawHelper.drawRoundedBorder(x, ty, tw, th, 2.5f, 1.0f, theme.getAccent());
        fm.drawString(label, x + 4.0f, ty + 1.5f, theme.getTextPrimary(), false);
    }

    private void drawTopToolbar(int mouseX, int mouseY, ThemeManager theme, PearHubProfile profile) {
        float barW = 410.0f;
        float barH = 28.0f;
        float barX = (width - barW) * 0.5f;
        float barY = 8.0f;

        UiDrawHelper.drawDropShadow(barX, barY, barW, barH, 6.0f);
        UiDrawHelper.drawRoundedRect(barX, barY, barW, barH, 6.0f, theme.getSurface());
        UiDrawHelper.drawRoundedBorder(barX, barY, barW, barH, 6.0f, 1.0f, theme.getBorder());

        UiDrawHelper.drawPearLogo(barX + 7.0f, barY + 6.0f, 16.0f);
        FontManager.getInstance().drawString("Editor HUD", barX + 27.0f, barY + 9.0f, theme.getTextPrimary(), false);

        float bx = barX + 94.0f;
        String snapLabel = profile.snapToGrid ? "Grid: ON" : "Grid: OFF";
        UiDrawHelper.drawButton(bx, barY + 5.0f, 62.0f, 18.0f, snapLabel, profile.snapToGrid,
                UiDrawHelper.isHovered(mouseX, mouseY, bx, barY + 5.0f, 62.0f, 18.0f), theme);

        bx += 66.0f;
        String sizeLabel = Math.max(4, profile.gridSize) + "px";
        UiDrawHelper.drawButton(bx, barY + 5.0f, 38.0f, 18.0f, sizeLabel, false,
                UiDrawHelper.isHovered(mouseX, mouseY, bx, barY + 5.0f, 38.0f, 18.0f), theme);

        bx += 42.0f;
        UiDrawHelper.drawButton(bx, barY + 5.0f, 62.0f, 18.0f, "Reiniciar", false,
                UiDrawHelper.isHovered(mouseX, mouseY, bx, barY + 5.0f, 62.0f, 18.0f), theme);

        bx += 66.0f;
        UiDrawHelper.drawButton(bx, barY + 5.0f, 62.0f, 18.0f, "Menu", false,
                UiDrawHelper.isHovered(mouseX, mouseY, bx, barY + 5.0f, 62.0f, 18.0f), theme);

        bx += 66.0f;
        UiDrawHelper.drawButton(bx, barY + 5.0f, 66.0f, 18.0f, "Guardar", true,
                UiDrawHelper.isHovered(mouseX, mouseY, bx, barY + 5.0f, 66.0f, 18.0f), theme);
    }

    private void drawBottomHint(ThemeManager theme) {
        String hint = "Arrastra: Mover  |  Rueda: Escalar  |  Clic Derecho: Activar/Desactivar  |  ESC: Guardar";
        FontManager fm = FontManager.getInstance();
        float tw = fm.getStringWidth(hint) + 16.0f;
        float x = (width - tw) * 0.5f;
        float y = height - 22.0f;
        UiDrawHelper.drawRoundedRect(x, y, tw, 16.0f, 4.0f, UiDrawHelper.withAlpha(theme.getSurface(), 215));
        fm.drawCenteredString(hint, width * 0.5f, y + 3.5f, theme.getTextMuted(), false);
    }

    @Override
    protected void mouseClicked(int mouseX, int mouseY, int mouseButton) {
        PearHubProfile profile = getProfile();

        // Check top toolbar buttons first
        float barW = 410.0f;
        float barX = (width - barW) * 0.5f;
        float barY = 8.0f;
        if (mouseButton == 0 && UiDrawHelper.isHovered(mouseX, mouseY, barX, barY, barW, 28.0f)) {
            float bx = barX + 94.0f;
            if (UiDrawHelper.isHovered(mouseX, mouseY, bx, barY + 5.0f, 62.0f, 18.0f)) {
                profile.snapToGrid = !profile.snapToGrid;
                return;
            }
            bx += 66.0f;
            if (UiDrawHelper.isHovered(mouseX, mouseY, bx, barY + 5.0f, 38.0f, 18.0f)) {
                profile.gridSize = nextGridSize(profile.gridSize);
                return;
            }
            bx += 42.0f;
            if (UiDrawHelper.isHovered(mouseX, mouseY, bx, barY + 5.0f, 62.0f, 18.0f)) {
                resetPositions();
                return;
            }
            bx += 66.0f;
            if (UiDrawHelper.isHovered(mouseX, mouseY, bx, barY + 5.0f, 62.0f, 18.0f)) {
                mc.displayGuiScreen(new PearHubMainScreen());
                return;
            }
            bx += 66.0f;
            if (UiDrawHelper.isHovered(mouseX, mouseY, bx, barY + 5.0f, 66.0f, 18.0f)) {
                mc.displayGuiScreen(parentScreen);
                return;
            }
            return;
        }

        HUDManager hud = HUDManager.getInstance();

        // Check Custom Text widgets (topmost)
        CustomTextModule ctm = hud.getCustomTextModule();
        List<CustomTextConfig> texts = ctm.getWidgets();
        for (int i = texts.size() - 1; i >= 0; i--) {
            CustomTextConfig widget = texts.get(i);
            if (UiDrawHelper.isHovered(mouseX, mouseY, widget.x, widget.y,
                    ctm.getScaledWidth(widget), ctm.getScaledHeight(widget))) {
                selectedText = widget;
                selectedModule = null;
                if (mouseButton == 0) {
                    draggingText = widget;
                    draggingModule = null;
                    dragOffsetX = mouseX - widget.x;
                    dragOffsetY = mouseY - widget.y;
                } else if (mouseButton == 1) {
                    widget.enabled = !widget.enabled;
                }
                return;
            }
        }

        // Check HUD Modules
        List<HUDModule> modules = hud.getModules();
        for (int i = modules.size() - 1; i >= 0; i--) {
            HUDModule m = modules.get(i);
            if (UiDrawHelper.isHovered(mouseX, mouseY, m.getX(), m.getY(), m.getScaledWidth(), m.getScaledHeight())) {
                selectedModule = m;
                selectedText = null;
                if (mouseButton == 0) {
                    draggingModule = m;
                    draggingText = null;
                    dragOffsetX = mouseX - m.getX();
                    dragOffsetY = mouseY - m.getY();
                } else if (mouseButton == 1) {
                    m.setEnabled(!m.isEnabled());
                }
                return;
            }
        }

        selectedModule = null;
        selectedText = null;
    }

    @Override
    protected void mouseClickMove(int mouseX, int mouseY, int clickedMouseButton, long timeSinceLastClick) {
        if (clickedMouseButton != 0) {
            return;
        }
        PearHubProfile profile = getProfile();
        showCenterXGuide = false;
        showCenterYGuide = false;
        snapGuideX = -1.0f;
        snapGuideY = -1.0f;

        if (draggingModule != null) {
            float mw = draggingModule.getScaledWidth();
            float mh = draggingModule.getScaledHeight();
            float nx = clamp(mouseX - dragOffsetX, 0.0f, Math.max(0.0f, width - mw));
            float ny = clamp(mouseY - dragOffsetY, 0.0f, Math.max(0.0f, height - mh));
            float[] snapped = applySnap(nx, ny, mw, mh, profile, draggingModule, null);
            draggingModule.setPosition(snapped[0], snapped[1]);
        } else if (draggingText != null) {
            CustomTextModule ctm = HUDManager.getInstance().getCustomTextModule();
            float ww = ctm.getScaledWidth(draggingText);
            float wh = ctm.getScaledHeight(draggingText);
            float nx = clamp(mouseX - dragOffsetX, 0.0f, Math.max(0.0f, width - ww));
            float ny = clamp(mouseY - dragOffsetY, 0.0f, Math.max(0.0f, height - wh));
            float[] snapped = applySnap(nx, ny, ww, wh, profile, null, draggingText);
            draggingText.x = snapped[0];
            draggingText.y = snapped[1];
        }
    }

    @Override
    protected void mouseReleased(int mouseX, int mouseY, int state) {
        if (state == 0) {
            draggingModule = null;
            draggingText = null;
            showCenterXGuide = false;
            showCenterYGuide = false;
            snapGuideX = -1.0f;
            snapGuideY = -1.0f;
        }
        super.mouseReleased(mouseX, mouseY, state);
    }

    @Override
    public void handleMouseInput() {
        super.handleMouseInput();
        int wheel = Mouse.getEventDWheel();
        if (wheel == 0) {
            return;
        }
        float delta = wheel > 0 ? 0.05f : -0.05f;
        int mouseX = Mouse.getEventX() * this.width / this.mc.displayWidth;
        int mouseY = this.height - Mouse.getEventY() * this.height / this.mc.displayHeight - 1;

        HUDManager hud = HUDManager.getInstance();
        CustomTextModule ctm = hud.getCustomTextModule();

        // Scale hovered widget first, otherwise selected widget
        List<CustomTextConfig> texts = ctm.getWidgets();
        for (int i = texts.size() - 1; i >= 0; i--) {
            CustomTextConfig w = texts.get(i);
            if (UiDrawHelper.isHovered(mouseX, mouseY, w.x, w.y, ctm.getScaledWidth(w), ctm.getScaledHeight(w))) {
                w.scale = clamp(ctm.getSafeScale(w) + delta, 0.5f, 3.0f);
                return;
            }
        }
        List<HUDModule> modules = hud.getModules();
        for (int i = modules.size() - 1; i >= 0; i--) {
            HUDModule m = modules.get(i);
            if (UiDrawHelper.isHovered(mouseX, mouseY, m.getX(), m.getY(), m.getScaledWidth(), m.getScaledHeight())) {
                m.setScale(m.getScale() + delta);
                return;
            }
        }
        if (selectedModule != null) {
            selectedModule.setScale(selectedModule.getScale() + delta);
        } else if (selectedText != null) {
            selectedText.scale = clamp(ctm.getSafeScale(selectedText) + delta, 0.5f, 3.0f);
        }
    }

    private float[] applySnap(float x, float y, float w, float h, PearHubProfile profile,
                              HUDModule ignoreModule, CustomTextConfig ignoreText) {
        float rx = x;
        float ry = y;

        // Grid snap
        if (profile.snapToGrid) {
            int step = Math.max(4, profile.gridSize);
            rx = Math.round(rx / step) * step;
            ry = Math.round(ry / step) * step;
        }

        // Screen center snap
        float centerX = width * 0.5f;
        float centerY = height * 0.5f;
        if (Math.abs((rx + w * 0.5f) - centerX) <= SNAP_THRESHOLD) {
            rx = centerX - w * 0.5f;
            showCenterXGuide = true;
        }
        if (Math.abs((ry + h * 0.5f) - centerY) <= SNAP_THRESHOLD) {
            ry = centerY - h * 0.5f;
            showCenterYGuide = true;
        }

        // Neighbor left/top edge snap
        List<HUDModule> modules = HUDManager.getInstance().getModules();
        for (int i = 0; i < modules.size(); i++) {
            HUDModule other = modules.get(i);
            if (other == ignoreModule || !other.isEnabled()) {
                continue;
            }
            if (Math.abs(rx - other.getX()) <= SNAP_THRESHOLD) {
                rx = other.getX();
                snapGuideX = rx;
            }
            if (Math.abs(ry - other.getY()) <= SNAP_THRESHOLD) {
                ry = other.getY();
                snapGuideY = ry;
            }
        }

        return new float[] { clamp(rx, 0.0f, Math.max(0.0f, width - w)), clamp(ry, 0.0f, Math.max(0.0f, height - h)) };
    }

    private void resetPositions() {
        List<HUDModule> modules = HUDManager.getInstance().getModules();
        float x = 8.0f;
        float y = 8.0f;
        float colWidth = 96.0f;
        float maxY = Math.max(120.0f, height - 30.0f);
        for (int i = 0; i < modules.size(); i++) {
            HUDModule m = modules.get(i);
            m.setScale(1.0f);
            if ("scoreboard".equals(m.getId())) {
                m.setPosition(Math.max(8.0f, width - m.getBaseWidth() - 8.0f), height * 0.35f);
            } else if ("direction".equals(m.getId())) {
                m.setPosition(Math.max(8.0f, (width - m.getBaseWidth()) * 0.5f), 8.0f);
            } else {
                float mh = m.getBaseHeight();
                if (y + mh > maxY && y > 16.0f) {
                    x += colWidth + 10.0f;
                    y = 8.0f;
                }
                m.setPosition(Math.min(x, Math.max(8.0f, width - m.getBaseWidth() - 8.0f)), y);
                y += mh + 6.0f;
            }
        }
    }

    private int nextGridSize(int current) {
        for (int i = 0; i < GRID_SIZES.length; i++) {
            if (GRID_SIZES[i] == current) {
                return GRID_SIZES[(i + 1) % GRID_SIZES.length];
            }
        }
        return GRID_SIZES[1];
    }

    private float clamp(float val, float min, float max) {
        return Math.max(min, Math.min(max, val));
    }

    @Override
    public void onGuiClosed() {
        PearHub.getInstance().getProfileManager().saveActiveProfile();
        super.onGuiClosed();
    }
}
