package cn.howxu.fcitx5imex.bootstrap.forge.mixin;

import org.spongepowered.asm.mixin.Mixin;

// Select the client class for the Mixin pipeline. KeyboardExtension installs the hooks.
@Mixin(targets = "net.minecraft.client.KeyboardHandler", remap = false)
abstract class KeyboardHandlerMixin {}
