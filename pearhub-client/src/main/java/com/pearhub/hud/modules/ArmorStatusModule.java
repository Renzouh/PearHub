package com.pearhub.hud.modules;

import com.pearhub.core.config.ModuleConfig;
import com.pearhub.hud.HUDModule;
import com.pearhub.ui.UiDrawHelper;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.client.renderer.entity.RenderItem;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;

import java.util.ArrayList;
import java.util.List;

/**
 * Displays the 4 equipped armor slots and optional held item with vertical/horizontal orientation
 * and optional numeric durability or durability bar.
 */
public class ArmorStatusModule extends HUDModule {

    private static final float ROW_HEIGHT = 18.0f;
    private static final float ICON_SIZE = 16.0f;
    private static final float BAR_WIDTH = 36.0f;
    private static final float HORIZ_GAP = 6.0f;

    private final RenderItem itemRenderer = new RenderItem();
    private final ItemStack[] previewArmor = new ItemStack[] {
            new ItemStack(Items.diamond_helmet),
            new ItemStack(Items.diamond_chestplate),
            new ItemStack(Items.diamond_leggings),
            new ItemStack(Items.diamond_boots),
            new ItemStack(Items.diamond_sword)
    };

    private float cachedWidth = 64.0f;
    private float cachedHeight = 40.0f;

    public ArmorStatusModule() {
        super("armor", "Armor Status", "Muestra la armadura equipada y su durabilidad", 8.0f, 226.0f, true);
    }

    @Override
    protected void applyDefaults(ModuleConfig cfg) {
        super.applyDefaults(cfg);
        cfg.setExtra("showHeldItem", "true");
        cfg.setExtra("showDurability", "true");
        cfg.setExtra("durabilityMode", "number"); // "number" | "bar"
        cfg.setExtra("orientation", "vertical");   // "vertical" | "horizontal"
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

    private List<ItemStack> collectItems(ModuleConfig cfg, boolean editMode) {
        List<ItemStack> items = new ArrayList<ItemStack>(5);
        Minecraft mc = Minecraft.getMinecraft();
        boolean showHeld = cfg.getExtraBool("showHeldItem", true);

        if (mc != null && mc.thePlayer != null && mc.thePlayer.inventory != null) {
            ItemStack[] armor = mc.thePlayer.inventory.armorInventory;
            for (int slot = 3; slot >= 0; slot--) {
                if (armor[slot] != null) {
                    items.add(armor[slot]);
                }
            }
            if (showHeld) {
                ItemStack held = mc.thePlayer.getCurrentEquippedItem();
                if (held != null) {
                    items.add(held);
                }
            }
        }

        if (items.isEmpty() && editMode) {
            int count = showHeld ? 5 : 4;
            for (int i = 0; i < count; i++) {
                items.add(previewArmor[i]);
            }
        }
        return items;
    }

    @Override
    public float getBaseWidth() {
        return cachedWidth;
    }

    @Override
    public float getBaseHeight() {
        return cachedHeight;
    }

    @Override
    protected void renderContent(ModuleConfig cfg, boolean editMode) {
        List<ItemStack> items = collectItems(cfg, editMode);
        if (items.isEmpty()) {
            return;
        }

        float pad = getPadding(cfg, 5.0f);
        boolean horizontal = "horizontal".equalsIgnoreCase(cfg.getExtra("orientation", "vertical"));
        boolean showDurability = cfg.getExtraBool("showDurability", true);
        boolean barMode = "bar".equalsIgnoreCase(cfg.getExtra("durabilityMode", "number"));
        boolean chroma = cfg.getExtraBool("chroma", false);

        Minecraft mc = Minecraft.getMinecraft();

        if (horizontal) {
            float totalW = pad * 2.0f;
            float[] cellWidths = new float[items.size()];
            for (int i = 0; i < items.size(); i++) {
                float cw = ICON_SIZE;
                if (showDurability) {
                    if (barMode) {
                        cw = Math.max(ICON_SIZE, 22.0f);
                    } else {
                        cw = Math.max(ICON_SIZE, textWidth(formatDurability(items.get(i))));
                    }
                }
                cellWidths[i] = cw;
                totalW += cw + (i > 0 ? HORIZ_GAP : 0.0f);
            }
            float h = pad * 2.0f + ICON_SIZE + (showDurability ? (barMode ? 6.0f : textHeight() + 2.0f) : 0.0f);
            cachedWidth = totalW;
            cachedHeight = h;

            if (cfg.showBackground) {
                UiDrawHelper.drawRoundedRect(0.0f, 0.0f, totalW, h, 3.0f, cfg.backgroundColor);
            }

            float x = pad;
            for (int i = 0; i < items.size(); i++) {
                ItemStack stack = items.get(i);
                float cw = cellWidths[i];
                int iconX = Math.round(x + (cw - ICON_SIZE) * 0.5f);
                renderItemIcon(mc, stack, iconX, Math.round(pad));

                if (showDurability) {
                    if (barMode && stack.isItemStackDamageable()) {
                        float pct = getDurabilityRatio(stack);
                        float bx = x + (cw - 20.0f) * 0.5f;
                        float by = pad + ICON_SIZE + 2.0f;
                        UiDrawHelper.drawRoundedRect(bx, by, 20.0f, 3.5f, 1.5f, 0x99161B16);
                        UiDrawHelper.drawRoundedRect(bx, by, Math.max(2.0f, 20.0f * pct), 3.5f, 1.5f,
                                chroma ? resolveTextColor(cfg) : durabilityColor(pct));
                    } else {
                        String label = formatDurability(stack);
                        int color = chroma ? resolveTextColor(cfg)
                                : (stack.isItemStackDamageable() ? durabilityColor(getDurabilityRatio(stack)) : cfg.textColor);
                        float tx = x + (cw - textWidth(label)) * 0.5f;
                        drawModuleText(cfg, label, tx, pad + ICON_SIZE + 2.0f, color);
                    }
                }
                x += cw + HORIZ_GAP;
            }
        } else {
            float maxLabelW = 0.0f;
            if (showDurability) {
                maxLabelW = barMode ? BAR_WIDTH : 24.0f;
                if (!barMode) {
                    for (int i = 0; i < items.size(); i++) {
                        float lw = textWidth(formatDurability(items.get(i)));
                        if (lw > maxLabelW) {
                            maxLabelW = lw;
                        }
                    }
                }
            }

            float w = pad * 2.0f + ICON_SIZE + (showDurability ? 4.0f + maxLabelW : 0.0f);
            float h = pad * 2.0f + items.size() * ROW_HEIGHT;
            cachedWidth = w;
            cachedHeight = h;

            if (cfg.showBackground) {
                UiDrawHelper.drawRoundedRect(0.0f, 0.0f, w, h, 3.0f, cfg.backgroundColor);
            }

            float y = pad;
            for (int i = 0; i < items.size(); i++) {
                ItemStack stack = items.get(i);
                renderItemIcon(mc, stack, Math.round(pad), Math.round(y));

                if (showDurability) {
                    float contentX = pad + ICON_SIZE + 4.0f;
                    if (barMode && stack.isItemStackDamageable()) {
                        float pct = getDurabilityRatio(stack);
                        float barY = y + (ROW_HEIGHT - 5.0f) * 0.5f;
                        UiDrawHelper.drawRoundedRect(contentX, barY, BAR_WIDTH, 5.0f, 2.0f, 0x99161B16);
                        int barColor = chroma ? resolveTextColor(cfg) : durabilityColor(pct);
                        UiDrawHelper.drawRoundedRect(contentX, barY, Math.max(2.0f, BAR_WIDTH * pct), 5.0f, 2.0f, barColor);
                    } else {
                        String label = formatDurability(stack);
                        int color = chroma ? resolveTextColor(cfg)
                                : (stack.isItemStackDamageable() ? durabilityColor(getDurabilityRatio(stack)) : cfg.textColor);
                        float textY = y + (ROW_HEIGHT - textHeight()) * 0.5f;
                        drawModuleText(cfg, label, contentX, textY, color);
                    }
                }
                y += ROW_HEIGHT;
            }
        }

        if (cfg.showBorder) {
            UiDrawHelper.drawRoundedBorder(0.0f, 0.0f, cachedWidth, cachedHeight, 3.0f,
                    Math.max(1.0f, cfg.borderThickness), cfg.borderColor);
        }
    }

    private void renderItemIcon(Minecraft mc, ItemStack stack, int x, int y) {
        if (mc == null || mc.fontRendererObj == null || mc.getTextureManager() == null) {
            return;
        }
        GL11.glPushAttrib(GL11.GL_ALL_ATTRIB_BITS);
        GL11.glPushMatrix();
        try {
            GL11.glEnable(GL12.GL_RESCALE_NORMAL);
            RenderHelper.enableGUIStandardItemLighting();
            itemRenderer.zLevel = 200.0f;
            itemRenderer.renderItemAndEffectIntoGUI(mc.fontRendererObj, mc.getTextureManager(), stack, x, y);
            itemRenderer.zLevel = 0.0f;
            RenderHelper.disableStandardItemLighting();
            GL11.glDisable(GL12.GL_RESCALE_NORMAL);
            GL11.glDisable(GL11.GL_LIGHTING);
        } finally {
            GL11.glColor4f(1.0f, 1.0f, 1.0f, 1.0f);
            GL11.glPopMatrix();
            GL11.glPopAttrib();
        }
    }

    private float getDurabilityRatio(ItemStack stack) {
        if (stack == null || !stack.isItemStackDamageable() || stack.getMaxDurability() <= 0) {
            return 1.0f;
        }
        int remaining = Math.max(0, stack.getMaxDurability() - stack.getCurrentDurability());
        return Math.max(0.0f, Math.min(1.0f, (float) remaining / (float) stack.getMaxDurability()));
    }

    private String formatDurability(ItemStack stack) {
        if (stack == null) {
            return "";
        }
        if (stack.isItemStackDamageable() && stack.getMaxDurability() > 0) {
            int remaining = Math.max(0, stack.getMaxDurability() - stack.getCurrentDurability());
            return String.valueOf(remaining);
        }
        return stack.stackSize > 1 ? ("x" + stack.stackSize) : "1";
    }

    private int durabilityColor(float ratio) {
        if (ratio > 0.6f) {
            return 0xFF76C945;
        }
        if (ratio > 0.3f) {
            return 0xFFF2C94C;
        }
        return 0xFFEB5757;
    }
}
