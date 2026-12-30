package com.switchgear.test;

import com.switchgear.CreativeSection;
import com.switchgear.Switchgear;
import com.switchgear.device.AuxRelayDevice;
import com.switchgear.device.PanelDevice;
import com.switchgear.device.SpeedRelayDevice;
import com.switchgear.device.TimeRelayDevice;
import com.switchgear.field.FieldBlock;
import com.switchgear.field.FieldDevice;
import com.switchgear.field.FieldKind;
import com.switchgear.variant.Variants;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.Item;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;

/** What works with 24 V does not work with 230 V, and is not broken by it either. */
@GameTestHolder(TestMod.FIRST)
@PrefixGameTestTemplate(false)
public class ControlVoltageTests {
    private static final BlockPos BATTERY = new BlockPos(1, 1, 1);
    private static final BlockPos SIREN = new BlockPos(7, 1, 7);
    private static final String[] IDS = {"aux_relay_24v", "time_relay", "speed_relay", "plc", "plc_expansion", "thermistor_relay"};

    private static boolean isOn(PanelDevice device) {
        if (device instanceof AuxRelayDevice relay)
            return relay.pulled;
        CompoundTag tag = new CompoundTag();
        device.write(tag, false, device.level.registryAccess());
        return tag.getBoolean("Powered");
    }

    private static int terminal(PanelDevice device, String... names) {
        for (int i = 0; i < device.nodes.length; i++)
            for (String name : names)
                if (((net.minecraft.network.chat.contents.TranslatableContents) device.getNodeLabel(device.level, device.pos, device.level.getBlockState(device.pos), i).getContents()).getKey().equals("switchgear.node." + name))
                    return i;
        throw new IllegalStateException(device + " has no such terminal");
    }

    @GameTest(template = "empty", timeoutTicks = 300)
    public static void relaysAndControllersWant24Volts(GameTestHelper helper) {
        Kit kit = new Kit(helper);
        kit.battery(BATTERY);
        PanelDevice[] devices = new PanelDevice[IDS.length];
        for (int i = 0; i < IDS.length; i++)
            devices[i] = kit.panel(new BlockPos(1 + 2 * (i % 4), 2 + 2 * (i / 4), 4), IDS[i]);
        helper.setBlock(SIREN, Switchgear.FIELD.get(FieldKind.SIREN).get().defaultBlockState().setValue(FieldBlock.FACING, Direction.UP));
        helper.startSequence()
                .thenExecuteAfter(8, () -> {
                    kit.volts(BATTERY, 230);
                    for (PanelDevice device : devices) {
                        kit.wire(kit.plus(BATTERY), device.node(terminal(device, "a1", "l_plus")));
                        kit.wire(kit.minus(BATTERY), device.node(terminal(device, "a2", "m")));
                    }
                    kit.wire(kit.plus(BATTERY), kit.node(SIREN, 0));
                    kit.wire(kit.minus(BATTERY), kit.node(SIREN, 1));
                })
                .thenExecuteAfter(30, () -> { expect(helper, devices, false, "230 V"); kit.volts(BATTERY, 24); })
                .thenExecuteAfter(30, () -> { expect(helper, devices, true, "24 V"); kit.volts(BATTERY, 12); })
                .thenExecuteAfter(30, () -> {
                    helper.assertFalse(isOn(devices[1]), "a time relay runs on 12 V");
                    kit.ac(BATTERY, 24, 0);
                })
                .thenExecuteAfter(40, () -> expect(helper, devices, true, "24 V AC"))
                .thenSucceed();
    }

    private static void expect(GameTestHelper helper, PanelDevice[] devices, boolean on, String volts) {
        for (int i = 0; i < devices.length; i++)
            helper.assertTrue(isOn(devices[i]) == on, IDS[i] + (on ? " is off at " : " is on at ") + volts);
        helper.assertTrue((new Kit(helper).device(SIREN, FieldDevice.class).signal == 1) == on, "siren at " + volts);
    }

    /** They are neither in the creative tab nor can they be crafted or chosen, but those that are in a panel still work. */
    @GameTest(template = "empty")
    public static void retiredDevicesAreGone(GameTestHelper helper) {
        Kit kit = new Kit(helper);
        List<Item> shown = CreativeSection.all().stream().flatMap(section -> section.items().stream()).toList();
        for (String id : Switchgear.RETIRED) {
            Item item = net.minecraft.core.registries.BuiltInRegistries.ITEM.get(Switchgear.rl(id));
            helper.assertTrue(item != net.minecraft.world.item.Items.AIR, "there is no " + id);
            helper.assertFalse(shown.contains(item), id + " is in the creative tab");
            helper.assertTrue(Variants.of(item) == null, id + " can be chosen");
            helper.assertTrue(helper.getLevel().getRecipeManager().getRecipes().stream().noneMatch(r -> r.value().getResultItem(helper.getLevel().registryAccess()).is(item)), id + " can be crafted");
            if (!Switchgear.DEVICES.containsKey(id))
                continue;
            kit.panel(Kit.A, id);
            helper.setBlock(Kit.A, net.minecraft.world.level.block.Blocks.AIR);
        }
        helper.succeed();
    }
}