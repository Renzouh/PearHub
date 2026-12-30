package com.pearhub.ui;

import com.pearhub.core.PearHub;
import com.pearhub.core.ProfileManager;
import com.pearhub.core.ThemeManager;
import com.pearhub.core.config.CrosshairConfig;
import com.pearhub.font.FontManager;
import com.pearhub.hud.HUDManager;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.renderer.Tessellator;
import org.lwjgl.input.Mouse;
import org.lwjgl.opengl.GL11;

import java.util.List;

/**
 * Advanced Crosshair Editor supporting quick parametric styles (CROSS, DOT, CIRCLE, SQUARE, TSHAPE)
 * and interactive 11x11/15x15 pixel painter (CUSTOM), with line length, thickness, gap, opacity,
 * RGB/Hex color, outline thickness/color, center dot, dynamic spread, target entity color shift,
 * and preset persistence in pearhub/crosshairs/.
 */
public class CrosshairPainterScreen extends GuiScreen {

    private static final int PANEL_W = 540;
    private static final int PANEL_H = 340;

    private static final String[] STYLE_IDS = new String[] { "CROSS", "DOT", "CIRCLE", "SQUARE", "TSHAPE", "CUSTOM" };
    private static final String[] STYLE_LABELS = new String[] { "Cruz", "Punto", "Circulo", "Cuadrado", "T-Shape", "Pintor" };

    private static final int[] SWATCHES = new int[] {
            0xFF76C945, 0xFFFFFFFF, 0xFF56CCF2, 0xFFF2C94C, 0xFFEB5757, 0xFFBB6BD9, 0xFF000000
    };

    private final GuiScreen parentScreen;

    private UiTextField hexField;
    private UiTextField presetNameField;

    private int draggingSlider = -1; // 0=R,1=G,2=B,3=Opacity,4=Length,5=Thick,6=Gap,7=OutlineTh,8=DotSize
    private float dragX = 0.0f;
    private float dragW = 100.0f;
    private int paintButton = -1;
    private int lastPaintGx = -1;
    private int lastPaintGy = -1;
    private float scrollOffset = 0.0f;
    private float maxScroll = 0.0f;
    private String statusMessage = "";

    public CrosshairPainterScreen(GuiScreen parentScreen) {
        this.parentScreen = parentScreen;
    }

    @Override
    public boolean doesGuiPauseGame() {
        return false;
    }

    private CrosshairConfig getCrosshair() {
        return PearHub.getInstance().getProfileManager().getActiveProfile().crosshair;
    }

    private ThemeManager getTheme() {
        return PearHub.getInstance().getThemeManager();
    }

    private float computeUiScale() {
        float availW = Math.max(160.0f, width - 16.0f);
        float availH = Math.max(120.0f, height - 16.0f);
        return Math.max(0.45f, Math.min(1.0f, Math.min(availW / PANEL_W, availH / PANEL_H)));
    }

    private float getOriginX(float scale) {
        return (width - PANEL_W * scale) * 0.5f;
    }

    private float getOriginY(float scale) {
        return (height - PANEL_H * scale) * 0.5f;
    }

    private int toLocalX(int screenX, float scale) {
        return Math.round((screenX - getOriginX(scale)) / scale);
    }

    private int toLocalY(int screenY, float scale) {
        return Math.round((screenY - getOriginY(scale)) / scale);
    }

    @Override
    public void initGui() {
        super.initGui();
        CrosshairConfig cfg = getCrosshair();
        hexField = new UiTextField(0, 0, 82, 18, "#76C945");
        hexField.setMaxLength(7);
        hexField.setText(UiDrawHelper.formatHexRgb(cfg.color));

        presetNameField = new UiTextField(0, 0, 128, 18, "Nombre preset...");
        presetNameField.setMaxLength(24);
        if (cfg.activePreset != null && !cfg.activePreset.isEmpty()) {
            presetNameField.setText(cfg.activePreset);
        }
    }

    @Override
    public void updateScreen() {
        super.updateScreen();
        if (hexField != null) hexField.tick();
        if (presetNameField != null) presetNameField.tick();
    }

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        ThemeManager theme = getTheme();
        CrosshairConfig cfg = getCrosshair();
        FontManager fm = FontManager.getInstance();

        UiDrawHelper.drawRect(0.0f, 0.0f, width, height, theme.getOverlayBackdrop());

        float scale = computeUiScale();
        float ox = getOriginX(scale);
        float oy = getOriginY(scale);
        int lmx = toLocalX(mouseX, scale);
        int lmy = toLocalY(mouseY, scale);

        GL11.glPushMatrix();
        try {
            GL11.glTranslatef(ox, oy, 0.0f);
            GL11.glScalef(scale, scale, 1.0f);
            drawPanel(ox, oy, scale, lmx, lmy, theme, cfg, fm);
        } finally {
            GL11.glPopMatrix();
        }
    }

    private void drawPanel(float ox, float oy, float scale, int mx, int my,
                           ThemeManager theme, CrosshairConfig cfg, FontManager fm) {
        UiDrawHelper.drawDropShadow(0.0f, 0.0f, PANEL_W, PANEL_H, 9.0f);
        UiDrawHelper.drawRoundedRect(0.0f, 0.0f, PANEL_W, PANEL_H, 9.0f, theme.getBackground());
        UiDrawHelper.drawRoundedBorder(0.0f, 0.0f, PANEL_W, PANEL_H, 9.0f, 1.0f, theme.getBorder());

        // Header
        UiDrawHelper.drawPearLogo(14.0f, 10.0f, 18.0f);
        fm.drawString("Editor de Mirilla", 38.0f, 14.0f, theme.getTextPrimary(), false);

        float backX = PANEL_W - 76.0f;
        UiDrawHelper.drawButton(backX, 10.0f, 64.0f, 18.0f, "Volver", false,
                UiDrawHelper.isHovered(mx, my, backX, 10.0f, 64.0f, 18.0f), theme);

        // Style selector row
        String activeStyle = (cfg.style == null ? "CROSS" : cfg.style).toUpperCase();
        float stX = 16.0f;
        float stY = 34.0f;
        float stW = 80.0f;
        for (int i = 0; i < STYLE_IDS.length; i++) {
            boolean sel = STYLE_IDS[i].equals(activeStyle);
            UiDrawHelper.drawButton(stX, stY, stW, 18.0f, STYLE_LABELS[i], sel,
                    UiDrawHelper.isHovered(mx, my, stX, stY, stW, 18.0f), theme);
            stX += stW + 5.0f;
        }

        // Left column: Canvas (CUSTOM) or Live Split Preview (Parametric)
        float leftX = 16.0f;
        float leftY = 62.0f;
        float boxSize = 196.0f;
        boolean isCustom = "CUSTOM".equals(activeStyle);

        UiDrawHelper.drawRoundedRect(leftX, leftY, boxSize, boxSize, 6.0f, theme.getSurface());
        UiDrawHelper.drawRoundedBorder(leftX, leftY, boxSize, boxSize, 6.0f, 1.0f, theme.getBorder());

        if (isCustom) {
            cfg.ensureBuffer();
            int grid = Math.max(1, cfg.gridSize);
            drawCustomCanvas(leftX + 4.0f, leftY + 4.0f, boxSize - 8.0f, grid, cfg, theme);

            float btnY = leftY + boxSize + 8.0f;
            UiDrawHelper.drawButton(leftX, btnY, 63.0f, 17.0f, "16x16", grid == 16,
                    UiDrawHelper.isHovered(mx, my, leftX, btnY, 63.0f, 17.0f), theme);
            UiDrawHelper.drawButton(leftX + 67.0f, btnY, 63.0f, 17.0f, "32x32", grid == 32,
                    UiDrawHelper.isHovered(mx, my, leftX + 67.0f, btnY, 63.0f, 17.0f), theme);
            UiDrawHelper.drawButton(leftX + 134.0f, btnY, 62.0f, 17.0f, "64x64", grid == 64,
                    UiDrawHelper.isHovered(mx, my, leftX + 134.0f, btnY, 62.0f, 17.0f), theme);

            float btnY2 = btnY + 21.0f;
            UiDrawHelper.drawButton(leftX, btnY2, 96.0f, 17.0f, "Cruz", false,
                    UiDrawHelper.isHovered(mx, my, leftX, btnY2, 96.0f, 17.0f), theme);
            UiDrawHelper.drawButton(leftX + 100.0f, btnY2, 96.0f, 17.0f, "Limpiar", false,
                    UiDrawHelper.isHovered(mx, my, leftX + 100.0f, btnY2, 96.0f, 17.0f), theme);
            fm.drawString("Izq: Pintar | Der: Borrar (" + grid + "x" + grid + ")", leftX, btnY2 + 21.0f, theme.getTextMuted(), false);
        } else {
            // Live 50/50 Dark/Light preview background
            UiDrawHelper.drawRoundedRect(leftX + 3.0f, leftY + 3.0f, boxSize - 6.0f, boxSize - 6.0f, 4.0f, 0xFF1A1F1A);
            UiDrawHelper.drawRect(leftX + boxSize * 0.5f, leftY + 3.0f, boxSize * 0.5f - 3.0f, boxSize - 6.0f, 0xFFDCE3DA);
            HUDManager.getInstance().getCrosshairRenderer().renderAt(
                    cfg, leftX + boxSize * 0.5f, leftY + boxSize * 0.5f, 2.0f, 0.0f, false);
            fm.drawString("Vista previa (2x) sobre oscuro/claro", leftX, leftY + boxSize + 12.0f, theme.getTextMuted(), false);
            fm.drawString("Pulsa 'Pintor' para dibujar pixeles", leftX, leftY + boxSize + 26.0f, theme.getTextMuted(), false);
        }

        if (!statusMessage.isEmpty()) {
            fm.drawString(statusMessage, leftX, PANEL_H - 18.0f, theme.getAccent(), false);
        }

        // Right column: Scrollable clipped controls
        float rx = 232.0f;
        float ry = 62.0f;
        float rw = PANEL_W - rx - 16.0f;
        float rh = PANEL_H - ry - 14.0f;

        UiDrawHelper.beginScissorFloat(ox + (rx - 2.0f) * scale, oy + ry * scale, (rw + 4.0f) * scale, rh * scale);
        float totalH = processRightControls(rx, ry - scrollOffset, rw, mx, my, theme, cfg, fm, false);
        UiDrawHelper.endScissor();

        maxScroll = Math.max(0.0f, totalH - rh + 12.0f);
        if (scrollOffset > maxScroll) scrollOffset = maxScroll;
        if (maxScroll > 0.0f) {
            float barX = PANEL_W - 8.0f;
            float thumbH = Math.max(22.0f, rh * (rh / (totalH + 12.0f)));
            float thumbY = ry + (rh - thumbH) * (scrollOffset / maxScroll);
            UiDrawHelper.drawRoundedRect(barX, thumbY, 3.0f, thumbH, 1.5f, theme.getBorder());
        }
    }

    private float processRightControls(float x, float y, float w, int mx, int my,
                                       ThemeManager theme, CrosshairConfig cfg, FontManager fm, boolean handleClick) {
        float startY = y;
        float halfW = (w - 10.0f) * 0.5f;

        // Toggles row 1 & 2
        if (toggleItem(x, y, halfW, "Activada", cfg.enabled, mx, my, theme, fm, handleClick)) {
            cfg.enabled = !cfg.enabled; return 0.0f;
        }
        if (toggleItem(x + halfW + 10.0f, y, halfW, "Ocultar F5", cfg.dynamicHideInF5, mx, my, theme, fm, handleClick)) {
            cfg.dynamicHideInF5 = !cfg.dynamicHideInF5; return 0.0f;
        }
        y += 18.0f;
        if (toggleItem(x, y, halfW, "Dinamica (mov/hit)", cfg.dynamic, mx, my, theme, fm, handleClick)) {
            cfg.dynamic = !cfg.dynamic; return 0.0f;
        }
        if (toggleItem(x + halfW + 10.0f, y, halfW, "Color entidad", cfg.targetEntityColorEnabled, mx, my, theme, fm, handleClick)) {
            cfg.targetEntityColorEnabled = !cfg.targetEntityColorEnabled; return 0.0f;
        }
        y += 18.0f;
        if (cfg.targetEntityColorEnabled) {
            if (!handleClick) fm.drawString("Color objetivo:", x, y + 3.0f, theme.getTextMuted(), false);
            if (swatchRow(x + 86.0f, y + 1.0f, cfg.targetEntityColor, mx, my, theme, handleClick, false)) {
                cfg.targetEntityColor = pickedSwatch;
                return 0.0f;
            }
            y += 18.0f;
        }

        // Geometry sliders
        if (sliderRow(x, y, w, "Largo: " + Math.round(cfg.lineLength), (cfg.lineLength - 1.0f) / 15.0f,
                4, mx, my, theme, fm, handleClick)) return 0.0f;
        y += 17.0f;
        if (sliderRow(x, y, w, "Grosor: " + Math.round(cfg.thickness), (cfg.thickness - 1.0f) / 5.0f,
                5, mx, my, theme, fm, handleClick)) return 0.0f;
        y += 17.0f;
        if (sliderRow(x, y, w, "Gap: " + Math.round(cfg.gap), cfg.gap / 12.0f,
                6, mx, my, theme, fm, handleClick)) return 0.0f;
        y += 19.0f;

        // Color RGB + Opacity + Hex
        int r = (cfg.color >> 16) & 0xFF;
        int g = (cfg.color >> 8) & 0xFF;
        int b = cfg.color & 0xFF;
        if (sliderRow(x, y, w, "R: " + r, r / 255.0f, 0, mx, my, theme, fm, handleClick)) return 0.0f;
        y += 16.0f;
        if (sliderRow(x, y, w, "G: " + g, g / 255.0f, 1, mx, my, theme, fm, handleClick)) return 0.0f;
        y += 16.0f;
        if (sliderRow(x, y, w, "B: " + b, b / 255.0f, 2, mx, my, theme, fm, handleClick)) return 0.0f;
        y += 16.0f;
        if (sliderRow(x, y, w, "Opac: " + Math.round(cfg.opacity * 100.0f) + "%", cfg.opacity, 3, mx, my, theme, fm, handleClick)) return 0.0f;
        y += 20.0f;

        hexField.setBounds(x + 28.0f, y, 82.0f, 18.0f);
        if (handleClick) {
            hexField.mouseClicked(mx, my, 0);
            if (UiDrawHelper.isHovered(mx, my, x + 114.0f, y, 52.0f, 18.0f)) {
                cfg.color = UiDrawHelper.parseHexColor(hexField.getText(), cfg.color);
                hexField.setText(UiDrawHelper.formatHexRgb(cfg.color));
                statusMessage = "Color aplicado";
                return 0.0f;
            }
            if (swatchRow(x + 172.0f, y + 2.0f, cfg.color, mx, my, theme, true, true)) {
                cfg.color = pickedSwatch;
                hexField.setText(UiDrawHelper.formatHexRgb(cfg.color));
                return 0.0f;
            }
        } else {
            fm.drawString("Hex:", x, y + 4.0f, theme.getTextMuted(), false);
            hexField.draw(theme);
            UiDrawHelper.drawButton(x + 114.0f, y, 52.0f, 18.0f, "Aplicar", false,
                    UiDrawHelper.isHovered(mx, my, x + 114.0f, y, 52.0f, 18.0f), theme);
            swatchRow(x + 172.0f, y + 2.0f, cfg.color, mx, my, theme, false, true);
        }
        y += 24.0f;

        // Outline section
        if (toggleItem(x, y, w, "Contorno (Outline)", cfg.outline, mx, my, theme, fm, handleClick)) {
            cfg.outline = !cfg.outline; return 0.0f;
        }
        y += 17.0f;
        if (cfg.outline) {
            if (sliderRow(x, y, w, String.format("Grosor cont: %.1f", cfg.outlineThickness),
                    (cfg.outlineThickness - 1.0f) / 2.0f, 7, mx, my, theme, fm, handleClick)) return 0.0f;
            y += 17.0f;
            if (!handleClick) fm.drawString("Color cont:", x, y + 3.0f, theme.getTextMuted(), false);
            if (swatchRow(x + 70.0f, y + 1.0f, cfg.outlineColor, mx, my, theme, handleClick, false)) {
                cfg.outlineColor = pickedSwatch;
                return 0.0f;
            }
            y += 18.0f;
        }

        // Center dot section
        if (toggleItem(x, y, w, "Punto central", cfg.centerDot, mx, my, theme, fm, handleClick)) {
            cfg.centerDot = !cfg.centerDot; return 0.0f;
        }
        y += 17.0f;
        if (cfg.centerDot) {
            if (sliderRow(x, y, w, "Tamano dot: " + Math.round(cfg.dotSize),
                    (cfg.dotSize - 1.0f) / 5.0f, 8, mx, my, theme, fm, handleClick)) return 0.0f;
            y += 17.0f;
            if (!handleClick) fm.drawString("Color dot:", x, y + 3.0f, theme.getTextMuted(), false);
            if (swatchRow(x + 70.0f, y + 1.0f, cfg.dotColor, mx, my, theme, handleClick, false)) {
                cfg.dotColor = pickedSwatch;
                return 0.0f;
            }
            y += 18.0f;
        }

        // Presets section
        y += 6.0f;
        if (!handleClick) {
            fm.drawString("Presets (pearhub/crosshairs/)", x, y, theme.getTextPrimary(), false);
        }
        y += 13.0f;
        presetNameField.setBounds(x, y, 134.0f, 18.0f);
        ProfileManager pm = PearHub.getInstance().getProfileManager();
        if (handleClick) {
            presetNameField.mouseClicked(mx, my, 0);
            if (UiDrawHelper.isHovered(mx, my, x + 140.0f, y, 54.0f, 18.0f)) {
                String name = presetNameField.getText().trim();
                if (!name.isEmpty()) {
                    cfg.activePreset = name;
                    pm.saveCrosshairPreset(name, cfg);
                    statusMessage = "Preset guardado: " + name;
                }
                return 0.0f;
            }
            if (UiDrawHelper.isHovered(mx, my, x + 198.0f, y, 52.0f, 18.0f)) {
                String name = presetNameField.getText().trim();
                if (!name.isEmpty()) {
                    pm.deleteCrosshairPreset(name);
                    statusMessage = "Preset borrado: " + name;
                }
                return 0.0f;
            }
        } else {
            presetNameField.draw(theme);
            UiDrawHelper.drawButton(x + 140.0f, y, 54.0f, 18.0f, "Guardar", true,
                    UiDrawHelper.isHovered(mx, my, x + 140.0f, y, 54.0f, 18.0f), theme);
            UiDrawHelper.drawButton(x + 198.0f, y, 52.0f, 18.0f, "Borrar", false,
                    UiDrawHelper.isHovered(mx, my, x + 198.0f, y, 52.0f, 18.0f), theme);
        }
        y += 24.0f;

        List<String> presets = pm.listCrosshairPresets();
        float chipX = x;
        for (int i = 0; i < presets.size() && i < 12; i++) {
            String name = presets.get(i);
            float cw = Math.min(110.0f, fm.getStringWidth(name) + 14.0f);
            if (chipX + cw > x + w) {
                chipX = x;
                y += 18.0f;
            }
            if (handleClick) {
                if (UiDrawHelper.isHovered(mx, my, chipX, y, cw, 15.0f)) {
                    CrosshairConfig loaded = pm.loadCrosshairPreset(name);
                    if (loaded != null) {
                        copyCrosshair(loaded, cfg);
                        cfg.activePreset = name;
                        presetNameField.setText(name);
                        hexField.setText(UiDrawHelper.formatHexRgb(cfg.color));
                        statusMessage = "Preset cargado: " + name;
                    }
                    return 0.0f;
                }
            } else {
                boolean active = name.equalsIgnoreCase(cfg.activePreset);
                boolean hov = UiDrawHelper.isHovered(mx, my, chipX, y, cw, 15.0f);
                UiDrawHelper.drawRoundedRect(chipX, y, cw, 15.0f, 3.0f,
                        active ? theme.getAccent() : (hov ? theme.getSurfaceElevated() : theme.getSurface()));
                if (!active) {
                    UiDrawHelper.drawRoundedBorder(chipX, y, cw, 15.0f, 3.0f, 1.0f, theme.getBorder());
                }
                fm.drawCenteredString(name, chipX + cw * 0.5f, y + 3.0f,
                        active ? 0xFF0E110E : theme.getTextPrimary(), false);
            }
            chipX += cw + 4.0f;
        }
        y += 22.0f;
        return y - startY;
    }

    private int pickedSwatch = 0;

    private boolean swatchRow(float x, float y, int current, int mx, int my,
                              ThemeManager theme, boolean handleClick, boolean compact) {
        int count = compact ? 6 : SWATCHES.length;
        float step = compact ? 15.0f : 16.0f;
        float sz = compact ? 12.0f : 13.0f;
        for (int i = 0; i < count; i++) {
            float sx = x + i * step;
            if (handleClick) {
                if (UiDrawHelper.isHovered(mx, my, sx, y, sz, sz)) {
                    pickedSwatch = SWATCHES[i];
                    return true;
                }
            } else {
                UiDrawHelper.drawRoundedRect(sx, y, sz, sz, 2.5f, SWATCHES[i]);
                if ((current & 0xFFFFFF) == (SWATCHES[i] & 0xFFFFFF)) {
                    UiDrawHelper.drawRoundedBorder(sx - 1.0f, y - 1.0f, sz + 2.0f, sz + 2.0f, 3.0f, 1.0f, theme.getAccent());
                }
            }
        }
        return false;
    }

    private boolean toggleItem(float x, float y, float w, String label, boolean on,
                               int mx, int my, ThemeManager theme, FontManager fm, boolean handleClick) {
        if (handleClick) {
            return UiDrawHelper.isHovered(mx, my, x, y - 1.0f, w, 15.0f);
        }
        fm.drawString(label, x, y + 2.0f, theme.getTextPrimary(), false);
        float sw = 26.0f;
        float sh = 12.0f;
        UiDrawHelper.drawToggleSwitch(x + w - sw, y + 1.0f, sw, sh, on,
                UiDrawHelper.isHovered(mx, my, x + w - sw, y + 1.0f, sw, sh), theme);
        return false;
    }

    private boolean sliderRow(float x, float y, float w, String label, float norm, int sliderId,
                              int mx, int my, ThemeManager theme, FontManager fm, boolean handleClick) {
        float sx = x + 84.0f;
        float sw = w - 88.0f;
        if (handleClick) {
            if (UiDrawHelper.isHovered(mx, my, sx - 4.0f, y - 2.0f, sw + 8.0f, 15.0f)) {
                draggingSlider = sliderId;
                dragX = sx;
                dragW = Math.max(1.0f, sw);
                updateSlider(sliderId, (mx - dragX) / dragW);
                return true;
            }
            return false;
        }
        fm.drawString(label, x, y + 2.0f, theme.getTextMuted(), false);
        UiDrawHelper.drawSlider(sx, y, sw, 11.0f, norm,
                UiDrawHelper.isHovered(mx, my, sx, y, sw, 11.0f), theme);
        return false;
    }

    @Override
    protected void mouseClicked(int rawMouseX, int rawMouseY, int mouseButton) {
        CrosshairConfig cfg = getCrosshair();
        ThemeManager theme = getTheme();
        FontManager fm = FontManager.getInstance();

        float scale = computeUiScale();
        int mx = toLocalX(rawMouseX, scale);
        int my = toLocalY(rawMouseY, scale);

        // Back button
        if (mouseButton == 0 && UiDrawHelper.isHovered(mx, my, PANEL_W - 76.0f, 10.0f, 64.0f, 18.0f)) {
            mc.displayGuiScreen(parentScreen);
            return;
        }

        // Style selector row
        if (mouseButton == 0) {
            float stX = 16.0f;
            float stY = 34.0f;
            float stW = 80.0f;
            for (int i = 0; i < STYLE_IDS.length; i++) {
                if (UiDrawHelper.isHovered(mx, my, stX, stY, stW, 18.0f)) {
                    cfg.style = STYLE_IDS[i];
                    statusMessage = "Estilo: " + STYLE_LABELS[i];
                    return;
                }
                stX += stW + 5.0f;
            }
        }

        // Left pixel grid when CUSTOM
        boolean isCustom = "CUSTOM".equalsIgnoreCase(cfg.style);
        float leftX = 16.0f;
        float leftY = 62.0f;
        float boxSize = 196.0f;
        if (isCustom) {
            if (UiDrawHelper.isHovered(mx, my, leftX + 4.0f, leftY + 4.0f, boxSize - 8.0f, boxSize - 8.0f)) {
                if (mouseButton == 0 || mouseButton == 1) {
                    paintButton = mouseButton;
                    lastPaintGx = -1;
                    lastPaintGy = -1;
                    applyCanvasPixel(mx, my, leftX + 4.0f, leftY + 4.0f, boxSize - 8.0f, mouseButton == 0);
                    return;
                }
            }
            if (mouseButton == 0) {
                float btnY = leftY + boxSize + 8.0f;
                if (UiDrawHelper.isHovered(mx, my, leftX, btnY, 63.0f, 17.0f)) {
                    cfg.resize(16); statusMessage = "Cuadricula 16x16"; return;
                }
                if (UiDrawHelper.isHovered(mx, my, leftX + 67.0f, btnY, 63.0f, 17.0f)) {
                    cfg.resize(32); statusMessage = "Cuadricula 32x32"; return;
                }
                if (UiDrawHelper.isHovered(mx, my, leftX + 134.0f, btnY, 62.0f, 17.0f)) {
                    cfg.resize(64); statusMessage = "Cuadricula 64x64"; return;
                }
                float btnY2 = btnY + 21.0f;
                if (UiDrawHelper.isHovered(mx, my, leftX, btnY2, 96.0f, 17.0f)) {
                    applyCrossTemplate(cfg); statusMessage = "Plantilla cruz aplicada"; return;
                }
                if (UiDrawHelper.isHovered(mx, my, leftX + 100.0f, btnY2, 96.0f, 17.0f)) {
                    cfg.clear(); statusMessage = "Lienzo limpiado"; return;
                }
            }
        }

        if (mouseButton != 0) {
            return;
        }

        float rx = 232.0f;
        float ry = 62.0f;
        float rw = PANEL_W - rx - 16.0f;
        float rh = PANEL_H - ry - 14.0f;
        if (UiDrawHelper.isHovered(mx, my, rx, ry, rw, rh)) {
            processRightControls(rx, ry - scrollOffset, rw, mx, my, theme, cfg, fm, true);
        }
    }

    @Override
    protected void mouseClickMove(int rawMouseX, int rawMouseY, int clickedMouseButton, long timeSinceLastClick) {
        float scale = computeUiScale();
        int mx = toLocalX(rawMouseX, scale);
        int my = toLocalY(rawMouseY, scale);

        if (paintButton == 0 || paintButton == 1) {
            float leftX = 16.0f + 4.0f;
            float leftY = 62.0f + 4.0f;
            float inner = 196.0f - 8.0f;
            if (UiDrawHelper.isHovered(mx, my, leftX, leftY, inner, inner)) {
                applyCanvasPixel(mx, my, leftX, leftY, inner, paintButton == 0);
            }
        } else if (draggingSlider >= 0 && clickedMouseButton == 0) {
            updateSlider(draggingSlider, (mx - dragX) / dragW);
        }
    }

    @Override
    protected void mouseReleased(int mouseX, int mouseY, int state) {
        if (state >= 0) {
            paintButton = -1;
            lastPaintGx = -1;
            lastPaintGy = -1;
            draggingSlider = -1;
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
        if (hexField != null && hexField.keyTyped(typedChar, keyCode)) {
            if (!hexField.isFocused()) {
                CrosshairConfig cfg = getCrosshair();
                cfg.color = UiDrawHelper.parseHexColor(hexField.getText(), cfg.color);
                hexField.setText(UiDrawHelper.formatHexRgb(cfg.color));
            }
            return;
        }
        if (presetNameField != null && presetNameField.keyTyped(typedChar, keyCode)) {
            return;
        }
        if (keyCode == 1) {
            mc.displayGuiScreen(parentScreen);
            return;
        }
        super.keyTyped(typedChar, keyCode);
    }

    private void drawCustomCanvas(float startX, float startY, float inner, int grid,
                                  CrosshairConfig cfg, ThemeManager theme) {
        float cell = inner / (float) grid;
        float gap = cell >= 8.0f ? 0.5f : (cell >= 4.0f ? 0.3f : 0.0f);
        float drawSize = Math.max(0.5f, cell - gap);
        int bgEven = theme.getSurfaceElevated();
        int bgOdd = theme.getBackground();
        int fillRgb = cfg.color | 0xFF000000;
        int guideColor = UiDrawHelper.withAlpha(theme.getAccent(), 60);

        GL11.glPushAttrib(GL11.GL_ENABLE_BIT | GL11.GL_COLOR_BUFFER_BIT | GL11.GL_CURRENT_BIT);
        try {
            GL11.glDisable(GL11.GL_TEXTURE_2D);
            GL11.glDisable(GL11.GL_LIGHTING);
            GL11.glEnable(GL11.GL_BLEND);
            GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);

            Tessellator t = Tessellator.instance;

            // Pass 1: checkerboard even cells
            UiDrawHelper.setGlColor(bgEven);
            t.startDrawingQuads();
            for (int gy = 0; gy < grid; gy++) {
                float cy = startY + gy * cell;
                for (int gx = 0; gx < grid; gx++) {
                    if (((gx + gy) & 1) != 0 || cfg.getPixel(gx, gy)) continue;
                    float cx = startX + gx * cell;
                    t.addVertex(cx, cy + drawSize, 0.0D);
                    t.addVertex(cx + drawSize, cy + drawSize, 0.0D);
                    t.addVertex(cx + drawSize, cy, 0.0D);
                    t.addVertex(cx, cy, 0.0D);
                }
            }
            t.draw();

            // Pass 2: checkerboard odd cells
            UiDrawHelper.setGlColor(bgOdd);
            t.startDrawingQuads();
            for (int gy = 0; gy < grid; gy++) {
                float cy = startY + gy * cell;
                for (int gx = 0; gx < grid; gx++) {
                    if (((gx + gy) & 1) == 0 || cfg.getPixel(gx, gy)) continue;
                    float cx = startX + gx * cell;
                    t.addVertex(cx, cy + drawSize, 0.0D);
                    t.addVertex(cx + drawSize, cy + drawSize, 0.0D);
                    t.addVertex(cx + drawSize, cy, 0.0D);
                    t.addVertex(cx, cy, 0.0D);
                }
            }
            t.draw();

            // Pass 3: active pixels
            UiDrawHelper.setGlColor(fillRgb);
            t.startDrawingQuads();
            for (int gy = 0; gy < grid; gy++) {
                float cy = startY + gy * cell;
                for (int gx = 0; gx < grid; gx++) {
                    if (!cfg.getPixel(gx, gy)) continue;
                    float cx = startX + gx * cell;
                    t.addVertex(cx, cy + drawSize, 0.0D);
                    t.addVertex(cx + drawSize, cy + drawSize, 0.0D);
                    t.addVertex(cx + drawSize, cy, 0.0D);
                    t.addVertex(cx, cy, 0.0D);
                }
            }
            t.draw();

            // Subtle center guide lines
            float midX = startX + inner * 0.5f;
            float midY = startY + inner * 0.5f;
            UiDrawHelper.setGlColor(guideColor);
            t.startDrawingQuads();
            t.addVertex(midX - 0.35f, startY + inner, 0.0D);
            t.addVertex(midX + 0.35f, startY + inner, 0.0D);
            t.addVertex(midX + 0.35f, startY, 0.0D);
            t.addVertex(midX - 0.35f, startY, 0.0D);
            t.addVertex(startX, midY + 0.35f, 0.0D);
            t.addVertex(startX + inner, midY + 0.35f, 0.0D);
            t.addVertex(startX + inner, midY - 0.35f, 0.0D);
            t.addVertex(startX, midY - 0.35f, 0.0D);
            t.draw();
        } finally {
            GL11.glColor4f(1.0f, 1.0f, 1.0f, 1.0f);
            GL11.glPopAttrib();
        }
    }

    private void applyCanvasPixel(int mouseX, int mouseY, float canvasX, float canvasY, float canvasSize, boolean value) {
        CrosshairConfig cfg = getCrosshair();
        cfg.ensureBuffer();
        int grid = Math.max(1, cfg.gridSize);
        int gx = Math.max(0, Math.min(grid - 1, (int) ((mouseX - canvasX) / (canvasSize / grid))));
        int gy = Math.max(0, Math.min(grid - 1, (int) ((mouseY - canvasY) / (canvasSize / grid))));
        if (lastPaintGx >= 0 && lastPaintGy >= 0) {
            drawPixelLine(cfg, lastPaintGx, lastPaintGy, gx, gy, value);
        } else {
            cfg.setPixel(gx, gy, value);
        }
        lastPaintGx = gx;
        lastPaintGy = gy;
    }

    private void drawPixelLine(CrosshairConfig cfg, int x0, int y0, int x1, int y1, boolean value) {
        int dx = Math.abs(x1 - x0);
        int dy = Math.abs(y1 - y0);
        int sx = x0 < x1 ? 1 : -1;
        int sy = y0 < y1 ? 1 : -1;
        int err = dx - dy;
        while (true) {
            cfg.setPixel(x0, y0, value);
            if (x0 == x1 && y0 == y1) {
                break;
            }
            int e2 = 2 * err;
            if (e2 > -dy) {
                err -= dy;
                x0 += sx;
            }
            if (e2 < dx) {
                err += dx;
                y0 += sy;
            }
        }
    }

    private void updateSlider(int sliderIdx, float norm) {
        float c = Math.max(0.0f, Math.min(1.0f, norm));
        CrosshairConfig cfg = getCrosshair();
        int r = (cfg.color >> 16) & 0xFF;
        int g = (cfg.color >> 8) & 0xFF;
        int b = cfg.color & 0xFF;

        switch (sliderIdx) {
            case 0: r = Math.round(c * 255.0f); cfg.color = 0xFF000000 | (r << 16) | (g << 8) | b; break;
            case 1: g = Math.round(c * 255.0f); cfg.color = 0xFF000000 | (r << 16) | (g << 8) | b; break;
            case 2: b = Math.round(c * 255.0f); cfg.color = 0xFF000000 | (r << 16) | (g << 8) | b; break;
            case 3: cfg.opacity = Math.max(0.1f, c); return;
            case 4: cfg.lineLength = Math.round(1.0f + c * 15.0f); return;
            case 5: cfg.thickness = Math.round(1.0f + c * 5.0f); return;
            case 6: cfg.gap = Math.round(c * 12.0f); return;
            case 7: cfg.outlineThickness = Math.round((1.0f + c * 2.0f) * 2.0f) * 0.5f; return;
            case 8: cfg.dotSize = Math.round(1.0f + c * 5.0f); return;
            default: return;
        }
        if (hexField != null) {
            hexField.setText(UiDrawHelper.formatHexRgb(cfg.color));
        }
    }

    private void applyCrossTemplate(CrosshairConfig cfg) {
        cfg.clear();
        int g = Math.max(1, cfg.gridSize);
        int c = g / 2;
        int gap = Math.max(1, g / 12);
        int arm = Math.max(3, g / 4);
        if ((g & 1) == 0) {
            int thickStart = c - 1;
            int thickEnd = c;
            for (int t = thickStart; t <= thickEnd; t++) {
                for (int i = gap; i < gap + arm; i++) {
                    cfg.setPixel(t, thickStart - i, true);
                    cfg.setPixel(t, thickEnd + i, true);
                    cfg.setPixel(thickStart - i, t, true);
                    cfg.setPixel(thickEnd + i, t, true);
                }
            }
        } else {
            for (int i = gap; i < gap + arm; i++) {
                cfg.setPixel(c - i, c, true);
                cfg.setPixel(c + i, c, true);
                cfg.setPixel(c, c - i, true);
                cfg.setPixel(c, c + i, true);
            }
        }
    }

    private void copyCrosshair(CrosshairConfig src, CrosshairConfig dst) {
        dst.enabled = src.enabled;
        dst.gridSize = src.gridSize > 0 ? src.gridSize : 16;
        dst.color = src.color;
        dst.opacity = src.opacity;
        dst.outline = src.outline;
        dst.dynamicHideInF5 = src.dynamicHideInF5;
        dst.pixels = src.pixels != null ? src.pixels.clone() : new boolean[dst.gridSize * dst.gridSize];
        dst.ensureBuffer();
        dst.style = (src.style != null && !src.style.isEmpty()) ? src.style : "CROSS";
        dst.lineLength = src.lineLength > 0 ? src.lineLength : 5.0f;
        dst.thickness = src.thickness > 0 ? src.thickness : 2.0f;
        dst.gap = Math.max(0.0f, src.gap);
        dst.outlineThickness = src.outlineThickness > 0 ? src.outlineThickness : 1.0f;
        dst.outlineColor = src.outlineColor != 0 ? src.outlineColor : 0xFF000000;
        dst.centerDot = src.centerDot;
        dst.dotSize = src.dotSize > 0 ? src.dotSize : 2.0f;
        dst.dotColor = src.dotColor != 0 ? src.dotColor : 0xFFFFFFFF;
        dst.dynamic = src.dynamic;
        dst.targetEntityColorEnabled = src.targetEntityColorEnabled;
        dst.targetEntityColor = src.targetEntityColor != 0 ? src.targetEntityColor : 0xFFEB5757;
    }

    @Override
    public void onGuiClosed() {
        PearHub.getInstance().getProfileManager().saveActiveProfile();
        super.onGuiClosed();
    }
}
