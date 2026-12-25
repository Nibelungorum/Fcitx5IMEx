package cn.howxu.fcitx5imex.bootstrap.forge.mixin;

import cn.howxu.fcitx5imex.bootstrap.forge.KeyboardExtension;
import org.objectweb.asm.tree.ClassNode;
import org.spongepowered.asm.mixin.MixinEnvironment;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;
import org.spongepowered.asm.mixin.transformer.IMixinTransformer;
import org.spongepowered.asm.mixin.transformer.ext.Extensions;

import java.util.List;
import java.util.Set;

public final class Fcitx5IMExMixinPlugin implements IMixinConfigPlugin {
    @Override public void onLoad(String mixinPackage) {
        var transformer = (IMixinTransformer) MixinEnvironment.getCurrentEnvironment().getActiveTransformer();
        ((Extensions) transformer.getExtensions()).add(new KeyboardExtension());
        System.getLogger("fcitx5imex").log(System.Logger.Level.INFO, "Registered GTO keyboard extension");
    }

    @Override public boolean shouldApplyMixin(String target, String mixin) { return true; }
    @Override public void preApply(String target, ClassNode node, String mixin, IMixinInfo info) {}
    @Override public void postApply(String target, ClassNode node, String mixin, IMixinInfo info) {}
    @Override public String getRefMapperConfig() { return null; }
    @Override public List<String> getMixins() { return null; }
    @Override public void acceptTargets(Set<String> ours, Set<String> others) {}
}
