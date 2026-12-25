package cn.howxu.fcitx5imex.bootstrap.forge;

import org.objectweb.asm.Handle;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.*;
import org.spongepowered.asm.mixin.MixinEnvironment;
import org.spongepowered.asm.mixin.transformer.ext.IExtension;
import org.spongepowered.asm.mixin.transformer.ext.ITargetClassContext;

import static org.objectweb.asm.Opcodes.*;

public final class KeyboardExtension implements IExtension {
    private static final String TARGET = "net/minecraft/client/KeyboardHandler";
    private static final String HOOKS = "cn/howxu/fcitx5imex/InputHooks";
    private static final String BRIDGE = "fcitx5imex$commit";
    private static final System.Logger LOG = System.getLogger("fcitx5imex");

    @Override public boolean checkActive(MixinEnvironment environment) { return true; }
    @Override public void postApply(ITargetClassContext context) {}
    @Override public void export(MixinEnvironment environment, String name, boolean force, ClassNode node) {}

    private static MethodNode find(ClassNode owner, String name, String srg, String desc) {
        var methods = owner.methods.stream().filter(m -> (m.name.equals(name) || m.name.equals(srg))
                && m.desc.equals(desc) && (m.access & ACC_STATIC) == 0).toList();
        return methods.size() == 1 ? methods.get(0) : null;
    }

    @Override public void preApply(ITargetClassContext context) {
        var owner = context.getClassNode();
        if (!TARGET.equals(owner.name)) return;
        var setup = find(owner, "setup", "m_90887_", "(J)V");
        var key = find(owner, "keyPress", "m_90893_", "(JIIII)V");
        var chr = find(owner, "charTyped", "m_90889_", "(JII)V");
        if (setup == null || key == null || chr == null || owner.methods.stream().anyMatch(m -> m.name.equals(BRIDGE))) {
            LOG.log(System.Logger.Level.WARNING, "KeyboardHandler layout not recognized or already transformed");
            return;
        }

        var filter = arguments(4);
        filter.add(new MethodInsnNode(INVOKESTATIC, HOOKS, "filterKey", "(JIIII)Z", false));
        var pass = new LabelNode();
        filter.add(new JumpInsnNode(IFEQ, pass));
        filter.add(new InsnNode(RETURN));
        filter.add(pass);
        filter.add(new FrameNode(F_SAME, 0, null, 0, null));
        key.instructions.insert(filter);
        key.maxStack = Math.max(key.maxStack, 6);

        var onChar = arguments(2);
        onChar.add(new MethodInsnNode(INVOKESTATIC, HOOKS, "onChar", chr.desc, false));
        chr.instructions.insert(onChar);
        chr.maxStack = Math.max(chr.maxStack, 4);

        // Bind this handler and window to an IntConsumer without exporting MC types to Common.
        String receiver = "L" + owner.name + ";";
        var bridge = new MethodNode(ACC_PRIVATE | ACC_STATIC | ACC_SYNTHETIC, BRIDGE,
                "(" + receiver + "JI)V", null, null);
        bridge.instructions.add(new VarInsnNode(ALOAD, 0));
        bridge.instructions.add(arguments(1));
        bridge.instructions.add(new InsnNode(ICONST_0));
        bridge.instructions.add(new MethodInsnNode(INVOKEVIRTUAL, owner.name, chr.name, chr.desc, false));
        bridge.instructions.add(new InsnNode(RETURN));
        bridge.maxStack = 5;
        bridge.maxLocals = 4;
        owner.methods.add(bridge);

        for (var insn : setup.instructions.toArray()) {
            if (insn.getOpcode() != RETURN) continue;
            var install = new InsnList();
            install.add(new VarInsnNode(LLOAD, 1));
            install.add(new VarInsnNode(ALOAD, 0));
            install.add(new VarInsnNode(LLOAD, 1));
            var accept = Type.getMethodType("(I)V");
            install.add(new InvokeDynamicInsnNode("accept", "(" + receiver + "J)Ljava/util/function/IntConsumer;",
                    new Handle(H_INVOKESTATIC, "java/lang/invoke/LambdaMetafactory", "metafactory",
                            "(Ljava/lang/invoke/MethodHandles$Lookup;Ljava/lang/String;Ljava/lang/invoke/MethodType;"
                            + "Ljava/lang/invoke/MethodType;Ljava/lang/invoke/MethodHandle;Ljava/lang/invoke/MethodType;)"
                            + "Ljava/lang/invoke/CallSite;", false),
                    accept, new Handle(H_INVOKESTATIC, owner.name, BRIDGE, bridge.desc, false), accept));
            install.add(new MethodInsnNode(INVOKESTATIC, HOOKS, "install", "(JLjava/util/function/IntConsumer;)V", false));
            setup.instructions.insertBefore(insn, install);
        }
        setup.maxStack = Math.max(setup.maxStack, 5);
        LOG.log(System.Logger.Level.INFO, "Installed KeyboardHandler hooks");
    }

    private static InsnList arguments(int ints) {
        var args = new InsnList();
        args.add(new VarInsnNode(LLOAD, 1));
        for (int i = 0; i < ints; i++) args.add(new VarInsnNode(ILOAD, 3 + i));
        return args;
    }
}
