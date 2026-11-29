package dev.bimbimbambam.inject;

import java.lang.instrument.ClassFileTransformer;
import java.security.ProtectionDomain;

import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Label;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

/**
 * Injects the two hooks into {@code MinecraftClient}:
 *
 * <ul>
 *   <li>{@code tick()V}      head: {@code Bridge.onTick(this)} (was START_CLIENT_TICK)
 *   <li>{@code doAttack()Z}  head: {@code Boolean r = Bridge.onDoAttack(this); if (r != null) return r;}
 *       (was {@code MinecraftClientMixin})
 * </ul>
 *
 * Target class and method names are the yarn (named) forms. Grades, against yarn 1.21.11+build.6:
 *   TARGET            net/minecraft/client/MinecraftClient   B  (named-runtime, confirm on inject)
 *   tick ()V          head insert                            B
 *   doAttack ()Z      head insert                            B
 *
 * Every value drops one grade on the next build until re-confirmed. For an intermediary/obf client
 * these become {@code <unknown, needs mapping>}: take the three names from the intermediary tiny for
 * this version (class_310, the tick/doAttack intermediary method names), swap them in, confirm the
 * retransform lands by the "[bimbim-inject] hooks installed" line in {@link Agent}.
 */
public final class HookTransformer implements ClassFileTransformer {
    static final String TARGET_INTERNAL = "net/minecraft/client/MinecraftClient";
    static final String TARGET_BINARY = "net.minecraft.client.MinecraftClient";
    private static final String BRIDGE = "dev/bimbimbambam/inject/Bridge";

    private boolean touched;

    /** True once the target class was seen and rewritten; {@link Agent} fails loud otherwise. */
    public boolean touched() {
        return touched;
    }

    @Override
    public byte[] transform(ClassLoader loader, String className, Class<?> classBeingRedefined,
            ProtectionDomain pd, byte[] classfileBuffer) {
        if (!TARGET_INTERNAL.equals(className)) return null;

        ClassReader cr = new ClassReader(classfileBuffer);
        ClassWriter cw = new LoaderAwareWriter(cr, loader);
        cr.accept(new ClassVisitor(Opcodes.ASM9, cw) {
            @Override
            public MethodVisitor visitMethod(int access, String name, String desc,
                    String sig, String[] ex) {
                MethodVisitor mv = super.visitMethod(access, name, desc, sig, ex);
                if ("tick".equals(name) && "()V".equals(desc)) return new TickHead(mv);
                if ("doAttack".equals(name) && "()Z".equals(desc)) return new DoAttackHead(mv);
                return mv;
            }
        }, 0);
        touched = true;
        return cw.toByteArray();
    }

    /** {@code Bridge.onTick(this);} at the very top. */
    private static final class TickHead extends MethodVisitor {
        TickHead(MethodVisitor mv) {
            super(Opcodes.ASM9, mv);
        }

        @Override
        public void visitCode() {
            super.visitCode();
            mv.visitVarInsn(Opcodes.ALOAD, 0);
            mv.visitMethodInsn(Opcodes.INVOKESTATIC, BRIDGE, "onTick",
                    "(Ljava/lang/Object;)V", false);
        }
    }

    /** {@code Boolean r = Bridge.onDoAttack(this); if (r != null) return r.booleanValue();} at the top. */
    private static final class DoAttackHead extends MethodVisitor {
        DoAttackHead(MethodVisitor mv) {
            super(Opcodes.ASM9, mv);
        }

        @Override
        public void visitCode() {
            super.visitCode();
            mv.visitVarInsn(Opcodes.ALOAD, 0);
            mv.visitMethodInsn(Opcodes.INVOKESTATIC, BRIDGE, "onDoAttack",
                    "(Ljava/lang/Object;)Ljava/lang/Boolean;", false);
            mv.visitInsn(Opcodes.DUP);
            Label passThrough = new Label();
            mv.visitJumpInsn(Opcodes.IFNULL, passThrough);
            mv.visitMethodInsn(Opcodes.INVOKEVIRTUAL, "java/lang/Boolean", "booleanValue",
                    "()Z", false);
            mv.visitInsn(Opcodes.IRETURN);
            mv.visitLabel(passThrough);
            mv.visitInsn(Opcodes.POP);
        }
    }

    /**
     * COMPUTE_FRAMES needs the instrumented class's own loader to resolve common supertypes;
     * the agent loader can't see Minecraft classes.
     */
    private static final class LoaderAwareWriter extends ClassWriter {
        private final ClassLoader loader;

        LoaderAwareWriter(ClassReader cr, ClassLoader loader) {
            super(cr, ClassWriter.COMPUTE_FRAMES);
            this.loader = loader;
        }

        @Override
        protected ClassLoader getClassLoader() {
            return loader != null ? loader : HookTransformer.class.getClassLoader();
        }
    }
}
