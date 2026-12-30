package com.pearhub.ui;

import com.pearhub.core.config.CrosshairConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.entity.EntityLivingBase;
import org.lwjgl.opengl.GL11;

/**
 * Renders PearHub custom crosshairs with parametric styles (CROSS, DOT, CIRCLE, SQUARE, TSHAPE)
 * and pixel-painted CUSTOM mode, supporting outline thickness/color, center dot, dynamic spread
 * on movement/attack, target entity color shift, and F5 third-person auto-hide.
 */
public class CrosshairRenderer {

    private float dynamicSpread = 0.0f;
    private long lastFrameNs = System.nanoTime();

    public void renderInGame(CrosshairConfig cfg) {
        if (cfg == null || !cfg.enabled) {
            return;
        }
        Minecraft mc = Minecraft.getMinecraft();
        if (mc == null || mc.gameSettings == null) {
            return;
        }
        if (cfg.dynamicHideInF5 && mc.gameSettings.thirdPersonView != 0) {
            return;
        }
        if (mc.gameSettings.showDebugInfo || mc.gameSettings.hideGUI) {
            return;
        }

        float spread = updateDynamicSpread(mc, cfg.dynamic);
        boolean targetingEntity = cfg.targetEntityColorEnabled
                && mc.objectMouseOver != null
                && mc.objectMouseOver.entityHit instanceof EntityLivingBase;

        ScaledResolution sr = new ScaledResolution(mc, mc.displayWidth, mc.displayHeight);
        float centerX = sr.getScaledWidth() * 0.5f;
        float centerY = sr.getScaledHeight() * 0.5f;
        renderAt(cfg, centerX, centerY, 1.0f, spread, targetingEntity);
    }

    private float updateDynamicSpread(Minecraft mc, boolean enabled) {
        long now = System.nanoTime();
        float dt = Math.min(0.1f, Math.max(0.001f, (now - lastFrameNs) / 1_000_000_000.0f));
        lastFrameNs = now;

        float target = 0.0f;
        if (enabled && mc != null && mc.thePlayer != null) {
            double vx = mc.thePlayer.motionX;
            double vz = mc.thePlayer.motionZ;
            double speed = Math.sqrt(vx * vx + vz * vz);
            target += (float) Math.min(6.0, speed * 22.0);
            if (!mc.thePlayer.onGround) {
                target += 3.0f;
            }
            if (mc.thePlayer.swingProgress > 0.0f) {
                target += (1.0f - mc.thePlayer.swingProgress) * 4.5f;
            }
        }
        dynamicSpread += (target - dynamicSpread) * Math.min(1.0f, dt * 16.0f);
        if (Math.abs(target - dynamicSpread) < 0.02f) {
            dynamicSpread = target;
        }
        return dynamicSpread;
    }

    public void renderAt(CrosshairConfig cfg, float centerX, float centerY, float scale) {
        renderAt(cfg, centerX, centerY, scale, 0.0f, false);
    }

    public void renderAt(CrosshairConfig cfg, float centerX, float centerY, float scale,
                         float spreadOffset, boolean targetingEntity) {
        if (cfg == null) {
            return;
        }

        String style = (cfg.style == null || cfg.style.trim().isEmpty())
                ? "CROSS" : cfg.style.trim().toUpperCase();
        float clampedOpacity = Math.max(0.05f, Math.min(1.0f, cfg.opacity));
        int alpha = Math.round(clampedOpacity * 255.0f);

        int baseRgb = targetingEntity ? cfg.targetEntityColor : cfg.color;
        int fillColor = UiDrawHelper.withAlpha(baseRgb, alpha);
        int outlineColor = UiDrawHelper.withAlpha(cfg.outlineColor, alpha);
        float outTh = Math.max(0.5f, cfg.outlineThickness) * scale;
        float thick = Math.max(1.0f, cfg.thickness) * scale;
        float len = Math.max(1.0f, cfg.lineLength) * scale;
        float gap = (Math.max(0.0f, cfg.gap) + Math.max(0.0f, spreadOffset)) * scale;

        GL11.glPushAttrib(GL11.GL_ENABLE_BIT | GL11.GL_COLOR_BUFFER_BIT | GL11.GL_CURRENT_BIT);
        GL11.glPushMatrix();
        try {
            if ("CUSTOM".equals(style)) {
                renderPixelGrid(cfg, centerX, centerY, scale, fillColor, outlineColor, outTh);
            } else if ("DOT".equals(style)) {
                float d = Math.max(1.0f, cfg.dotSize) * scale;
                drawOutlinedRect(centerX - d * 0.5f, centerY - d * 0.5f, d, d,
                        fillColor, cfg.outline, outTh, outlineColor);
            } else if ("CIRCLE".equals(style)) {
                float radius = Math.max(2.0f, gap + len * 0.65f);
                drawRing(centerX, centerY, radius, thick, fillColor, cfg.outline, outTh, outlineColor);
            } else if ("SQUARE".equals(style)) {
                float half = Math.max(2.0f, gap + len * 0.7f);
                float size = half * 2.0f;
                // 4 hollow bars
                drawOutlinedRect(centerX - half - thick * 0.5f, centerY - half - thick * 0.5f, size + thick, thick,
                        fillColor, cfg.outline, outTh, outlineColor);
                drawOutlinedRect(centerX - half - thick * 0.5f, centerY + half - thick * 0.5f, size + thick, thick,
                        fillColor, cfg.outline, outTh, outlineColor);
                drawOutlinedRect(centerX - half - thick * 0.5f, centerY - half + thick * 0.5f, thick, Math.max(0.0f, size - thick),
                        fillColor, cfg.outline, outTh, outlineColor);
                drawOutlinedRect(centerX + half - thick * 0.5f, centerY - half + thick * 0.5f, thick, Math.max(0.0f, size - thick),
                        fillColor, cfg.outline, outTh, outlineColor);
            } else {
                // CROSS or TSHAPE
                boolean topBar = !"TSHAPE".equals(style);
                // Left
                drawOutlinedRect(centerX - gap - len, centerY - thick * 0.5f, len, thick,
                        fillColor, cfg.outline, outTh, outlineColor);
                // Right
                drawOutlinedRect(centerX + gap, centerY - thick * 0.5f, len, thick,
                        fillColor, cfg.outline, outTh, outlineColor);
                // Bottom
                drawOutlinedRect(centerX - thick * 0.5f, centerY + gap, thick, len,
                        fillColor, cfg.outline, outTh, outlineColor);
                // Top (skipped for T-Shape)
                if (topBar) {
                    drawOutlinedRect(centerX - thick * 0.5f, centerY - gap - len, thick, len,
                            fillColor, cfg.outline, outTh, outlineColor);
                }
            }

            // Optional center dot layered cleanly on top (for non-DOT styles)
            if (cfg.centerDot && !"DOT".equals(style)) {
                float d = Math.max(1.0f, cfg.dotSize) * scale;
                int dotRgb = targetingEntity ? cfg.targetEntityColor : cfg.dotColor;
                drawOutlinedRect(centerX - d * 0.5f, centerY - d * 0.5f, d, d,
                        UiDrawHelper.withAlpha(dotRgb, alpha), cfg.outline, outTh, outlineColor);
            }
        } finally {
            GL11.glColor4f(1.0f, 1.0f, 1.0f, 1.0f);
            GL11.glPopMatrix();
            GL11.glPopAttrib();
        }
    }

    private void drawOutlinedRect(float x, float y, float w, float h,
                                  int fillColor, boolean outline, float outTh, int outlineColor) {
        if (w <= 0.0f || h <= 0.0f) {
            return;
        }
        if (outline && outTh > 0.0f) {
            UiDrawHelper.drawRect(x - outTh, y - outTh, w + outTh * 2.0f, h + outTh * 2.0f, outlineColor);
        }
        UiDrawHelper.drawRect(x, y, w, h, fillColor);
    }

    private void drawRing(float cx, float cy, float radius, float thickness,
                          int fillColor, boolean outline, float outTh, int outlineColor) {
        float half = thickness * 0.5f;
        if (outline && outTh > 0.0f) {
            drawAnnulus(cx, cy, Math.max(0.5f, radius - half - outTh), radius + half + outTh, outlineColor);
        }
        drawAnnulus(cx, cy, Math.max(0.5f, radius - half), radius + half, fillColor);
    }

    private void drawAnnulus(float cx, float cy, float rInner, float rOuter, int argb) {
        if (((argb >>> 24) & 0xFF) == 0) {
            return;
        }
        int segs = 40;
        GL11.glPushAttrib(GL11.GL_ENABLE_BIT | GL11.GL_COLOR_BUFFER_BIT | GL11.GL_CURRENT_BIT);
        try {
            GL11.glDisable(GL11.GL_TEXTURE_2D);
            GL11.glDisable(GL11.GL_LIGHTING);
            GL11.glEnable(GL11.GL_BLEND);
            GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
            GL11.glDisable(GL11.GL_CULL_FACE);
            UiDrawHelper.setGlColor(argb);
            GL11.glBegin(GL11.GL_TRIANGLE_STRIP);
            for (int i = 0; i <= segs; i++) {
                double a = (Math.PI * 2.0 * i) / segs;
                double cos = Math.cos(a);
                double sin = Math.sin(a);
                GL11.glVertex2d(cx + cos * rOuter, cy + sin * rOuter);
                GL11.glVertex2d(cx + cos * rInner, cy + sin * rInner);
            }
            GL11.glEnd();
        } finally {
            GL11.glColor4f(1.0f, 1.0f, 1.0f, 1.0f);
            GL11.glPopAttrib();
        }
    }

    private void renderPixelGrid(CrosshairConfig cfg, float centerX, float centerY, float pixelSize,
                                 int fillColor, int outlineColor, float outTh) {
        cfg.ensureBuffer();
        int grid = Math.max(1, cfg.gridSize);
        float cellSize = pixelSize * (16.0f / (float) grid);
        float half = (grid * cellSize) * 0.5f;
        float startX = centerX - half;
        float startY = centerY - half;
        float pxOut = Math.min(outTh, Math.max(0.25f, cellSize * Math.max(0.5f, cfg.outlineThickness)));

        GL11.glPushAttrib(GL11.GL_ENABLE_BIT | GL11.GL_COLOR_BUFFER_BIT | GL11.GL_CURRENT_BIT);
        try {
            GL11.glDisable(GL11.GL_TEXTURE_2D);
            GL11.glDisable(GL11.GL_LIGHTING);
            GL11.glEnable(GL11.GL_BLEND);
            GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);

            Tessellator t = Tessellator.instance;

            if (cfg.outline && pxOut > 0.0f && ((outlineColor >>> 24) & 0xFF) > 0) {
                UiDrawHelper.setGlColor(outlineColor);
                t.startDrawingQuads();
                for (int gy = 0; gy < grid; gy++) {
                    for (int gx = 0; gx < grid; gx++) {
                        if (!cfg.getPixel(gx, gy)) {
                            continue;
                        }
                        // Skip fully interior pixels to keep 64x64 outline rendering fast
                        if (cfg.getPixel(gx - 1, gy) && cfg.getPixel(gx + 1, gy)
                                && cfg.getPixel(gx, gy - 1) && cfg.getPixel(gx, gy + 1)) {
                            continue;
                        }
                        float px = startX + gx * cellSize - pxOut;
                        float py = startY + gy * cellSize - pxOut;
                        float pw = cellSize + pxOut * 2.0f;
                        t.addVertex(px, py + pw, 0.0D);
                        t.addVertex(px + pw, py + pw, 0.0D);
                        t.addVertex(px + pw, py, 0.0D);
                        t.addVertex(px, py, 0.0D);
                    }
                }
                t.draw();
            }

            if (((fillColor >>> 24) & 0xFF) > 0) {
                UiDrawHelper.setGlColor(fillColor);
                t.startDrawingQuads();
                for (int gy = 0; gy < grid; gy++) {
                    for (int gx = 0; gx < grid; gx++) {
                        if (!cfg.getPixel(gx, gy)) {
                            continue;
                        }
                        float px = startX + gx * cellSize;
                        float py = startY + gy * cellSize;
                        t.addVertex(px, py + cellSize, 0.0D);
                        t.addVertex(px + cellSize, py + cellSize, 0.0D);
                        t.addVertex(px + cellSize, py, 0.0D);
                        t.addVertex(px, py, 0.0D);
                    }
                }
                t.draw();
            }
        } finally {
            GL11.glColor4f(1.0f, 1.0f, 1.0f, 1.0f);
            GL11.glPopAttrib();
        }
    }
}
