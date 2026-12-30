package com.pearhub.font;

import net.minecraft.client.renderer.Tessellator;
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;

import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.nio.ByteBuffer;
import java.util.HashMap;
import java.util.Map;

/**
 * Custom TrueType/OpenType font renderer for Minecraft 1.7.10 with ASCII + Spanish glyph support,
 * optional anti-aliasing, real shadow rendering, and strict OpenGL state hygiene for OptiFine compatibility.
 */
public class CustomFontRenderer {

    private static final String EXTRA_CHARS =
            "\u00e1\u00e9\u00ed\u00f3\u00fa\u00c1\u00c9\u00cd\u00d3\u00da" + // áéíóúÁÉÍÓÚ
            "\u00f1\u00d1\u00bf\u00a1\u00fc\u00dc\u00b0\u2022\u00b7\u2014\u2013\u00ab\u00bb\u20ac"; // ñÑ¿¡üÜ°•·—–«»€

    private static final int[] MC_COLORS = new int[] {
            0x000000, 0x0000AA, 0x00AA00, 0x00AAAA,
            0xAA0000, 0xAA00AA, 0xFFAA00, 0xAAAAAA,
            0x555555, 0x5555FF, 0x55FF55, 0x55FFFF,
            0xFF5555, 0xFF55FF, 0xFFFF55, 0xFFFFFF
    };

    private static final float OVERSAMPLE = 2.0f;

    private final Font awtFont;
    private final float logicalSize;
    private final boolean antiAliasing;
    private final Map<Character, Glyph> glyphs = new HashMap<Character, Glyph>();

    private int textureId = -1;
    private int atlasWidth = 1024;
    private int atlasHeight = 1024;
    private float fontHeight = 9.0f;
    private boolean disposed = false;

    private static final class Glyph {
        final int x;
        final int y;
        final int width;
        final int height;
        final int advance;

        Glyph(int x, int y, int width, int height, int advance) {
            this.x = x;
            this.y = y;
            this.width = width;
            this.height = height;
            this.advance = advance;
        }
    }

    public CustomFontRenderer(Font baseFont, float logicalSize, boolean antiAliasing) {
        this.logicalSize = Math.max(8.0f, Math.min(36.0f, logicalSize));
        this.antiAliasing = antiAliasing;
        this.awtFont = baseFont.deriveFont(Font.PLAIN, this.logicalSize * OVERSAMPLE);
        buildAtlas();
    }

    private String buildCharset() {
        StringBuilder sb = new StringBuilder(160);
        for (char c = 32; c <= 126; c++) {
            sb.append(c);
        }
        sb.append(EXTRA_CHARS);
        return sb.toString();
    }

    private void buildAtlas() {
        String charset = buildCharset();

        // Measure font metrics on a scratch 1x1 image first
        BufferedImage scratch = new BufferedImage(1, 1, BufferedImage.TYPE_INT_ARGB);
        Graphics2D sg = scratch.createGraphics();
        applyHints(sg);
        sg.setFont(awtFont);
        FontMetrics fm = sg.getFontMetrics();

        int ascent = fm.getAscent();
        int descent = fm.getDescent();
        int lineHeight = Math.max(1, ascent + descent + 4);
        this.fontHeight = lineHeight / OVERSAMPLE;

        // Calculate required atlas dimensions (power of two)
        int padding = 4;
        int estArea = 0;
        for (int i = 0; i < charset.length(); i++) {
            int cw = Math.max(4, fm.charWidth(charset.charAt(i))) + padding * 2;
            estArea += cw * (lineHeight + padding * 2);
        }
        int dim = 512;
        while (dim * dim < estArea * 2 && dim < 2048) {
            dim *= 2;
        }
        this.atlasWidth = dim;
        this.atlasHeight = dim;
        sg.dispose();

        BufferedImage atlas = new BufferedImage(atlasWidth, atlasHeight, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = atlas.createGraphics();
        applyHints(g);
        g.setFont(awtFont);
        g.setColor(Color.WHITE);
        FontMetrics metrics = g.getFontMetrics();

        int cursorX = padding;
        int cursorY = padding;

        for (int i = 0; i < charset.length(); i++) {
            char ch = charset.charAt(i);
            int advance = Math.max(1, metrics.charWidth(ch));
            int glyphW = advance + 4;
            int glyphH = lineHeight;

            if (cursorX + glyphW + padding >= atlasWidth) {
                cursorX = padding;
                cursorY += glyphH + padding;
                if (cursorY + glyphH + padding >= atlasHeight) {
                    break;
                }
            }

            g.drawString(String.valueOf(ch), cursorX + 1, cursorY + ascent);
            glyphs.put(ch, new Glyph(cursorX, cursorY, glyphW, glyphH, advance));
            cursorX += glyphW + padding;
        }
        g.dispose();

        uploadTexture(atlas);
    }

    private void applyHints(Graphics2D g) {
        if (antiAliasing) {
            g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.setRenderingHint(RenderingHints.KEY_FRACTIONALMETRICS, RenderingHints.VALUE_FRACTIONALMETRICS_ON);
        } else {
            g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_OFF);
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_OFF);
            g.setRenderingHint(RenderingHints.KEY_FRACTIONALMETRICS, RenderingHints.VALUE_FRACTIONALMETRICS_OFF);
        }
    }

    private void uploadTexture(BufferedImage image) {
        int[] pixels = new int[atlasWidth * atlasHeight];
        image.getRGB(0, 0, atlasWidth, atlasHeight, pixels, 0, atlasWidth);

        ByteBuffer buffer = BufferUtils.createByteBuffer(atlasWidth * atlasHeight * 4);
        for (int i = 0; i < pixels.length; i++) {
            int argb = pixels[i];
            buffer.put((byte) ((argb >> 16) & 0xFF));
            buffer.put((byte) ((argb >> 8) & 0xFF));
            buffer.put((byte) (argb & 0xFF));
            buffer.put((byte) ((argb >> 24) & 0xFF));
        }
        buffer.flip();

        textureId = GL11.glGenTextures();
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, textureId);
        int filter = antiAliasing ? GL11.GL_LINEAR : GL11.GL_NEAREST;
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, filter);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, filter);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S, GL11.GL_CLAMP);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_T, GL11.GL_CLAMP);
        GL11.glTexImage2D(GL11.GL_TEXTURE_2D, 0, GL11.GL_RGBA8, atlasWidth, atlasHeight, 0,
                GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, buffer);
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, 0);
    }

    public void drawString(String text, float x, float y, int color) {
        drawString(text, x, y, color, false);
    }

    public void drawString(String text, float x, float y, int color, boolean shadow) {
        if (text == null || text.isEmpty() || disposed || textureId <= 0) {
            return;
        }
        if (shadow) {
            int alpha = (color >>> 24) & 0xFF;
            if (alpha == 0) {
                alpha = 255;
            }
            int shadowColor = (alpha << 24) | (((color & 0xFCFCFC) >> 2) & 0x3F3F3F);
            renderPass(text, x + 0.8f, y + 0.8f, shadowColor, true);
        }
        renderPass(text, x, y, color, false);
    }

    public void drawCenteredString(String text, float x, float y, int color, boolean shadow) {
        if (text == null || text.isEmpty()) {
            return;
        }
        drawString(text, x - (getStringWidth(text) * 0.5f), y, color, shadow);
    }

    private void renderPass(String text, float x, float y, int baseColor, boolean isShadow) {
        int baseAlpha = (baseColor >>> 24) & 0xFF;
        if (baseAlpha == 0) {
            baseAlpha = 255;
        }
        int currentColor = (baseAlpha << 24) | (baseColor & 0x00FFFFFF);
        boolean bold = false;

        GL11.glPushAttrib(GL11.GL_ENABLE_BIT | GL11.GL_COLOR_BUFFER_BIT | GL11.GL_CURRENT_BIT | GL11.GL_TEXTURE_BIT);
        GL11.glPushMatrix();
        try {
            GL11.glEnable(GL11.GL_TEXTURE_2D);
            GL11.glDisable(GL11.GL_LIGHTING);
            GL11.glEnable(GL11.GL_BLEND);
            GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
            GL11.glEnable(GL11.GL_ALPHA_TEST);
            GL11.glAlphaFunc(GL11.GL_GREATER, 0.01f);
            GL11.glBindTexture(GL11.GL_TEXTURE_2D, textureId);

            GL11.glTranslatef(x, y, 0.0f);
            GL11.glScalef(1.0f / OVERSAMPLE, 1.0f / OVERSAMPLE, 1.0f);

            setGlColor(currentColor);

            float drawX = 0.0f;
            float invW = 1.0f / (float) atlasWidth;
            float invH = 1.0f / (float) atlasHeight;

            Tessellator t = Tessellator.instance;
            t.startDrawingQuads();

            int len = text.length();
            for (int i = 0; i < len; i++) {
                char c = text.charAt(i);
                if (c == '\u00a7' && i + 1 < len) {
                    char code = Character.toLowerCase(text.charAt(i + 1));
                    i++;
                    int idx = "0123456789abcdef".indexOf(code);
                    if (idx >= 0) {
                        t.draw();
                        int rgb = MC_COLORS[idx];
                        if (isShadow) {
                            rgb = ((rgb & 0xFCFCFC) >> 2) & 0x3F3F3F;
                        }
                        currentColor = (baseAlpha << 24) | rgb;
                        setGlColor(currentColor);
                        bold = false;
                        t.startDrawingQuads();
                    } else if (code == 'l') {
                        bold = true;
                    } else if (code == 'r') {
                        t.draw();
                        currentColor = (baseAlpha << 24) | (baseColor & 0x00FFFFFF);
                        setGlColor(currentColor);
                        bold = false;
                        t.startDrawingQuads();
                    }
                    continue;
                }

                Glyph glyph = glyphs.get(c);
                if (glyph == null) {
                    glyph = glyphs.get('?');
                }
                if (glyph == null) {
                    continue;
                }

                emitGlyph(t, glyph, drawX, 0.0f, invW, invH);
                if (bold) {
                    emitGlyph(t, glyph, drawX + 1.2f, 0.0f, invW, invH);
                    drawX += 1.0f;
                }
                drawX += glyph.advance;
            }

            t.draw();
        } finally {
            GL11.glColor4f(1.0f, 1.0f, 1.0f, 1.0f);
            GL11.glPopMatrix();
            GL11.glPopAttrib();
        }
    }

    private void emitGlyph(Tessellator t, Glyph g, float x, float y, float invW, float invH) {
        double u1 = g.x * invW;
        double v1 = g.y * invH;
        double u2 = (g.x + g.width) * invW;
        double v2 = (g.y + g.height) * invH;

        t.addVertexWithUV(x, y + g.height, 0.0D, u1, v2);
        t.addVertexWithUV(x + g.width, y + g.height, 0.0D, u2, v2);
        t.addVertexWithUV(x + g.width, y, 0.0D, u2, v1);
        t.addVertexWithUV(x, y, 0.0D, u1, v1);
    }

    private void setGlColor(int argb) {
        float a = ((argb >>> 24) & 0xFF) / 255.0f;
        float r = ((argb >>> 16) & 0xFF) / 255.0f;
        float g = ((argb >>> 8) & 0xFF) / 255.0f;
        float b = (argb & 0xFF) / 255.0f;
        GL11.glColor4f(r, g, b, a);
    }

    public float getStringWidth(String text) {
        if (text == null || text.isEmpty()) {
            return 0.0f;
        }
        float width = 0.0f;
        boolean bold = false;
        int len = text.length();
        for (int i = 0; i < len; i++) {
            char c = text.charAt(i);
            if (c == '\u00a7' && i + 1 < len) {
                char code = Character.toLowerCase(text.charAt(i + 1));
                i++;
                if (code == 'l') {
                    bold = true;
                } else if ("0123456789abcdefr".indexOf(code) >= 0) {
                    bold = false;
                }
                continue;
            }
            Glyph glyph = glyphs.get(c);
            if (glyph == null) {
                glyph = glyphs.get('?');
            }
            if (glyph != null) {
                width += glyph.advance + (bold ? 1.0f : 0.0f);
            }
        }
        return width / OVERSAMPLE;
    }

    public float getFontHeight() {
        return fontHeight;
    }

    public float getLogicalSize() {
        return logicalSize;
    }

    public boolean isAntiAliasing() {
        return antiAliasing;
    }

    public void dispose() {
        if (!disposed) {
            disposed = true;
            if (textureId > 0) {
                GL11.glDeleteTextures(textureId);
                textureId = -1;
            }
            glyphs.clear();
        }
    }
}
