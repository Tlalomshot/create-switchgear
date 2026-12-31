package com.switchgear.compat;

import org.objectweb.asm.tree.ClassNode;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

import java.util.List;
import java.util.Set;

/** Wires are drawn differently in Electro Energetics 1.1 and 1.2, so only the mixin for the installed one is used. And only 1.2 shows a frequency at a terminal. */
public class MixinChoice implements IMixinConfigPlugin {
    @Override
    public boolean shouldApplyMixin(String target, String mixin) {
        if (mixin.endsWith(".WireVisualMixin") || mixin.endsWith(".VoltageEntry11Mixin"))
            return !CeeVersion.NEW;
        if (mixin.endsWith(".WireVisual12Mixin") || mixin.endsWith(".VoltageEntryMixin"))
            return CeeVersion.NEW;
        return true;
    }

    @Override
    public void onLoad(String mixinPackage) {
    }

    @Override
    public String getRefMapperConfig() {
        return null;
    }

    @Override
    public void acceptTargets(Set<String> mine, Set<String> others) {
    }

    @Override
    public List<String> getMixins() {
        return null;
    }

    @Override
    public void preApply(String target, ClassNode node, String mixin, IMixinInfo info) {
    }

    @Override
    public void postApply(String target, ClassNode node, String mixin, IMixinInfo info) {
    }
}