package com.switchgear.test;

import com.switchgear.Switchgear;
import com.switchgear.device.BreakerDevice;
import com.switchgear.device.PanelDevice;
import com.switchgear.device.PowerSupplyDevice;
import com.switchgear.device.TransformerPanelDevice;
import com.switchgear.rail.DinRail;
import com.switchgear.rail.HalfWidthType;
import com.george_vi.electroenergetics.content.electrical_panel.ElectricalPanelBlockEntity;
import com.george_vi.electroenergetics.content.electrical_panel.ElectricalPanelDevice;
import com.george_vi.electroenergetics.content.electrical_panel.ElectricalPanelSlot;
import com.george_vi.electroenergetics.content.electrical_panel.attachments.PanelAttachment;
import com.george_vi.electroenergetics.content.electrical_panel.attachments.PanelAttachmentType;
import com.simibubi.create.AllItems;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** The DIN rail, two devices on one rail, and the comb busbar. */
@GameTestHolder(TestMod.SECOND)
@PrefixGameTestTemplate(false)
public class RailTests {
    private static final BlockPos S1 = Rig.source(0);
    private static final BlockPos S2 = Rig.source(1);
    private static final BlockPos R1 = Rig.load(0);
    private static final BlockPos R2 = Rig.load(1);
    /** From left to right for somebody who looks at them. */
    private static final BlockPos LEFT = new BlockPos(5, 2, 4);
    private static final BlockPos MIDDLE = new BlockPos(4, 2, 4);
    private static final BlockPos RIGHT = new BlockPos(3, 2, 4);

    private static ElectricalPanelBlockEntity panel(Kit kit, BlockPos pos) {
        return (ElectricalPanelBlockEntity) kit.helper.getLevel().getBlockEntity(kit.helper.absolutePos(pos));
    }

    private static BlockHitResult hit(Kit kit, BlockPos pos, double x) {
        BlockPos abs = kit.helper.absolutePos(pos);
        return new BlockHitResult(Vec3.atLowerCornerOf(abs).add(x / 16, 0.5, 11 / 16d), Direction.NORTH, abs, false);
    }

    /** @return whether the click gets through to the panel */
    private static boolean allowed(Kit kit, BlockPos pos, ItemStack stack) {
        kit.player.setItemInHand(InteractionHand.MAIN_HAND, stack);
        var event = new PlayerInteractEvent.RightClickBlock(kit.player, InteractionHand.MAIN_HAND, kit.helper.absolutePos(pos), hit(kit, pos, 7));
        NeoForge.EVENT_BUS.post(event);
        return !event.isCanceled();
    }

    private static <T extends PanelDevice> T insert(Kit kit, BlockPos pos, String id, double x, ElectricalPanelSlot slot, Class<T> type) {
        BlockHitResult hit = hit(kit, pos, x);
        kit.helper.getLevel().getBlockState(hit.getBlockPos()).useItemOn(Switchgear.DEVICES.get(id).toStack(), kit.helper.getLevel(), kit.player, InteractionHand.MAIN_HAND, hit);
        PanelAttachment attachment = kit.device(pos, ElectricalPanelDevice.class).attachments[slot.ordinal()];
        kit.helper.assertTrue(type.isInstance(attachment), id + " is not in " + slot + " but " + attachment);
        return type.cast(attachment);
    }

    @GameTest(template = "empty")
    public static void devicesNeedARail(GameTestHelper helper) {
        Kit kit = new Kit(helper);
        kit.placePanel(LEFT);
        ItemStack breaker = Switchgear.DEVICES.get("breaker_3p").toStack();
        helper.assertFalse(allowed(kit, LEFT, breaker), "a breaker holds without a rail");
        helper.assertTrue(allowed(kit, LEFT, Switchgear.DEVICES.get("transformer_3p_400_690_dry").toStack()), "the big transformer wants a rail");
        helper.assertTrue(allowed(kit, LEFT, new ItemStack(Items.STICK)), "a stick wants a rail");

        ItemStack rails = Switchgear.DIN_RAIL_ITEM.toStack(2);
        kit.player.setItemInHand(InteractionHand.MAIN_HAND, rails);
        rails.useOn(new UseOnContext(kit.player, InteractionHand.MAIN_HAND, hit(kit, LEFT, 7)));
        helper.assertTrue(DinRail.isIn(panel(kit, LEFT)) && rails.getCount() == 1, "the rail was not mounted");
        rails.useOn(new UseOnContext(kit.player, InteractionHand.MAIN_HAND, hit(kit, LEFT, 7)));
        helper.assertTrue(rails.getCount() == 1, "a second rail fits");
        helper.assertTrue(allowed(kit, LEFT, breaker), "a breaker does not go onto the rail");

        // The rail survives saving, and comes off with a wrench.
        var registries = helper.getLevel().registryAccess();
        CompoundTag saved = panel(kit, LEFT).saveWithoutMetadata(registries);
        kit.placePanel(RIGHT);
        panel(kit, RIGHT).loadWithComponents(saved, registries);
        helper.assertTrue(panel(kit, RIGHT).getData(Switchgear.DIN_RAIL), "the rail was not saved");
        CompoundTag packet = panel(kit, LEFT).getUpdateTag(registries);
        kit.placePanel(MIDDLE);
        panel(kit, MIDDLE).handleUpdateTag(packet, registries);
        helper.assertTrue(panel(kit, MIDDLE).getData(Switchgear.DIN_RAIL), "the clients do not hear of the rail");

        kit.player.getInventory().clearContent();
        kit.player.setShiftKeyDown(true);
        helper.assertFalse(allowed(kit, LEFT, AllItems.WRENCH.asStack()), "the wrench goes for the panel instead of the rail");
        helper.assertFalse(DinRail.isIn(panel(kit, LEFT)), "the rail is still there");
        helper.assertTrue(kit.player.getInventory().countItem(Switchgear.DIN_RAIL_ITEM.get()) == 1, "the rail was not given back");
        kit.player.setShiftKeyDown(false);

        helper.getLevel().destroyBlock(helper.absolutePos(RIGHT), true);
        int dropped = helper.getLevel().getEntitiesOfClass(ItemEntity.class, new AABB(helper.absolutePos(RIGHT)).inflate(2)).stream()
                .filter(e -> e.getItem().is(Switchgear.DIN_RAIL_ITEM.get())).mapToInt(e -> e.getItem().getCount()).sum();
        helper.assertTrue(dropped == 1, "a broken panel drops " + dropped + " rails");
        for (String id : new String[]{"din_rail", "comb_busbar"})
            helper.assertTrue(helper.getLevel().getRecipeManager().byKey(Switchgear.rl(id)).isPresent(), id + " has no recipe");
        helper.succeed();
    }

    /** The model of a device is found by its id. A wrong one crashes the game as soon as somebody looks at the device. */
    @GameTest(template = "empty")
    public static void everyDeviceKnowsItsId(GameTestHelper helper) {
        for (var entry : Switchgear.DEVICES.entrySet()) {
            PanelAttachmentType type = PanelAttachmentType.getForItem(entry.getValue().toStack());
            helper.assertTrue(type != null, entry.getKey() + " cannot be inserted");
            PanelAttachment attachment = type.createNew(helper.absolutePos(LEFT), new com.george_vi.electroenergetics.foundation.nodes.InWorldNode[8],
                    helper.getLevel(), ElectricalPanelSlot.FULL_SLOT, Direction.NORTH, helper.getLevel().registryAccess());
            helper.assertTrue(attachment instanceof PanelDevice device && device.id.equals(entry.getKey()),
                    entry.getKey() + " calls itself " + (attachment instanceof PanelDevice device ? device.id : attachment));
            for (String folder : new String[]{"block", "item"})
                helper.assertTrue(Switchgear.class.getResource("/assets/switchgear/models/" + folder + "/" + entry.getKey() + ".json") != null,
                        entry.getKey() + " has no " + folder + " model");
        }
        helper.succeed();
    }

    /** A transformer and a power supply share a rail without sharing a terminal. */
    @GameTest(template = "empty", timeoutTicks = 200)
    public static void twoDevicesOnOneRail(GameTestHelper helper) {
        Kit kit = new Kit(helper);
        kit.battery(S1);
        kit.battery(S2);
        kit.resistor(R1);
        kit.resistor(R2);
        kit.placePanel(LEFT);
        var transformer = insert(kit, LEFT, "transformer_380_24", 11, ElectricalPanelSlot.HALF_LEFT, TransformerPanelDevice.class);
        var supply = insert(kit, LEFT, "smps_48v", 5, ElectricalPanelSlot.HALF_RIGHT, PowerSupplyDevice.class);
        helper.startSequence()
                .thenExecuteAfter(8, () -> {
                    kit.wire(kit.plus(S1), transformer.node(TransformerPanelDevice.P1));
                    kit.wire(kit.minus(S1), transformer.node(TransformerPanelDevice.P2));
                    kit.wire(transformer.node(TransformerPanelDevice.S1), kit.node(R1, 0));
                    kit.wire(transformer.node(TransformerPanelDevice.S2), kit.node(R1, 1));
                    kit.wire(kit.plus(S2), supply.node(PowerSupplyDevice.L));
                    kit.wire(kit.minus(S2), supply.node(PowerSupplyDevice.N));
                    kit.wire(supply.node(PowerSupplyDevice.PLUS), kit.node(R2, 0));
                    kit.wire(supply.node(PowerSupplyDevice.MINUS), kit.node(R2, 1));
                    kit.volts(S1, 400);
                    kit.volts(S2, 230);
                    kit.ohms(R1, 10);
                    kit.ohms(R2, 10);
                })
                .thenExecuteAfter(60, () -> {
                    kit.near(24, transformer.shown[1], 1.5, "transformer");
                    kit.near(48, supply.shown[1], 1, "power supply");
                    kit.near(400, transformer.shown[0], 3, "primary");
                })
                .thenSucceed();
    }

    /** What used to fill a whole panel moves into its half, together with its wires. */
    @GameTest(template = "empty", timeoutTicks = 200)
    public static void oldWideDevicesBecomeNarrow(GameTestHelper helper) {
        Kit kit = new Kit(helper);
        kit.battery(S1);
        kit.resistor(R1);
        kit.placePanel(LEFT);
        BlockPos abs = helper.absolutePos(LEFT);
        ElectricalPanelDevice device = kit.device(LEFT, ElectricalPanelDevice.class);
        PanelAttachmentType type = PanelAttachmentType.getForItem(Switchgear.DEVICES.get("transformer_380_24").toStack());
        helper.assertTrue(type instanceof HalfWidthType, "not half as wide");
        helper.startSequence()
                .thenExecuteAfter(8, () -> {
        PanelAttachment old = type.createNew(abs, new com.george_vi.electroenergetics.foundation.nodes.InWorldNode[0], helper.getLevel(),
                ElectricalPanelSlot.FULL_SLOT, Direction.NORTH, helper.getLevel().registryAccess());
        old.label = "T1";
        device.attachments[ElectricalPanelSlot.FULL_SLOT.ordinal()] = old;
        panel(kit, LEFT).attachmentUpdate();
        var state = helper.getLevel().getBlockState(abs);
        ((com.george_vi.electroenergetics.content.electrical_panel.ElectricalPanelBlock) state.getBlock()).ensureNodesExist(helper.getLevel(), abs, state);
        // The ids from before this version.
        kit.wire(kit.plus(S1), kit.node(LEFT, 5));
        kit.wire(kit.minus(S1), kit.node(LEFT, 1));
        kit.wire(kit.node(LEFT, 18), kit.node(R1, 0));
        kit.wire(kit.node(LEFT, 14), kit.node(R1, 1));
        old.initialize();
                })
                .thenExecuteAfter(5, () -> { kit.volts(S1, 400); kit.ohms(R1, 10); })
                .thenExecuteAfter(40, () -> {
                    helper.assertTrue(device.attachments[ElectricalPanelSlot.FULL_SLOT.ordinal()] == null, "still in the big slot");
                    helper.assertTrue(device.attachments[ElectricalPanelSlot.HALF_RIGHT.ordinal()] instanceof TransformerPanelDevice, "gone");
                    TransformerPanelDevice moved = (TransformerPanelDevice) device.attachments[ElectricalPanelSlot.HALF_RIGHT.ordinal()];
                    helper.assertTrue("T1".equals(moved.label), "lost its label");
                    kit.near(400, moved.shown[0], 3, "primary");
                    kit.near(24, moved.shown[1], 1.5, "secondary");
                    helper.assertTrue(DinRail.isIn(panel(kit, LEFT)), "no rail behind it");
                })
                .thenSucceed();
    }

    private static void comb(Kit kit, PanelDevice device, ItemStack stack) {
        kit.player.setItemInHand(InteractionHand.MAIN_HAND, stack);
        device.onInteract(stack, kit.player, InteractionHand.MAIN_HAND, hit(kit, LEFT, 7));
    }

    /** L1 and N go from the first panel over a breaker without N to a power supply, without a single wire between them. */
    @GameTest(template = "empty", timeoutTicks = 900)
    public static void combFeedsTheNeighbours(GameTestHelper helper) {
        Kit kit = new Kit(helper);
        kit.supply();
        kit.resistor(R1);
        kit.resistor(R2);
        PanelDevice lamps = kit.panel(LEFT, "phase_lamps");
        BreakerDevice breaker = kit.panel(MIDDLE, "breaker_3p");
        kit.placePanel(RIGHT);
        var supply = insert(kit, RIGHT, "smps_24v", 11, ElectricalPanelSlot.HALF_LEFT, PowerSupplyDevice.class);
        var transformer = insert(kit, RIGHT, "transformer_380_24", 5, ElectricalPanelSlot.HALF_RIGHT, TransformerPanelDevice.class);
        ItemStack combs = Switchgear.COMB_BUSBAR.toStack(8);
        helper.startSequence()
                .thenExecuteAfter(8, () -> {
                    kit.wireSupply();
                    for (int i = 0; i < 3; i++) {
                        kit.volts(Rig.source(i), 200 + 10 * i);
                        kit.wire(kit.plus(Rig.source(i)), lamps.node(BreakerDevice.LINE[i]));
                    }
                    kit.wire(kit.minus(S1), lamps.node(0));
                    kit.wire(breaker.node(5), kit.node(R1, 0));
                    kit.wire(kit.node(R1, 1), kit.minus(S1));
                    kit.wire(breaker.node(3), kit.node(R2, 0));
                    kit.wire(kit.node(R2, 1), kit.minus(S1));
                    kit.ohms(R1, 20);
                    kit.ohms(R2, 22);
                    breaker.settings[0] = 7;
                    breaker.closed = true;

                    comb(kit, transformer, combs);
                    helper.assertTrue(!transformer.comb && combs.getCount() == 8, "a transformer takes a comb");
                    comb(kit, lamps, combs);
                    comb(kit, supply, combs);
                    comb(kit, supply, combs);
                    helper.assertTrue(lamps.comb && supply.comb && combs.getCount() == 6, "combs left: " + combs.getCount());
                })
                .thenExecuteAfter(40, () -> {
                    kit.near(0, breaker.shown[0], 0.05, "current without a comb in between");
                    helper.assertTrue(supply.state == PowerSupplyDevice.State.OFF, "the comb jumps over a device");
                    comb(kit, breaker, combs);
                })
                .thenExecuteAfter(60, () -> {
                    kit.near(10, breaker.shown[0], 0.2, "L1 through the comb");
                    kit.near(10, breaker.shown[2], 0.2, "L3 through the comb");
                    helper.assertTrue(supply.state == PowerSupplyDevice.State.ON, "power supply behind the breaker: " + supply.state);
                    kit.near(200, supply.shown[0], 2, "its input is not L1");

                    kit.player.getInventory().clearContent();
                    comb(kit, breaker, AllItems.WRENCH.asStack());
                    helper.assertTrue(!breaker.comb && kit.player.getInventory().countItem(Switchgear.COMB_BUSBAR.get()) == 1, "the wrench does not remove the comb");
                    helper.assertTrue(lamps.getDrops().size() == 2, "the comb is lost with its device");
                })
                .thenExecuteAfter(40, () -> {
                    kit.near(0, breaker.shown[0], 0.05, "current after removing the comb");
                    comb(kit, breaker, Switchgear.COMB_BUSBAR.toStack());
                    // 200 A for combs of 100 A, drawn from behind the breaker.
                    breaker.closed = false;
                    kit.wire(supply.node(PowerSupplyDevice.L), kit.node(R1, 0));
                    kit.ohms(R1, 1);
                })
                .thenWaitUntil(() -> helper.assertTrue(!lamps.comb || !breaker.comb, "waiting for a comb to melt"))
                .thenSucceed();
    }
}