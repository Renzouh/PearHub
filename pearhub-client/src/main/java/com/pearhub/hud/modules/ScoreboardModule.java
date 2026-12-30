package com.pearhub.hud.modules;

import com.pearhub.core.config.ModuleConfig;
import com.pearhub.font.FontManager;
import com.pearhub.hud.HUDModule;
import com.pearhub.ui.UiDrawHelper;
import net.minecraft.client.Minecraft;
import net.minecraft.scoreboard.Score;
import net.minecraft.scoreboard.ScoreObjective;
import net.minecraft.scoreboard.ScorePlayerTeam;
import net.minecraft.scoreboard.Scoreboard;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

/**
 * Clean sidebar Scoreboard module without red score numbers on the right, with customizable
 * background and continuous border. Suppresses the vanilla sidebar safely in Minecraft 1.7.10
 * without modifying OptiFine bytecode by temporarily detaching display slot 1 around vanilla
 * GuiIngame rendering.
 */
public class ScoreboardModule extends HUDModule {

    private static final float PAD_X = 6.0f;
    private static final float PAD_Y = 4.0f;
    private static final float LINE_GAP = 2.0f;

    private Scoreboard capturedScoreboard = null;
    private ScoreObjective capturedObjective = null;
    private boolean suppressedThisFrame = false;

    private float cachedWidth = 112.0f;
    private float cachedHeight = 76.0f;

    public ScoreboardModule() {
        super("scoreboard", "Scoreboard", "Sidebar limpio sin numeros rojos a la derecha", 320.0f, 120.0f, true);
    }

    @Override
    protected void applyDefaults(ModuleConfig cfg) {
        super.applyDefaults(cfg);
        cfg.setExtra("showNumbers", "false");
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
        return cachedWidth;
    }

    @Override
    public float getBaseHeight() {
        return cachedHeight;
    }

    private ScoreObjective getSidebarObjective(Scoreboard board) {
        if (board == null) {
            return null;
        }
        return board.getObjectiveInDisplaySlot(1);
    }

    private void setSidebarObjective(Scoreboard board, ScoreObjective obj) {
        if (board == null) {
            return;
        }
        board.setObjectiveInDisplaySlot(1, obj);
    }

    @SuppressWarnings("unchecked")
    private List<Score> getSortedScores(Scoreboard board, ScoreObjective objective) {
        if (board == null || objective == null) {
            return Collections.emptyList();
        }
        Collection<Score> raw = board.getSortedScores(objective);
        if (raw == null || raw.isEmpty()) {
            return Collections.emptyList();
        }
        List<Score> filtered = new ArrayList<Score>();
        for (Score score : raw) {
            if (score != null && score.getPlayerName() != null && !score.getPlayerName().startsWith("#")) {
                filtered.add(score);
            }
        }
        Collections.sort(filtered, new Comparator<Score>() {
            @Override
            public int compare(Score a, Score b) {
                return Integer.compare(b.getScorePoints(), a.getScorePoints());
            }
        });
        if (filtered.size() > 15) {
            return new ArrayList<Score>(filtered.subList(0, 15));
        }
        return filtered;
    }

    /**
     * Called before vanilla GuiIngame renders the HUD overlay to prevent GuiIngame
     * from drawing the vanilla scoreboard while preserving it for our custom sidebar.
     */
    public void beginVanillaSuppression() {
        suppressedThisFrame = false;
        capturedScoreboard = null;
        capturedObjective = null;

        if (!isEnabled()) {
            return;
        }
        Minecraft mc = Minecraft.getMinecraft();
        if (mc == null || mc.theWorld == null) {
            return;
        }
        Scoreboard board = mc.theWorld.getScoreboard();
        if (board == null) {
            return;
        }
        ScoreObjective sidebar = getSidebarObjective(board);
        if (sidebar != null) {
            capturedScoreboard = board;
            capturedObjective = sidebar;
            setSidebarObjective(board, null);
            suppressedThisFrame = true;
        }
    }

    /**
     * Called after vanilla GuiIngame finishes rendering to restore display slot 1 cleanly.
     */
    public void endVanillaSuppression() {
        if (suppressedThisFrame && capturedScoreboard != null) {
            setSidebarObjective(capturedScoreboard, capturedObjective);
        }
        suppressedThisFrame = false;
        capturedScoreboard = null;
        capturedObjective = null;
    }

    @Override
    protected void renderContent(ModuleConfig cfg, boolean editMode) {
        Minecraft mc = Minecraft.getMinecraft();
        Scoreboard board = capturedScoreboard;
        ScoreObjective objective = capturedObjective;

        if (board == null && mc != null && mc.theWorld != null) {
            board = mc.theWorld.getScoreboard();
            objective = getSidebarObjective(board);
        }

        String title;
        List<String> lines = new ArrayList<String>();

        if (board != null && objective != null) {
            title = objective.getDisplayName();
            List<Score> scores = getSortedScores(board, objective);
            boolean hideRed = cfg.getExtraBool("hideRedNumbers", !cfg.getExtraBool("showNumbers", false));
            boolean showNumbers = !hideRed;
            for (int i = 0; i < scores.size(); i++) {
                Score s = scores.get(i);
                ScorePlayerTeam team = board.getPlayersTeam(s.getPlayerName());
                String formatted = ScorePlayerTeam.formatPlayerName(team, s.getPlayerName());
                if (showNumbers) {
                    formatted = formatted + " \u00a7c" + s.getScorePoints();
                }
                lines.add(formatted);
            }
        } else if (editMode) {
            title = "\u00a7a\u00a7lPEARHUB";
            lines.add("\u00a77Online: \u00a7f1,240");
            lines.add("\u00a77Ping: \u00a7a24 ms");
            lines.add("\u00a77Modo: \u00a7fPractice");
            lines.add("\u00a7a\u00a7opearhub.gg");
        } else {
            return;
        }

        float maxW = textWidth(title);
        for (int i = 0; i < lines.size(); i++) {
            float lw = textWidth(lines.get(i));
            if (lw > maxW) {
                maxW = lw;
            }
        }

        float padX = getPadding(cfg, PAD_X);
        float padY = Math.max(2.0f, getPadding(cfg, PAD_Y) - 1.0f);
        float fh = textHeight();
        float headerH = fh + 4.0f;
        float w = Math.max(76.0f, maxW + padX * 2.0f);
        float h = padY + headerH + lines.size() * (fh + LINE_GAP) + padY;
        cachedWidth = w;
        cachedHeight = h;

        if (cfg.showBackground) {
            UiDrawHelper.drawRoundedRect(0.0f, 0.0f, w, h, 3.0f, cfg.backgroundColor);
            int headerTint = UiDrawHelper.withAlpha(0x000000, 45);
            UiDrawHelper.drawRoundedRect(0.0f, 0.0f, w, padY + headerH - 1.0f, 3.0f, headerTint);
        }

        int fg = resolveTextColor(cfg);
        boolean shadow = useTextShadow(cfg);
        drawModuleCenteredText(cfg, title, w * 0.5f, padY, fg, shadow);
        float y = padY + headerH + 1.0f;
        for (int i = 0; i < lines.size(); i++) {
            drawModuleText(cfg, lines.get(i), padX, y, fg);
            y += fh + LINE_GAP;
        }

        if (cfg.showBorder) {
            UiDrawHelper.drawRoundedBorder(0.0f, 0.0f, w, h, 3.0f,
                    Math.max(1.0f, cfg.borderThickness), cfg.borderColor);
        }
    }
}
