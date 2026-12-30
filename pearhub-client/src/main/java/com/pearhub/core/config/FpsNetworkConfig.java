package com.pearhub.core.config;

public class FpsNetworkConfig {
    public boolean mouseDelayFix=true, hitDelayFix=true, rawInput, tcpNoDelay=true, fastPacketFlush=true;
    public boolean hideTallGrass, hideFlowers, hideVines, hideExplosionParticles, hideWaterParticles,
        hideSmokeParticles, hideCritParticles, disableFog, disableSky, entityCulling;
    public String chunkUpdateMode="SMOOTH";
    public int entityRenderDistance=64;
}
