package com.pearhub.ui;

import com.pearhub.core.ThemeManager;
import com.pearhub.font.FontManager;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.util.ChatAllowedCharacters;
import org.lwjgl.input.Keyboard;

/**
 * Lightweight, theme-aware single-line text input for PearHub 1.7.10 GUIs.
 */
public class UiTextField {

    private float x;
    private float y;
    private float width;
    private float height;
    private String text = "";
    private String placeholder = "";
    private int maxLength = 64;
    private boolean focused = false;
    private int cursorTick = 0;

    public UiTextField(float x, float y, float width, float height, String placeholder) {
        this.x = x;
        this.y = y;
        this.width = width;
        this.height = height;
        this.placeholder = placeholder != null ? placeholder : "";
    }

    public void setBounds(float x, float y, float width, float height) {
        this.x = x;
        this.y = y;
        this.width = width;
        this.height = height;
    }

    public String getText() {
        return text;
    }

    public void setText(String text) {
        this.text = text != null ? text : "";
        if (this.text.length() > maxLength) {
            this.text = this.text.substring(0, maxLength);
        }
    }

    public void setMaxLength(int maxLength) {
        this.maxLength = Math.max(1, maxLength);
    }

    public boolean isFocused() {
        return focused;
    }

    public void setFocused(boolean focused) {
        this.focused = focused;
        if (focused) {
            cursorTick = 0;
        }
    }

    public void tick() {
        cursorTick++;
    }

    public boolean mouseClicked(int mouseX, int mouseY, int button) {
        boolean inside = UiDrawHelper.isHovered(mouseX, mouseY, x, y, width, height);
        setFocused(inside && button == 0);
        return inside;
    }

    public boolean keyTyped(char typedChar, int keyCode) {
        if (!focused) {
            return false;
        }
        if (keyCode == Keyboard.KEY_ESCAPE || keyCode == Keyboard.KEY_RETURN) {
            setFocused(false);
            return keyCode == Keyboard.KEY_RETURN;
        }
        if (GuiScreen.isCtrlKeyDown()) {
            if (keyCode == Keyboard.KEY_V) {
                String clip = GuiScreen.getClipboardString();
                if (clip != null) {
                    appendFiltered(clip);
                }
                return true;
            }
            if (keyCode == Keyboard.KEY_C) {
                GuiScreen.setClipboardString(text);
                return true;
            }
            if (keyCode == Keyboard.KEY_BACK || keyCode == Keyboard.KEY_A) {
                if (keyCode == Keyboard.KEY_BACK) {
                    text = "";
                }
                return true;
            }
        }
        if (keyCode == Keyboard.KEY_BACK) {
            if (!text.isEmpty()) {
                text = text.substring(0, text.length() - 1);
            }
            return true;
        }
        if (ChatAllowedCharacters.isAllowedCharacter(typedChar)) {
            appendFiltered(String.valueOf(typedChar));
            return true;
        }
        return false;
    }

    private void appendFiltered(String raw) {
        StringBuilder sb = new StringBuilder(text);
        for (int i = 0; i < raw.length() && sb.length() < maxLength; i++) {
            char c = raw.charAt(i);
            if (ChatAllowedCharacters.isAllowedCharacter(c)) {
                sb.append(c);
            }
        }
        text = sb.toString();
    }

    public void draw(ThemeManager theme) {
        int bg = theme.getSurfaceElevated();
        int border = focused ? theme.getAccent() : theme.getBorder();
        UiDrawHelper.drawRoundedRect(x, y, width, height, 4.0f, bg);
        UiDrawHelper.drawRoundedBorder(x, y, width, height, 4.0f, 1.0f, border);

        FontManager fm = FontManager.getInstance();
        float fh = fm.getFontHeight();
        float ty = y + (height - fh) * 0.5f;
        float padX = 6.0f;
        float availW = Math.max(10.0f, width - padX * 2.0f);

        String display;
        int color;
        if (text.isEmpty() && !focused) {
            display = trimToWidth(placeholder, availW, fm);
            color = theme.getTextMuted();
        } else {
            display = tailToWidth(text, availW - 4.0f, fm);
            color = theme.getTextPrimary();
        }

        fm.drawString(display, x + padX, ty, color, false);

        if (focused && ((cursorTick / 10) % 2 == 0)) {
            float cursorX = x + padX + fm.getStringWidth(display) + 1.0f;
            UiDrawHelper.drawRect(cursorX, ty, 1.0f, fh, theme.getAccent());
        }
    }

    private String trimToWidth(String s, float maxW, FontManager fm) {
        if (fm.getStringWidth(s) <= maxW) {
            return s;
        }
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < s.length(); i++) {
            if (fm.getStringWidth(sb.toString() + s.charAt(i)) > maxW) {
                break;
            }
            sb.append(s.charAt(i));
        }
        return sb.toString();
    }

    private String tailToWidth(String s, float maxW, FontManager fm) {
        if (fm.getStringWidth(s) <= maxW) {
            return s;
        }
        int start = s.length();
        while (start > 0 && fm.getStringWidth(s.substring(start - 1)) <= maxW) {
            start--;
        }
        return s.substring(start);
    }
}
