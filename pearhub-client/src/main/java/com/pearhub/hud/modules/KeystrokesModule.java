package com.pearhub.hud.modules;

import com.pearhub.core.config.ModuleConfig;
import com.pearhub.hud.HUDManager;
import com.pearhub.hud.HUDModule;
import com.pearhub.ui.UiDrawHelper;
import net.minecraft.client.Minecraft;
import org.lwjgl.input.Mouse;
import org.lwjgl.opengl.GL11;

/**
 * Displays W, A, S, D, LMB, RMB, and Space keystrokes with smooth press pulse animations.
 * Borders are drawn individually on each key tile according to its own rectangle and scale,
 * with no outer enclosing box.
 */
public class KeystrokesModule extends HUDModule {

    private static final float KEY_SIZE = 22.0f;
    private static final float GAP = 2.0f;
    private static final float MOUSE_HEIGHT = 20.0f;
    private static final float SPACE_HEIGHT = 14.0f;
    private static final float OUTER_PAD = 2.0f;

    // Smooth press animation progress [0..1] for W, A, S, D, LMB, RMB, SPACE
    private final float[] anim = new float[7];
    private long lastFrameNs = System.nanoTime();

    public KeystrokesModule() {
        super("keystrokes", "Keystrokes", "Teclas W, A, S, D, LMB, RMB y Espacio con animacion suave", 8.0f, 54.0f, true);
    }

    @Override
    protected void applyDefaults(ModuleConfig cfg) {
        super.applyDefaults(cfg);
        cfg.setExtra("showMouseButtons", "true");
        cfg.setExtra("showCpsInKeys", "true");
        cfg.setExtra("showSpaceBar", "true");
        cfg.setExtra("pressedColor", "#76C945");
    }

    @Override
    protected boolean drawsDefaultFrame() {
        return false;
    }

    @Override
    protected boolean usesPerElementBorder() {
        return true;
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
    public boolean supportsPadding() {
        return false;
    }

    @Override
    public String getBorderOptionLabel() {
        return "Borde por tecla";
    }

    @Override
    public float getBaseWidth() {
        return OUTER_PAD * 2.0f + KEY_SIZE * 3.0f + GAP * 2.0f;
    }

    @Override
    public float getBaseHeight() {
        ModuleConfig cfg = getConfig();
        boolean showMouse = cfg.getExtraBool("showMouseButtons", true);
        boolean showSpace = cfg.getExtraBool("showSpaceBar", true);
        float h = OUTER_PAD * 2.0f + KEY_SIZE * 2.0f + GAP;
        if (showMouse) {
            h += GAP + MOUSE_HEIGHT;
        }
        if (showSpace) {
            h += GAP + SPACE_HEIGHT;
        }
        return h;
    }

    private void updateAnimations(boolean[] pressed) {
        long now = System.nanoTime();
        float dt = Math.min(0.1f, Math.max(0.001f, (now - lastFrameNs) / 1_000_000_000.0f));
        lastFrameNs = now;
        float speed = 14.0f;
        for (int i = 0; i < anim.length; i++) {
            float target = pressed[i] ? 1.0f : 0.0f;
            anim[i] += (target - anim[i]) * Math.min(1.0f, dt * speed);
            if (Math.abs(target - anim[i]) < 0.005f) {
                anim[i] = target;
            }
        }
    }

    @Override
    protected void renderContent(ModuleConfig cfg, boolean editMode) {
        Minecraft mc = Minecraft.getMinecraft();
        boolean[] pressed = new boolean[7];
        if (mc != null && mc.gameSettings != null && !editMode) {
            pressed[0] = mc.gameSettings.keyBindForward.getIsKeyPressed();
            pressed[1] = mc.gameSettings.keyBindLeft.getIsKeyPressed();
            pressed[2] = mc.gameSettings.keyBindBack.getIsKeyPressed();
            pressed[3] = mc.gameSettings.keyBindRight.getIsKeyPressed();
            pressed[4] = mc.gameSettings.keyBindAttack.getIsKeyPressed() || (mc.currentScreen == null && Mouse.isButtonDown(0));
            pressed[5] = mc.gameSettings.keyBindUseItem.getIsKeyPressed() || (mc.currentScreen == null && Mouse.isButtonDown(1));
            pressed[6] = mc.gameSettings.keyBindJump.getIsKeyPressed();
        }
        updateAnimations(pressed);

        int pressedRgb = UiDrawHelper.parseHexColor(cfg.getExtra("pressedColor", "#76C945"), 0xFF76C945);
        int tileBg = cfg.showBackground ? cfg.backgroundColor : UiDrawHelper.withAlpha(cfg.backgroundColor, 0);
        int pressedBg = UiDrawHelper.withAlpha(pressedRgb, cfg.showBackground ? 220 : 180);
        int textIdle = resolveTextColor(cfg);
        int textPressed = 0xFF0E110E;
        boolean shadow = useTextShadow(cfg);
        boolean showBorder = cfg.showBorder;
        float borderTh = Math.max(0.75f, cfg.borderThickness);
        int borderColor = cfg.borderColor;

        // Row 1: W
        float wX = OUTER_PAD + KEY_SIZE + GAP;
        float y = OUTER_PAD;
        drawKeyTile(cfg, wX, y, KEY_SIZE, KEY_SIZE, "W", null, anim[0],
                tileBg, pressedBg, textIdle, textPressed, shadow, showBorder, borderTh, borderColor);

        // Row 2: A, S, D
        y += KEY_SIZE + GAP;
        drawKeyTile(cfg, OUTER_PAD, y, KEY_SIZE, KEY_SIZE, "A", null, anim[1],
                tileBg, pressedBg, textIdle, textPressed, shadow, showBorder, borderTh, borderColor);
        drawKeyTile(cfg, OUTER_PAD + KEY_SIZE + GAP, y, KEY_SIZE, KEY_SIZE, "S", null, anim[2],
                tileBg, pressedBg, textIdle, textPressed, shadow, showBorder, borderTh, borderColor);
        drawKeyTile(cfg, OUTER_PAD + (KEY_SIZE + GAP) * 2.0f, y, KEY_SIZE, KEY_SIZE, "D", null, anim[3],
                tileBg, pressedBg, textIdle, textPressed, shadow, showBorder, borderTh, borderColor);

        // Row 3: LMB, RMB
        boolean showMouse = cfg.getExtraBool("showMouseButtons", true);
        boolean showCps = cfg.getExtraBool("showCpsInKeys", true);
        if (showMouse) {
            y += KEY_SIZE + GAP;
            float innerW = KEY_SIZE * 3.0f + GAP * 2.0f;
            float mouseW = (innerW - GAP) * 0.5f;
            String lSub = showCps ? (HUDManager.getInstance().getLeftCps() + " CPS") : null;
            String rSub = showCps ? (HUDManager.getInstance().getRightCps() + " CPS") : null;
            drawKeyTile(cfg, OUTER_PAD, y, mouseW, MOUSE_HEIGHT, "LMB", lSub, anim[4],
                    tileBg, pressedBg, textIdle, textPressed, shadow, showBorder, borderTh, borderColor);
            drawKeyTile(cfg, OUTER_PAD + mouseW + GAP, y, mouseW, MOUSE_HEIGHT, "RMB", rSub, anim[5],
                    tileBg, pressedBg, textIdle, textPressed, shadow, showBorder, borderTh, borderColor);
            y += MOUSE_HEIGHT;
        } else {
            y += KEY_SIZE;
        }

        // Row 4: SPACE
        boolean showSpace = cfg.getExtraBool("showSpaceBar", true);
        if (showSpace) {
            y += GAP;
            float spaceW = KEY_SIZE * 3.0f + GAP * 2.0f;
            drawSpaceTile(OUTER_PAD, y, spaceW, SPACE_HEIGHT, anim[6],
                    tileBg, pressedBg, textIdle, textPressed, showBorder, borderTh, borderColor);
        }
    }

    private void drawKeyTile(ModuleConfig cfg, float x, float y, float w, float h, String label, String sub, float p,
                             int idleBg, int pressedBg, int idleFg, int pressedFg, boolean shadow,
                             boolean showBorder, float borderTh, int borderColor) {
        int bg = UiDrawHelper.lerpColor(idleBg, pressedBg, p);
        int fg = UiDrawHelper.lerpColor(idleFg, pressedFg, p);
        float inset = p * 0.6f;
        float rx = x + inset;
        float ry = y + inset;
        float rw = w - inset * 2.0f;
        float rh = h - inset * 2.0f;

        UiDrawHelper.drawRoundedRect(rx, ry, rw, rh, 2.5f, bg);
        if (showBorder) {
            UiDrawHelper.drawRoundedBorder(rx, ry, rw, rh, 2.5f, borderTh, borderColor);
        }

        float fh = textHeight(cfg);
        if (sub == null) {
            drawModuleCenteredText(cfg, label, x + w * 0.5f, y + (h - fh) * 0.5f, fg, shadow && p < 0.5f);
        } else {
            drawModuleCenteredText(cfg, label, x + w * 0.5f, y + 2.0f, fg, shadow && p < 0.5f);
            GL11.glPushMatrix();
            float subScale = 0.65f;
            GL11.glTranslatef(x + w * 0.5f, y + h - fh * subScale - 1.5f, 0.0f);
            GL11.glScalef(subScale, subScale, 1.0f);
            drawModuleCenteredText(cfg, sub, 0.0f, 0.0f, fg, false);
            GL11.glPopMatrix();
        }
    }

    private void drawSpaceTile(float x, float y, float w, float h, float p,
                               int idleBg, int pressedBg, int idleFg, int pressedFg,
                               boolean showBorder, float borderTh, int borderColor) {
        int bg = UiDrawHelper.lerpColor(idleBg, pressedBg, p);
        int fg = UiDrawHelper.lerpColor(idleFg, pressedFg, p);
        float inset = p * 0.5f;
        float rx = x + inset;
        float ry = y + inset;
        float rw = w - inset * 2.0f;
        float rh = h - inset * 2.0f;

        UiDrawHelper.drawRoundedRect(rx, ry, rw, rh, 2.5f, bg);
        if (showBorder) {
            UiDrawHelper.drawRoundedBorder(rx, ry, rw, rh, 2.5f, borderTh, borderColor);
        }
        float barW = w * 0.45f;
        float barH = 1.6f;
        UiDrawHelper.drawRoundedRect(x + (w - barW) * 0.5f, y + (h - barH) * 0.5f, barW, barH, 0.8f, fg);
    }
}
