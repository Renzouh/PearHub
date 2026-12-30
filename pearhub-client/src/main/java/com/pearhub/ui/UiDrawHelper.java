package com.pearhub.ui;

import com.pearhub.core.ThemeManager;
import com.pearhub.font.FontManager;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.util.ResourceLocation;
import org.lwjgl.opengl.GL11;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * OpenGL 1.1 / Minecraft 1.7.10 drawing primitives with strict GL state hygiene
 * for full compatibility with OptiFine 1.7.10 HD U E7.
 */
public final class UiDrawHelper {

    public static final ResourceLocation LOGO_TEXTURE = new ResourceLocation("pearhub", "textures/pearhub-logo.png");
    public static final ResourceLocation INVENTORY_TEXTURE = new ResourceLocation("textures/gui/container/inventory.png");
    private static final String LOGO_CLASSPATH = "/assets/pearhub/textures/pearhub-logo.png";

    private static final int CORNER_SEGMENTS = 8;

    private static ResourceLocation cachedLogoLocation = null;
    private static boolean logoLoadFailed = false;
    private static final Set<String> loggedMissingTextures = new HashSet<String>();

    private UiDrawHelper() {
    }

    public static void setGlColor(int argb) {
        float a = ((argb >>> 24) & 0xFF) / 255.0f;
        float r = ((argb >>> 16) & 0xFF) / 255.0f;
        float g = ((argb >>> 8) & 0xFF) / 255.0f;
        float b = (argb & 0xFF) / 255.0f;
        GL11.glColor4f(r, g, b, a);
    }

    public static int withAlpha(int color, int alpha) {
        int a = Math.max(0, Math.min(255, alpha));
        return (a << 24) | (color & 0x00FFFFFF);
    }

    public static int lerpColor(int c1, int c2, float t) {
        float clamped = Math.max(0.0f, Math.min(1.0f, t));
        int a1 = (c1 >>> 24) & 0xFF;
        int r1 = (c1 >>> 16) & 0xFF;
        int g1 = (c1 >>> 8) & 0xFF;
        int b1 = c1 & 0xFF;

        int a2 = (c2 >>> 24) & 0xFF;
        int r2 = (c2 >>> 16) & 0xFF;
        int g2 = (c2 >>> 8) & 0xFF;
        int b2 = c2 & 0xFF;

        int a = Math.round(a1 + (a2 - a1) * clamped);
        int r = Math.round(r1 + (r2 - r1) * clamped);
        int g = Math.round(g1 + (g2 - g1) * clamped);
        int b = Math.round(b1 + (b2 - b1) * clamped);
        return (a << 24) | (r << 16) | (g << 8) | b;
    }

    public static boolean isHovered(int mouseX, int mouseY, float x, float y, float w, float h) {
        return mouseX >= x && mouseX <= x + w && mouseY >= y && mouseY <= y + h;
    }

    public static void drawRect(float x, float y, float w, float h, int argb) {
        if (w <= 0.0f || h <= 0.0f || ((argb >>> 24) & 0xFF) == 0) {
            return;
        }
        GL11.glPushAttrib(GL11.GL_ENABLE_BIT | GL11.GL_COLOR_BUFFER_BIT | GL11.GL_CURRENT_BIT);
        try {
            GL11.glDisable(GL11.GL_TEXTURE_2D);
            GL11.glDisable(GL11.GL_LIGHTING);
            GL11.glEnable(GL11.GL_BLEND);
            GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
            setGlColor(argb);

            Tessellator t = Tessellator.instance;
            t.startDrawingQuads();
            t.addVertex(x, y + h, 0.0D);
            t.addVertex(x + w, y + h, 0.0D);
            t.addVertex(x + w, y, 0.0D);
            t.addVertex(x, y, 0.0D);
            t.draw();
        } finally {
            GL11.glColor4f(1.0f, 1.0f, 1.0f, 1.0f);
            GL11.glPopAttrib();
        }
    }

    public static void drawBorder(float x, float y, float w, float h, float thickness, int argb) {
        if (w <= 0.0f || h <= 0.0f || thickness <= 0.0f || ((argb >>> 24) & 0xFF) == 0) {
            return;
        }
        float th = Math.min(thickness, Math.min(w, h) * 0.5f);
        // Top
        drawRect(x, y, w, th, argb);
        // Bottom
        drawRect(x, y + h - th, w, th, argb);
        // Left (between top and bottom to prevent double-alpha overlap)
        drawRect(x, y + th, th, Math.max(0.0f, h - th * 2.0f), argb);
        // Right
        drawRect(x + w - th, y + th, th, Math.max(0.0f, h - th * 2.0f), argb);
    }

    public static void drawRoundedRect(float x, float y, float w, float h, float radius, int argb) {
        if (w <= 0.0f || h <= 0.0f || ((argb >>> 24) & 0xFF) == 0) {
            return;
        }
        float r = Math.max(0.0f, Math.min(radius, Math.min(w, h) * 0.5f));
        if (r < 0.5f) {
            drawRect(x, y, w, h, argb);
            return;
        }

        GL11.glPushAttrib(GL11.GL_ENABLE_BIT | GL11.GL_COLOR_BUFFER_BIT | GL11.GL_CURRENT_BIT);
        try {
            GL11.glDisable(GL11.GL_TEXTURE_2D);
            GL11.glDisable(GL11.GL_LIGHTING);
            GL11.glEnable(GL11.GL_BLEND);
            GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
            GL11.glDisable(GL11.GL_CULL_FACE);
            setGlColor(argb);

            GL11.glBegin(GL11.GL_POLYGON);
            // Top-right corner
            addArcVertices(x + w - r, y + r, r, -Math.PI * 0.5, 0.0);
            // Bottom-right corner
            addArcVertices(x + w - r, y + h - r, r, 0.0, Math.PI * 0.5);
            // Bottom-left corner
            addArcVertices(x + r, y + h - r, r, Math.PI * 0.5, Math.PI);
            // Top-left corner
            addArcVertices(x + r, y + r, r, Math.PI, Math.PI * 1.5);
            GL11.glEnd();
        } finally {
            GL11.glColor4f(1.0f, 1.0f, 1.0f, 1.0f);
            GL11.glPopAttrib();
        }
    }

    /**
     * Draws a continuous, watertight rounded border around the full rectangle (x, y, w, h)
     * with no corner gaps at any thickness.
     */
    public static void drawRoundedBorder(float x, float y, float w, float h, float radius, float thickness, int argb) {
        if (w <= 0.0f || h <= 0.0f || thickness <= 0.0f || ((argb >>> 24) & 0xFF) == 0) {
            return;
        }
        float rOuter = Math.max(0.0f, Math.min(radius, Math.min(w, h) * 0.5f));
        if (rOuter < 0.5f) {
            drawBorder(x, y, w, h, thickness, argb);
            return;
        }
        float th = Math.min(thickness, Math.min(w, h) * 0.5f);
        float rInner = Math.max(0.0f, rOuter - th);

        GL11.glPushAttrib(GL11.GL_ENABLE_BIT | GL11.GL_COLOR_BUFFER_BIT | GL11.GL_CURRENT_BIT);
        try {
            GL11.glDisable(GL11.GL_TEXTURE_2D);
            GL11.glDisable(GL11.GL_LIGHTING);
            GL11.glEnable(GL11.GL_BLEND);
            GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
            GL11.glDisable(GL11.GL_CULL_FACE);
            setGlColor(argb);

            GL11.glBegin(GL11.GL_TRIANGLE_STRIP);
            emitCornerStrip(x + w - rOuter, y + rOuter, rOuter, rInner, -Math.PI * 0.5, 0.0);
            emitCornerStrip(x + w - rOuter, y + h - rOuter, rOuter, rInner, 0.0, Math.PI * 0.5);
            emitCornerStrip(x + rOuter, y + h - rOuter, rOuter, rInner, Math.PI * 0.5, Math.PI);
            emitCornerStrip(x + rOuter, y + rOuter, rOuter, rInner, Math.PI, Math.PI * 1.5);
            // Close the loop seamlessly back to the first outer/inner vertex
            GL11.glVertex2d(x + w - rOuter, y);
            GL11.glVertex2d(x + w - rOuter, y + th);
            GL11.glEnd();
        } finally {
            GL11.glColor4f(1.0f, 1.0f, 1.0f, 1.0f);
            GL11.glPopAttrib();
        }
    }

    private static void addArcVertices(float cx, float cy, float radius, double startAngle, double endAngle) {
        for (int i = 0; i <= CORNER_SEGMENTS; i++) {
            double angle = startAngle + (endAngle - startAngle) * ((double) i / CORNER_SEGMENTS);
            GL11.glVertex2d(cx + Math.cos(angle) * radius, cy + Math.sin(angle) * radius);
        }
    }

    private static void emitCornerStrip(float cx, float cy, float rOuter, float rInner, double startAngle, double endAngle) {
        for (int i = 0; i <= CORNER_SEGMENTS; i++) {
            double angle = startAngle + (endAngle - startAngle) * ((double) i / CORNER_SEGMENTS);
            double cos = Math.cos(angle);
            double sin = Math.sin(angle);
            GL11.glVertex2d(cx + cos * rOuter, cy + sin * rOuter);
            GL11.glVertex2d(cx + cos * rInner, cy + sin * rInner);
        }
    }

    public static void drawDropShadow(float x, float y, float w, float h, float radius) {
        for (int i = 3; i >= 1; i--) {
            float spread = i * 2.5f;
            int alpha = 18 - i * 4;
            drawRoundedRect(x - spread, y - spread + 1.5f, w + spread * 2.0f, h + spread * 2.0f,
                    radius + spread, withAlpha(0x000000, alpha));
        }
    }

    public static void drawToggleSwitch(float x, float y, float w, float h, boolean on, boolean hovered, ThemeManager theme) {
        int trackColor;
        if (on) {
            trackColor = hovered ? theme.getAccentHover() : theme.getAccent();
        } else {
            trackColor = hovered ? theme.getBorder() : theme.getSurfaceElevated();
        }
        float radius = h * 0.5f;
        drawRoundedRect(x, y, w, h, radius, trackColor);
        if (!on) {
            drawRoundedBorder(x, y, w, h, radius, 1.0f, theme.getBorder());
        }
        float knobSize = h - 4.0f;
        float knobX = on ? (x + w - knobSize - 2.0f) : (x + 2.0f);
        float knobY = y + 2.0f;
        int knobColor = on ? 0xFFFFFFFF : (theme.isDark() ? 0xFFD2DBD2 : 0xFF5C695C);
        drawRoundedRect(knobX, knobY, knobSize, knobSize, knobSize * 0.5f, knobColor);
    }

    public static void drawSlider(float x, float y, float w, float h, float normalized, boolean hovered, ThemeManager theme) {
        float clamped = Math.max(0.0f, Math.min(1.0f, normalized));
        float trackH = 4.0f;
        float trackY = y + (h - trackH) * 0.5f;
        drawRoundedRect(x, trackY, w, trackH, 2.0f, theme.getBorder());
        float fillW = Math.max(trackH, w * clamped);
        drawRoundedRect(x, trackY, fillW, trackH, 2.0f, hovered ? theme.getAccentHover() : theme.getAccent());

        float knobSize = 10.0f;
        float knobX = x + (w - knobSize) * clamped;
        float knobY = y + (h - knobSize) * 0.5f;
        drawRoundedRect(knobX, knobY, knobSize, knobSize, knobSize * 0.5f, 0xFFFFFFFF);
        drawRoundedBorder(knobX, knobY, knobSize, knobSize, knobSize * 0.5f, 1.0f, theme.getAccent());
    }

    public static void drawButton(float x, float y, float w, float h, String label, boolean primary, boolean hovered, ThemeManager theme) {
        int bg;
        int fg;
        if (primary) {
            bg = hovered ? theme.getAccentHover() : theme.getAccent();
            fg = 0xFF0E110E;
        } else {
            bg = hovered ? theme.getSurfaceElevated() : theme.getSurface();
            fg = theme.getTextPrimary();
        }
        drawRoundedRect(x, y, w, h, 4.0f, bg);
        if (!primary) {
            drawRoundedBorder(x, y, w, h, 4.0f, 1.0f, hovered ? theme.getAccent() : theme.getBorder());
        }
        FontManager fm = FontManager.getInstance();
        float textY = y + (h - fm.getFontHeight()) * 0.5f;
        fm.drawCenteredString(label, x + w * 0.5f, textY, fg, false);
    }

    public static boolean hasResource(Minecraft mc, ResourceLocation loc) {
        if (mc == null || loc == null || mc.getResourceManager() == null) {
            return false;
        }
        try {
            return mc.getResourceManager().getResource(loc) != null;
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static void logMissingOnce(String key, String detail) {
        if (loggedMissingTextures.add(key)) {
            System.out.println("[PearHub] Missing texture resource: " + detail);
        }
    }

    /**
     * Guards TextureManager.bindTexture so missing resources never render Minecraft's
     * purple-and-black missingTexture checkerboard.
     */
    public static boolean safeBindTexture(Minecraft mc, ResourceLocation loc) {
        if (mc == null || loc == null || mc.getTextureManager() == null) {
            return false;
        }
        try {
            if (mc.getTextureManager().getTexture(loc) == null && !hasResource(mc, loc)) {
                logMissingOnce(loc.toString(), loc.toString());
                return false;
            }
            mc.getTextureManager().bindTexture(loc);
            return true;
        } catch (Throwable t) {
            logMissingOnce(loc.toString(), loc.toString() + " (" + t + ")");
            return false;
        }
    }

    private static ResourceLocation resolvePearLogo(Minecraft mc) {
        if (mc == null || mc.getTextureManager() == null) {
            return null;
        }
        if (cachedLogoLocation != null) {
            if (cachedLogoLocation.equals(LOGO_TEXTURE) || mc.getTextureManager().getTexture(cachedLogoLocation) != null) {
                return cachedLogoLocation;
            }
            // Resource pack reload (F3+T) cleared dynamic texture; reload cleanly.
            cachedLogoLocation = null;
        }
        if (logoLoadFailed) {
            return null;
        }

        if (hasResource(mc, LOGO_TEXTURE)) {
            cachedLogoLocation = LOGO_TEXTURE;
            return cachedLogoLocation;
        }

        // Load directly from the client JAR classpath when LaunchWrapper does not expose assets as a ResourcePack
        InputStream in = null;
        try {
            in = UiDrawHelper.class.getResourceAsStream(LOGO_CLASSPATH);
            if (in == null && Thread.currentThread().getContextClassLoader() != null) {
                in = Thread.currentThread().getContextClassLoader()
                        .getResourceAsStream("assets/pearhub/textures/pearhub-logo.png");
            }
            if (in != null) {
                BufferedImage img = ImageIO.read(in);
                if (img != null) {
                    cachedLogoLocation = mc.getTextureManager()
                            .getDynamicTextureLocation("pearhub_logo", new DynamicTexture(img));
                    return cachedLogoLocation;
                }
            }
        } catch (Throwable t) {
            logMissingOnce("pearhub_logo", LOGO_CLASSPATH + " (" + t + ")");
            logoLoadFailed = true;
            return null;
        } finally {
            if (in != null) {
                try {
                    in.close();
                } catch (Throwable ignored) {
                }
            }
        }

        logoLoadFailed = true;
        logMissingOnce("pearhub_logo", LOGO_CLASSPATH + " (" + LOGO_TEXTURE + ")");
        return null;
    }

    private static void drawPearVectorFallback(float x, float y, float size) {
        drawRoundedRect(x + size * 0.22f, y + size * 0.36f, size * 0.56f, size * 0.56f, size * 0.28f, 0xFF76C945);
        drawRoundedRect(x + size * 0.32f, y + size * 0.20f, size * 0.36f, size * 0.34f, size * 0.18f, 0xFF76C945);
        drawRoundedRect(x + size * 0.48f, y + size * 0.06f, size * 0.18f, size * 0.12f, size * 0.06f, 0xFF5CE65C);
    }

    public static void drawPearLogo(float x, float y, float size) {
        Minecraft mc = Minecraft.getMinecraft();
        ResourceLocation tex = resolvePearLogo(mc);
        if (tex == null) {
            drawPearVectorFallback(x, y, size);
            return;
        }
        GL11.glPushAttrib(GL11.GL_ENABLE_BIT | GL11.GL_COLOR_BUFFER_BIT | GL11.GL_CURRENT_BIT | GL11.GL_TEXTURE_BIT);
        try {
            GL11.glEnable(GL11.GL_TEXTURE_2D);
            GL11.glDisable(GL11.GL_LIGHTING);
            GL11.glEnable(GL11.GL_BLEND);
            GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
            GL11.glColor4f(1.0f, 1.0f, 1.0f, 1.0f);
            mc.getTextureManager().bindTexture(tex);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_LINEAR);

            Tessellator t = Tessellator.instance;
            t.startDrawingQuads();
            t.addVertexWithUV(x, y + size, 0.0D, 0.0D, 1.0D);
            t.addVertexWithUV(x + size, y + size, 0.0D, 1.0D, 1.0D);
            t.addVertexWithUV(x + size, y, 0.0D, 1.0D, 0.0D);
            t.addVertexWithUV(x, y, 0.0D, 0.0D, 0.0D);
            t.draw();
        } catch (Throwable t) {
            logMissingOnce("pearhub_logo_draw", tex.toString() + " (" + t + ")");
            drawPearVectorFallback(x, y, size);
        } finally {
            GL11.glColor4f(1.0f, 1.0f, 1.0f, 1.0f);
            GL11.glPopAttrib();
        }
    }

    /**
     * Draws a wrapped, clamped hover tooltip inside [6..screenW-6] x [6..screenH-6]
     * using raw screen coordinates (outside any scaled GUI transform or scissor rect).
     */
    public static void drawTooltip(String text, int mouseX, int mouseY, int screenW, int screenH, ThemeManager theme) {
        if (text == null || text.trim().isEmpty()) {
            return;
        }
        FontManager fm = FontManager.getInstance();
        float maxTextW = Math.min(236.0f, Math.max(120.0f, screenW - 28.0f));
        List<String> lines = wrapTooltipLines(text, maxTextW, fm);
        if (lines.isEmpty()) {
            return;
        }

        float padX = 7.0f;
        float padY = 5.0f;
        float lineGap = 2.0f;
        float fh = fm.getFontHeight();

        float contentW = 0.0f;
        for (int i = 0; i < lines.size(); i++) {
            float lw = fm.getStringWidth(lines.get(i));
            if (lw > contentW) {
                contentW = lw;
            }
        }
        float boxW = contentW + padX * 2.0f;
        float boxH = lines.size() * fh + Math.max(0, lines.size() - 1) * lineGap + padY * 2.0f;

        float tx = mouseX + 10.0f;
        float ty = mouseY + 12.0f;
        if (tx + boxW > screenW - 6.0f) {
            tx = mouseX - boxW - 8.0f;
        }
        if (ty + boxH > screenH - 6.0f) {
            ty = mouseY - boxH - 8.0f;
        }
        tx = Math.max(6.0f, Math.min(Math.max(6.0f, screenW - boxW - 6.0f), tx));
        ty = Math.max(6.0f, Math.min(Math.max(6.0f, screenH - boxH - 6.0f), ty));

        drawDropShadow(tx, ty, boxW, boxH, 4.0f);
        drawRoundedRect(tx, ty, boxW, boxH, 4.0f, withAlpha(theme.getSurfaceElevated(), 246));
        drawRoundedBorder(tx, ty, boxW, boxH, 4.0f, 1.0f, withAlpha(theme.getAccent(), 190));

        float ly = ty + padY;
        for (int i = 0; i < lines.size(); i++) {
            int color = (i == 0) ? theme.getTextPrimary() : theme.getTextMuted();
            fm.drawString(lines.get(i), tx + padX, ly, color, false);
            ly += fh + lineGap;
        }
    }

    private static List<String> wrapTooltipLines(String text, float maxW, FontManager fm) {
        List<String> out = new ArrayList<String>();
        String[] paragraphs = text.split("\n");
        for (int p = 0; p < paragraphs.length; p++) {
            String para = paragraphs[p].trim();
            if (para.isEmpty()) {
                continue;
            }
            String[] words = para.split(" ");
            StringBuilder line = new StringBuilder();
            for (int w = 0; w < words.length; w++) {
                String word = words[w];
                String candidate = line.length() == 0 ? word : (line.toString() + " " + word);
                if (line.length() > 0 && fm.getStringWidth(candidate) > maxW) {
                    out.add(line.toString());
                    line.setLength(0);
                    line.append(word);
                } else {
                    if (line.length() > 0) {
                        line.append(' ');
                    }
                    line.append(word);
                }
            }
            if (line.length() > 0) {
                out.add(line.toString());
            }
        }
        return out;
    }

    public static void drawTexturedRect(float x, float y, float u, float v, float w, float h, float texW, float texH) {
        double u1 = u / texW;
        double v1 = v / texH;
        double u2 = (u + w) / texW;
        double v2 = (v + h) / texH;

        Tessellator t = Tessellator.instance;
        t.startDrawingQuads();
        t.addVertexWithUV(x, y + h, 0.0D, u1, v2);
        t.addVertexWithUV(x + w, y + h, 0.0D, u2, v2);
        t.addVertexWithUV(x + w, y, 0.0D, u2, v1);
        t.addVertexWithUV(x, y, 0.0D, u1, v1);
        t.draw();
    }

    public static void beginScissor(int x, int y, int width, int height) {
        beginScissorFloat((float) x, (float) y, (float) width, (float) height);
    }

    public static void beginScissorFloat(float x, float y, float width, float height) {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc == null) {
            return;
        }
        ScaledResolution sr = new ScaledResolution(mc, mc.displayWidth, mc.displayHeight);
        int factor = sr.getScaleFactor();
        int sx = (int) Math.floor(x * factor);
        int topPx = (int) Math.floor(y * factor);
        int bottomPx = (int) Math.ceil((y + height) * factor);
        int sy = mc.displayHeight - bottomPx;
        int sw = Math.max(0, (int) Math.ceil((x + width) * factor) - sx);
        int sh = Math.max(0, bottomPx - topPx);
        GL11.glEnable(GL11.GL_SCISSOR_TEST);
        GL11.glScissor(sx, sy, sw, sh);
    }

    public static void endScissor() {
        GL11.glDisable(GL11.GL_SCISSOR_TEST);
    }

    public static String formatHexRgb(int color) {
        return String.format("#%06X", color & 0x00FFFFFF);
    }

    public static int parseHexColor(String input, int fallback) {
        if (input == null) {
            return fallback;
        }
        String clean = input.trim();
        if (clean.startsWith("#")) {
            clean = clean.substring(1);
        }
        if (clean.startsWith("0x") || clean.startsWith("0X")) {
            clean = clean.substring(2);
        }
        try {
            if (clean.length() == 6) {
                int rgb = Integer.parseInt(clean, 16);
                return 0xFF000000 | rgb;
            }
            if (clean.length() == 8) {
                return (int) Long.parseLong(clean, 16);
            }
        } catch (NumberFormatException ignored) {
            // Fall through to fallback
        }
        return fallback;
    }
}
