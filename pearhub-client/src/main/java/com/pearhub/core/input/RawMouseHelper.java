package com.pearhub.core.input;

import net.minecraft.client.Minecraft;
import net.minecraft.util.MouseHelper;

public class RawMouseHelper extends MouseHelper {
    private final RawInputManager input;
    private final MouseHelper vanilla;
    RawMouseHelper(RawInputManager input,MouseHelper vanilla){ this.input=input; this.vanilla=vanilla; }
    @Override public void mouseXYChange(){
        vanilla.mouseXYChange();
        int dx=input.x.getAndSet(0), dy=input.y.getAndSet(0);
        boolean raw=input.isEnabled() && Minecraft.getMinecraft().currentScreen==null;
        deltaX=raw?dx:vanilla.deltaX;
        deltaY=raw?dy:vanilla.deltaY;
    }
}
