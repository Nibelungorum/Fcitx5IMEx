package cn.howxu.fcitx5imex.bootstrap.forge;

import cpw.mods.modlauncher.api.IEnvironment;
import cpw.mods.modlauncher.api.ITransformationService;
import cpw.mods.modlauncher.api.ITransformer;

import java.util.List;
import java.util.Set;

public final class TransformationService implements ITransformationService {
    @Override public String name() { return "fcitx5imex"; }
    @Override public void initialize(IEnvironment environment) {}
    @Override public void onLoad(IEnvironment environment, Set<String> services) {}

    @Override public List<ITransformer> transformers() {
        return List.of(new KeyboardTransformer());
    }
}
