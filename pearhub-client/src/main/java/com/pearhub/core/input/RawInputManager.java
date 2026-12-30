package com.pearhub.core.input;

import net.java.games.input.*;
import net.minecraft.client.Minecraft;
import net.minecraft.util.MouseHelper;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;

public class RawInputManager {
    private final List<Mouse> devices=new ArrayList<>();
    final AtomicInteger x=new AtomicInteger(), y=new AtomicInteger();
    private MouseHelper original;
    private volatile Thread worker;
    private volatile String status="Disabled";
    public boolean isEnabled(){ return worker!=null; }
    public synchronized boolean isAvailable(){ return !devices.isEmpty(); }
    public String getStatusText(){ return status; }
    public synchronized void rescanDevices(){
        boolean resume=isEnabled();
        setEnabled(false);
        devices.clear();
        try {
            for(Controller c:ControllerEnvironment.getDefaultEnvironment().getControllers())
                if(c instanceof Mouse && ((Mouse)c).getX()!=null && ((Mouse)c).getY()!=null) devices.add((Mouse)c);
            status=devices.isEmpty()?"No JInput mouse":"Available";
            if(resume && isAvailable()) setEnabled(true);
        } catch(RuntimeException | LinkageError e){ status=e.toString(); }
    }
    public synchronized void setEnabled(boolean enable){
        Minecraft mc=Minecraft.getMinecraft();
        if(!enable){
            Thread old=worker;
            worker=null;
            if(old!=null) old.interrupt();
            if(original!=null) mc.mouseHelper=original;
            original=null;
            x.set(0); y.set(0);
            status="Disabled";
            return;
        }
        if(isEnabled()) return;
        if(!isAvailable()) rescanDevices();
        if(!isAvailable()) return;
        original=mc.mouseHelper;
        mc.mouseHelper=new RawMouseHelper(this,original);
        worker=new Thread(this::poll,"PearHub Mouse");
        worker.setDaemon(true);
        status="JInput active";
        worker.start();
    }
    private void poll(){
        try {
            while(worker==Thread.currentThread()){
                synchronized(this){
                    if(worker!=Thread.currentThread()) return;
                    boolean found=false;
                    for(Mouse m:devices) if(m.poll()){
                        found=true;
                        Minecraft mc=Minecraft.getMinecraft();
                        if(mc.inGameHasFocus && mc.currentScreen==null){
                            x.addAndGet(Math.round(m.getX().getPollData()));
                            y.addAndGet(-Math.round(m.getY().getPollData()));
                        } else { x.set(0); y.set(0); }
                    }
                    if(!found) throw new IllegalStateException("Mouse disconnected");
                }
                Thread.sleep(2);
            }
        } catch(InterruptedException stop){ Thread.currentThread().interrupt(); }
        catch(RuntimeException | LinkageError e){
            synchronized(this){
                if(worker==Thread.currentThread()){
                    setEnabled(false);
                    devices.clear();
                    status=e.toString();
                }
            }
        }
    }
}
