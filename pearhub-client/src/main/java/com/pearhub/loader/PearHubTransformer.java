package com.pearhub.loader;

import net.minecraft.launchwrapper.IClassTransformer;
import org.objectweb.asm.*;
import org.objectweb.asm.tree.*;
import static org.objectweb.asm.Opcodes.*;

public final class PearHubTransformer implements IClassTransformer {
    private static final String HOOKS="com/pearhub/core/PearHubRuntimeHooks";

    public byte[] transform(String name,String transformedName,byte[] bytes){
        if(bytes==null) return null;
        String owner=name.replace('.','/');
        ClassNode node=null;
        try {
            for(VanillaMappings target:VanillaMappings.values()){
                boolean notch=owner.equals(target.owner);
                if(!notch && !owner.equals(target.mappedOwner)) continue;
                if(node==null){
                    node=new ClassNode();
                    new ClassReader(bytes).accept(node,0);
                }
                String method=notch?target.method:target.name();
                String desc=notch?target.descriptor:target.mappedDescriptor;
                MethodNode found=null;
                for(MethodNode m:node.methods)
                    if(m.name.equals(method) && m.desc.equals(desc)) found=m;
                if(found==null) warn(owner+"."+method+desc);
                else patch(node,found,target);
            }
            if(node==null) return bytes;
            ClassWriter writer=new ClassWriter(ClassWriter.COMPUTE_MAXS);
            node.accept(writer);
            return writer.toByteArray();
        } catch(RuntimeException | LinkageError ex){
            warn(owner+" "+ex);
            return bytes;
        }
    }

    private static void warn(String detail){ System.out.println("[PearHub] Skipped hook: "+detail); }
    private static void call(MethodVisitor v,String name,String desc){
        v.visitMethodInsn(INVOKESTATIC,HOOKS,name,desc,false);
    }
    // Branch target has exactly the entry locals and an empty operand stack.
    private static void guard(MethodVisitor v,String hook,String desc,int result){
        call(v,hook,desc);
        Label resume=new Label();
        v.visitJumpInsn(IFEQ,resume);
        if(result!=RETURN) v.visitInsn(result);
        v.visitInsn(result==RETURN?RETURN:IRETURN);
        v.visitLabel(resume);
        v.visitFrame(F_SAME,0,null,0,null);
    }

    private static void patch(ClassNode owner,MethodNode m,VanillaMappings target){
        MethodNode head=new MethodNode();
        String arg=m.desc.substring(1,Math.max(1,m.desc.indexOf(';')+1));
        switch(target){
            case runGameLoop: call(head,"onRenderFrame","()V"); break;
            case runTick:
                input(m,"Mouse","Button","onMouseEvent");
                input(m,"Keyboard","Key","onKeyEvent");
                break;
            case clickMouse:
                for(AbstractInsnNode n:m.instructions.toArray()){
                    if(n.getOpcode()==BIPUSH && ((IntInsnNode)n).operand==10){
                        m.instructions.insert(n,new MethodInsnNode(INVOKESTATIC,HOOKS,"getMissPenaltyDelay","(I)I",false));
                        return;
                    }
                }
                warn("clickMouse penalty");
                return;
            case renderGameOverlay:
                head.visitVarInsn(FLOAD,1);
                call(head,"onRenderOverlayPre","(F)V");
                crosshair(owner,m);
                break;
            case getLook:
                head.visitVarInsn(ALOAD,0);
                head.visitVarInsn(FLOAD,1);
                call(head,"fixLookPartialTicks","(Ljava/lang/Object;F)F");
                head.visitVarInsn(FSTORE,1);
                break;
            case renderBlockByRenderType:
                head.visitVarInsn(ALOAD,0);
                head.visitVarInsn(ALOAD,1);
                for(int i=2;i<=4;i++) head.visitVarInsn(ILOAD,i);
                guard(head,"shouldHideBlock","(L"+owner.name+";"+arg+"III)Z",ICONST_0);
                break;
            case addEffect:
            case doRender:
                head.visitVarInsn(ALOAD,1);
                guard(head,target==VanillaMappings.addEffect?"shouldCancelParticle":"shouldCullLivingEntity","("+arg+")Z",RETURN);
                break;
            case updateRenderers:
                head.visitVarInsn(ILOAD,2);
                guard(head,"shouldSkipChunkUpdate","(Z)Z",ICONST_1);
                break;
            case renderSky: guard(head,"shouldCancelSky","()Z",RETURN); break;
            default: break;
        }
        for(AbstractInsnNode n:m.instructions.toArray()){
            if(n.getOpcode()!=RETURN) continue;
            MethodNode tail=new MethodNode();
            switch(target){
                case startGame: call(tail,"onClientInit","()V"); break;
                case runTick: call(tail,"onClientTick","()V"); break;
                case setupFog: call(tail,"onPostSetupFog","()V"); break;
                case renderGameOverlay:
                    tail.visitVarInsn(FLOAD,1);
                    call(tail,"onRenderOverlayPost","(F)V");
                    break;
                case channelActive:
                    tail.visitVarInsn(ALOAD,1);
                    call(tail,"onChannelActive",m.desc);
                    break;
                case dispatchPacket:
                    tail.visitVarInsn(ALOAD,0);
                    tail.visitVarInsn(ALOAD,1);
                    call(tail,"onPacketDispatched","(L"+owner.name+";"+arg+")V");
                    break;
                default: break;
            }
            m.instructions.insertBefore(n,tail.instructions);
        }
        m.instructions.insert(head.instructions);
    }

    private static void input(MethodNode m,String device,String event,String hook){
        String owner="org/lwjgl/input/"+device;
        for(AbstractInsnNode n:m.instructions.toArray()){
            if(!(n instanceof MethodInsnNode)) continue;
            MethodInsnNode read=(MethodInsnNode)n;
            if(!owner.equals(read.owner) || !read.name.equals("getEvent"+event) || !read.desc.equals("()I")) continue;
            MethodNode callback=new MethodNode();
            callback.visitInsn(DUP);
            callback.visitMethodInsn(INVOKESTATIC,owner,read.name+"State","()Z",false);
            call(callback,hook,"(IZ)V");
            m.instructions.insert(n,callback.instructions);
            return; // Subsequent reads are for the same event.
        }
        warn(hook);
    }

    // Wrap only the 16x16 icon after GL_ONE_MINUS_DST_COLOR. Keep GL restoration intact.
    private static void crosshair(ClassNode owner,MethodNode m){
        int remaining=0;
        for(AbstractInsnNode n:m.instructions.toArray()){
            if(n.getOpcode()==SIPUSH && ((IntInsnNode)n).operand==775) remaining=40;
            if(remaining--<=0 || n.getOpcode()!=INVOKEVIRTUAL) continue;
            MethodInsnNode draw=(MethodInsnNode)n;
            if(!draw.desc.equals("(IIIIII)V") || !constant(n.getPrevious(),16)
                || !constant(n.getPrevious().getPrevious(),16)) continue;
            MethodNode wrapper=new MethodNode(ACC_PRIVATE|ACC_SYNTHETIC,"pearhub$crosshair",draw.desc,null,null);
            guard(wrapper,"shouldCancelVanillaCrosshair","()Z",RETURN);
            wrapper.visitVarInsn(ALOAD,0);
            for(int i=1;i<=6;i++) wrapper.visitVarInsn(ILOAD,i);
            draw.accept(wrapper);
            wrapper.visitInsn(RETURN);
            owner.methods.add(wrapper);
            m.instructions.set(n,new MethodInsnNode(INVOKESPECIAL,owner.name,wrapper.name,wrapper.desc,false));
            return;
        }
        warn("crosshair");
    }
    private static boolean constant(AbstractInsnNode n,int value){
        return n instanceof IntInsnNode && ((IntInsnNode)n).operand==value;
    }
}
