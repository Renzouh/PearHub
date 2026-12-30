package com.pearhub.font;

import com.pearhub.core.PearHub;
import com.pearhub.core.config.FontConfig;
import com.pearhub.core.config.PearHubProfile;
import net.minecraft.client.Minecraft;
import org.lwjgl.opengl.GL11;

import java.awt.Font;
import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Scans run/pearhub/fonts for .ttf/.otf font files, exposes lightweight built-in font presets,
 * caches CustomFontRenderer atlases in a bounded LRU cache on the render thread, and falls back
 * seamlessly to Minecraft 1.7.10's vanilla FontRenderer.
 */
public class FontManager {

    public static final String VANILLA_FONT = "Vanilla";
    public static final String INHERIT_GLOBAL = "Global";
    private static final int MAX_CACHE_ENTRIES = 12;

    private static final FontManager INSTANCE = new FontManager();

    private static final class BuiltinFontSpec {
        final String displayName;
        final String[] candidateFiles;
        final String logicalFamily;
        final int awtStyle;

        BuiltinFontSpec(String displayName, String[] candidateFiles, String logicalFamily, int awtStyle) {
            this.displayName = displayName;
            this.candidateFiles = candidateFiles;
            this.logicalFamily = logicalFamily;
            this.awtStyle = awtStyle;
        }
    }

    private final Map<String, File> discoveredFonts = new LinkedHashMap<String, File>();
    private final Map<String, BuiltinFontSpec> builtinPresets = new LinkedHashMap<String, BuiltinFontSpec>();
    private final LinkedHashMap<String, CustomFontRenderer> rendererCache =
            new LinkedHashMap<String, CustomFontRenderer>(16, 0.75f, true);
    private final Set<String> failedFonts = new HashSet<String>();

    private boolean needsClearCache = false;

    private FontManager() {
        registerBuiltinPresets();
    }

    public static FontManager getInstance() {
        return INSTANCE;
    }

    private void registerBuiltinPresets() {
        builtinPresets.clear();
        builtinPresets.put("Sans", new BuiltinFontSpec("Sans", new String[] { "segoeui.ttf" }, Font.SANS_SERIF, Font.PLAIN));
        builtinPresets.put("Sans Bold", new BuiltinFontSpec("Sans Bold", new String[] { "segoeuib.ttf" }, Font.SANS_SERIF, Font.BOLD));
        builtinPresets.put("Mono", new BuiltinFontSpec("Mono", new String[] { "consola.ttf" }, Font.MONOSPACED, Font.PLAIN));
        builtinPresets.put("Geometric", new BuiltinFontSpec("Geometric", new String[] { "bahnschrift.ttf", "arial.ttf" }, Font.SANS_SERIF, Font.PLAIN));
        builtinPresets.put("Serif", new BuiltinFontSpec("Serif", new String[] { "georgia.ttf" }, Font.SERIF, Font.PLAIN));
    }

    public void init() {
        rescanFonts();
        markDirty();
    }

    public void rescanFonts() {
        registerBuiltinPresets();
        discoveredFonts.clear();
        PearHub hub = PearHub.getInstance();
        if (hub == null) {
            return;
        }
        File dir = hub.getFontsDir();
        if (dir == null) {
            return;
        }
        if (!dir.exists()) {
            dir.mkdirs();
        }
        File[] files = dir.listFiles();
        if (files == null) {
            return;
        }
        List<File> matches = new ArrayList<File>();
        for (File file : files) {
            if (file.isFile()) {
                String lower = file.getName().toLowerCase(Locale.ROOT);
                if (lower.endsWith(".ttf") || lower.endsWith(".otf")) {
                    matches.add(file);
                }
            }
        }
        Collections.sort(matches, new java.util.Comparator<File>() {
            @Override
            public int compare(File a, File b) {
                return a.getName().compareToIgnoreCase(b.getName());
            }
        });
        for (File file : matches) {
            String displayName = stripExtension(file.getName());
            if (!VANILLA_FONT.equalsIgnoreCase(displayName) && !INHERIT_GLOBAL.equalsIgnoreCase(displayName)) {
                discoveredFonts.put(displayName, file);
            }
        }
        markDirty();
    }

    private String stripExtension(String filename) {
        int dot = filename.lastIndexOf('.');
        return dot > 0 ? filename.substring(0, dot) : filename;
    }

    public boolean isCustomFileFont(String name) {
        if (name == null) {
            return false;
        }
        if (discoveredFonts.containsKey(name)) {
            return true;
        }
        for (Map.Entry<String, File> entry : discoveredFonts.entrySet()) {
            if (entry.getKey().equalsIgnoreCase(name) || entry.getValue().getName().equalsIgnoreCase(name)) {
                return true;
            }
        }
        return false;
    }

    public boolean isBuiltinPresetFont(String name) {
        if (name == null) {
            return false;
        }
        for (String key : builtinPresets.keySet()) {
            if (key.equalsIgnoreCase(name)) {
                return true;
            }
        }
        return false;
    }

    public List<String> getAvailableFontNames() {
        List<String> names = new ArrayList<String>();
        Set<String> seen = new HashSet<String>();
        names.add(VANILLA_FONT);
        seen.add(VANILLA_FONT.toLowerCase(Locale.ROOT));

        for (String preset : builtinPresets.keySet()) {
            String lower = preset.toLowerCase(Locale.ROOT);
            if (seen.add(lower)) {
                names.add(preset);
            }
        }
        for (String custom : discoveredFonts.keySet()) {
            String lower = custom.toLowerCase(Locale.ROOT);
            if (seen.add(lower)) {
                names.add(custom);
            }
        }
        return names;
    }

    public List<String> getModuleFontOptions() {
        List<String> options = new ArrayList<String>();
        options.add(INHERIT_GLOBAL);
        options.addAll(getAvailableFontNames());
        return options;
    }

    public void markDirty() {
        this.needsClearCache = true;
    }

    public FontConfig getActiveFontConfig() {
        PearHub hub = PearHub.getInstance();
        if (hub != null && hub.getProfileManager() != null) {
            PearHubProfile profile = hub.getProfileManager().getActiveProfile();
            if (profile != null && profile.font != null) {
                return profile.font;
            }
        }
        FontConfig fallback = new FontConfig();
        fallback.selectedFont = VANILLA_FONT;
        fallback.fontSize = 18.0f;
        fallback.shadow = true;
        fallback.antiAliasing = true;
        return fallback;
    }

    public String resolveEffectiveFontName(String fontOverride) {
        if (fontOverride != null) {
            String trimmed = fontOverride.trim();
            if (!trimmed.isEmpty() && !INHERIT_GLOBAL.equalsIgnoreCase(trimmed)) {
                return trimmed;
            }
        }
        FontConfig cfg = getActiveFontConfig();
        String global = cfg.selectedFont;
        if (global == null || global.trim().isEmpty() || INHERIT_GLOBAL.equalsIgnoreCase(global.trim())) {
            return VANILLA_FONT;
        }
        return global.trim();
    }

    private void clearCacheOnRenderThread() {
        for (CustomFontRenderer renderer : rendererCache.values()) {
            if (renderer != null) {
                renderer.dispose();
            }
        }
        rendererCache.clear();
        failedFonts.clear();
    }

    private void evictOverflow() {
        while (rendererCache.size() > MAX_CACHE_ENTRIES) {
            Iterator<Map.Entry<String, CustomFontRenderer>> it = rendererCache.entrySet().iterator();
            if (!it.hasNext()) {
                break;
            }
            Map.Entry<String, CustomFontRenderer> eldest = it.next();
            it.remove();
            if (eldest.getValue() != null) {
                eldest.getValue().dispose();
            }
        }
    }

    /**
     * Resolves and caches a CustomFontRenderer for the given override on the GL render thread.
     * Returns null when Minecraft's vanilla FontRenderer should be used.
     */
    private CustomFontRenderer resolveRenderer(String fontOverride) {
        if (needsClearCache) {
            needsClearCache = false;
            clearCacheOnRenderThread();
        }

        String effective = resolveEffectiveFontName(fontOverride);
        if (VANILLA_FONT.equalsIgnoreCase(effective)) {
            return null;
        }

        FontConfig cfg = getActiveFontConfig();
        float desiredSize = Math.max(8.0f, Math.min(36.0f, cfg.fontSize > 0 ? cfg.fontSize : 18.0f));
        boolean desiredAA = cfg.antiAliasing;
        String key = effective.toLowerCase(Locale.ROOT) + "|" + Math.round(desiredSize * 10.0f) + "|" + desiredAA;

        if (rendererCache.containsKey(key)) {
            return rendererCache.get(key);
        }
        if (failedFonts.contains(key)) {
            return null;
        }

        float renderPx = desiredSize * 0.62f;
        Font awt = loadAwtFont(effective);
        if (awt == null) {
            failedFonts.add(key);
            return null;
        }

        try {
            CustomFontRenderer renderer = new CustomFontRenderer(awt, renderPx, desiredAA);
            rendererCache.put(key, renderer);
            evictOverflow();
            return renderer;
        } catch (Throwable ignored) {
            failedFonts.add(key);
            return null;
        }
    }

    private Font loadAwtFont(String name) {
        // 1. User-supplied .ttf/.otf in run/pearhub/fonts/ overrides any built-in preset with the same name
        File userFile = findUserFontFile(name);
        if (userFile != null && userFile.exists()) {
            try {
                return Font.createFont(Font.TRUETYPE_FONT, userFile);
            } catch (Throwable ignored) {
                return null;
            }
        }

        // 2. Built-in preset (Windows system TTF if present, otherwise AWT logical family)
        BuiltinFontSpec spec = findBuiltinPreset(name);
        if (spec != null) {
            String winDir = System.getenv("WINDIR");
            if (winDir == null || winDir.trim().isEmpty()) {
                winDir = "C:\\Windows";
            }
            File fontsDir = new File(winDir, "Fonts");
            for (String candidate : spec.candidateFiles) {
                File f = new File(fontsDir, candidate);
                if (f.isFile()) {
                    try {
                        return Font.createFont(Font.TRUETYPE_FONT, f);
                    } catch (Throwable ignored) {
                        // Try next candidate or logical fallback
                    }
                }
            }
            try {
                return new Font(spec.logicalFamily, spec.awtStyle, 18);
            } catch (Throwable ignored) {
                return null;
            }
        }

        return null;
    }

    private File findUserFontFile(String name) {
        File direct = discoveredFonts.get(name);
        if (direct != null) {
            return direct;
        }
        for (Map.Entry<String, File> entry : discoveredFonts.entrySet()) {
            if (entry.getKey().equalsIgnoreCase(name) || entry.getValue().getName().equalsIgnoreCase(name)) {
                return entry.getValue();
            }
        }
        return null;
    }

    private BuiltinFontSpec findBuiltinPreset(String name) {
        BuiltinFontSpec direct = builtinPresets.get(name);
        if (direct != null) {
            return direct;
        }
        for (Map.Entry<String, BuiltinFontSpec> entry : builtinPresets.entrySet()) {
            if (entry.getKey().equalsIgnoreCase(name)) {
                return entry.getValue();
            }
        }
        return null;
    }

    public boolean isUsingCustomFont() {
        return resolveRenderer(null) != null;
    }

    public void drawString(String text, float x, float y, int color) {
        drawString(null, text, x, y, color, getActiveFontConfig().shadow);
    }

    public void drawString(String text, float x, float y, int color, boolean shadow) {
        drawString(null, text, x, y, color, shadow);
    }

    public void drawString(String fontOverride, String text, float x, float y, int color, boolean shadow) {
        if (text == null || text.isEmpty()) {
            return;
        }
        CustomFontRenderer renderer = resolveRenderer(fontOverride);
        if (renderer != null) {
            renderer.drawString(text, x, y, color, shadow);
        } else {
            Minecraft mc = Minecraft.getMinecraft();
            if (mc != null && mc.fontRendererObj != null) {
                GL11.glPushAttrib(GL11.GL_ENABLE_BIT | GL11.GL_COLOR_BUFFER_BIT | GL11.GL_CURRENT_BIT);
                GL11.glEnable(GL11.GL_BLEND);
                GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
                mc.fontRendererObj.drawString(text, Math.round(x), Math.round(y), color, shadow);
                GL11.glColor4f(1.0f, 1.0f, 1.0f, 1.0f);
                GL11.glPopAttrib();
            }
        }
    }

    public void drawCenteredString(String text, float x, float y, int color) {
        drawCenteredString(null, text, x, y, color, getActiveFontConfig().shadow);
    }

    public void drawCenteredString(String text, float x, float y, int color, boolean shadow) {
        drawCenteredString(null, text, x, y, color, shadow);
    }

    public void drawCenteredString(String fontOverride, String text, float x, float y, int color, boolean shadow) {
        if (text == null || text.isEmpty()) {
            return;
        }
        drawString(fontOverride, text, x - (getStringWidth(fontOverride, text) * 0.5f), y, color, shadow);
    }

    public float getStringWidth(String text) {
        return getStringWidth(null, text);
    }

    public float getStringWidth(String fontOverride, String text) {
        if (text == null || text.isEmpty()) {
            return 0.0f;
        }
        CustomFontRenderer renderer = resolveRenderer(fontOverride);
        if (renderer != null) {
            return renderer.getStringWidth(text);
        }
        Minecraft mc = Minecraft.getMinecraft();
        if (mc != null && mc.fontRendererObj != null) {
            return mc.fontRendererObj.getStringWidth(text);
        }
        return text.length() * 6.0f;
    }

    public float getFontHeight() {
        return getFontHeight(null);
    }

    public float getFontHeight(String fontOverride) {
        CustomFontRenderer renderer = resolveRenderer(fontOverride);
        if (renderer != null) {
            return renderer.getFontHeight();
        }
        Minecraft mc = Minecraft.getMinecraft();
        if (mc != null && mc.fontRendererObj != null) {
            return mc.fontRendererObj.FONT_HEIGHT;
        }
        return 9.0f;
    }
}
