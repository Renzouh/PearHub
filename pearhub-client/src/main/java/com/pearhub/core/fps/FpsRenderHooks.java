package com.pearhub.core.fps;

import com.pearhub.core.PearHub;
import com.pearhub.core.config.FpsNetworkConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderBlocks;
import net.minecraft.client.particle.*;
import net.minecraft.block.*;
import net.minecraft.entity.EntityLivingBase;
import org.lwjgl.opengl.GL11;

public class FpsRenderHooks {
    protected FpsRenderHooks() {}

    public static boolean shouldHideBlock(RenderBlocks rb,Block b,int x,int y,int z){
        FpsNetworkConfig c=PearHub.fps();
        boolean hide=b instanceof BlockVine && c.hideVines || b instanceof BlockTallGrass && c.hideTallGrass ||
            b instanceof BlockFlower && c.hideFlowers;
        if(b instanceof BlockDoublePlant && (c.hideTallGrass || c.hideFlowers)){
            net.minecraft.world.IBlockAccess w=rb.blockAccess;
            int m=w.getBlockMetadata(x,y,z);
            if((m&8)!=0) m=w.getBlockMetadata(x,y-1,z);
            hide=(m==2 || m==3)?c.hideTallGrass:c.hideFlowers;
        }
        return hide;
    }

    public static boolean shouldCancelParticle(EntityFX p){
        FpsNetworkConfig c=PearHub.fps();
        return c.hideExplosionParticles && (p instanceof EntityExplodeFX || p instanceof EntityHugeExplodeFX || p instanceof EntityLargeExplodeFX)
            || c.hideWaterParticles && (p instanceof EntityDropParticleFX || p instanceof EntitySplashFX || p instanceof EntityBubbleFX)
            || c.hideSmokeParticles && (p instanceof EntitySmokeFX || p instanceof EntityCloudFX)
            || c.hideCritParticles && (p instanceof EntityCritFX || p instanceof EntityCrit2FX);
    }

    private static long lastUpdate;
    public static boolean shouldSkipChunkUpdate(boolean force){
        String mode=PearHub.fps().chunkUpdateMode;
        long now=System.nanoTime();
        long wait="LAZY".equals(mode)?33000000L:"SMOOTH".equals(mode)?8000000L:0;
        if(!force && wait>0 && lastUpdate!=0 && now-lastUpdate<wait) return true;
        lastUpdate=now;
        return false;
    }
    public static boolean shouldCancelSky(){ return PearHub.fps().disableSky; }
    public static void onPostSetupFog(){
        if(PearHub.fps().disableFog){
            GL11.glDisable(GL11.GL_FOG);
            GL11.glFogf(GL11.GL_FOG_DENSITY,0F);
        }
    }
    public static boolean shouldCullLivingEntity(EntityLivingBase entity){
        FpsNetworkConfig cfg=PearHub.fps();
        Minecraft mc=Minecraft.getMinecraft();
        double range=Math.max(8,cfg.entityRenderDistance);
        return cfg.entityCulling && mc.thePlayer!=null && entity!=mc.thePlayer &&
            mc.thePlayer.getDistanceSqToEntity(entity)>range*range;
    }
}
