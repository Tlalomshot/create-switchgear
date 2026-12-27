package com.switchgear.test;

import com.switchgear.Switchgear;
import com.switchgear.cable.PanoWires;
import net.minecraft.core.Registry;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.registries.DeferredRegister;

import java.util.List;

@GameTestHolder(TestMod.FIRST)
@PrefixGameTestTemplate(false)
public class OldIdTests {
    /** Worlds from before 0.20 know everything as elektrikpanosu:something. */
    @GameTest(template = "empty")
    public static void oldIdsLeadToTheNewOnes(GameTestHelper helper) {
        int count = 0;
        for (DeferredRegister<?> register : List.of(Switchgear.DATA, Switchgear.COMPONENTS, Switchgear.BLOCKS, PanoWires.TYPES,
                Switchgear.BLOCK_ENTITIES, Switchgear.SIMULATED_DEVICES, Switchgear.ITEMS, Switchgear.ATTACHMENTS)) {
            Registry<?> registry = register.getRegistry().get();
            helper.assertTrue(!register.getEntries().isEmpty(), "nothing in " + registry.key());
            for (var entry : register.getEntries()) {
                ResourceLocation old = ResourceLocation.fromNamespaceAndPath("elektrikpanosu", entry.getId().getPath());
                helper.assertTrue(registry.get(old) == entry.get() && registry.getOptional(old).isPresent(), old + " of " + registry.key() + " is " + registry.get(old));
                count++;
            }
        }
        helper.assertTrue(count > 250, "only " + count);
        helper.succeed();
    }
}