package com.pearhub.loader;

// MCP stable_12, Minecraft 1.7.10. Include descriptors to distinguish overloads.
enum VanillaMappings {
    startGame("bao","ag","()V","net/minecraft/client/Minecraft","()V"),
    runGameLoop("bao","ak","()V","net/minecraft/client/Minecraft","()V"),
    clickMouse("bao","al","()V","net/minecraft/client/Minecraft","()V"),
    runTick("bao","p","()V","net/minecraft/client/Minecraft","()V"),
    renderGameOverlay("bbv","a","(FZII)V","net/minecraft/client/gui/GuiIngame","(FZII)V"),
    addEffect("bkn","a","(Lbkm;)V","net/minecraft/client/particle/EffectRenderer","(Lnet/minecraft/client/particle/EntityFX;)V"),
    renderBlockByRenderType("blm","b","(Laji;III)Z","net/minecraft/client/renderer/RenderBlocks","(Lnet/minecraft/block/Block;III)Z"),
    setupFog("blt","a","(IF)V","net/minecraft/client/renderer/EntityRenderer","(IF)V"),
    renderSky("bma","a","(F)V","net/minecraft/client/renderer/RenderGlobal","(F)V"),
    updateRenderers("bma","a","(Lsv;Z)Z","net/minecraft/client/renderer/RenderGlobal","(Lnet/minecraft/entity/EntityLivingBase;Z)Z"),
    doRender("boh","a","(Lsv;DDDFF)V","net/minecraft/client/renderer/entity/RendererLivingEntity","(Lnet/minecraft/entity/EntityLivingBase;DDDFF)V"),
    dispatchPacket("ej","b","(Lft;[Lio/netty/util/concurrent/GenericFutureListener;)V","net/minecraft/network/NetworkManager","(Lnet/minecraft/network/Packet;[Lio/netty/util/concurrent/GenericFutureListener;)V"),
    channelActive("ej","channelActive","(Lio/netty/channel/ChannelHandlerContext;)V","net/minecraft/network/NetworkManager","(Lio/netty/channel/ChannelHandlerContext;)V"),
    getLook("sv","j","(F)Lazw;","net/minecraft/entity/EntityLivingBase","(F)Lnet/minecraft/util/Vec3;");

    final String owner, method, descriptor, mappedOwner, mappedDescriptor;
    VanillaMappings(String owner,String method,String descriptor,String mappedOwner,String mappedDescriptor){
        this.owner=owner;
        this.method=method;
        this.descriptor=descriptor;
        this.mappedOwner=mappedOwner;
        this.mappedDescriptor=mappedDescriptor;
    }
}
