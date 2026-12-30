package com.switchgear.test;

import com.george_vi.electroenergetics.CEEBlocks;
import com.george_vi.electroenergetics.CEEItems;
import com.george_vi.electroenergetics.content.electrical_panel.ElectricalPanelDevice;
import com.george_vi.electroenergetics.content.electrical_panel.attachments.MCBPanelAttachment;
import com.george_vi.electroenergetics.content.electrical_panel.attachments.PanelAttachment;
import com.mojang.logging.LogUtils;
import com.simibubi.create.AllItems;
import com.switchgear.Switchgear;
import com.switchgear.device.McbDevice;
import com.switchgear.home.HomePanelBlock;
import com.switchgear.home.HomePanelKind;
import com.switchgear.rcd.RcdType;
import com.switchgear.socket.GfciBlock;
import com.switchgear.socket.GfciDevice;
import com.switchgear.socket.SocketBlock;
import com.switchgear.socket.SocketDevice;
import com.switchgear.socket.SocketKind;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;

/** Panels for homes hold the same breakers as the panel of Electro Energetics, and the outlet with the two buttons. */
@GameTestHolder(TestMod.SECOND)
@PrefixGameTestTemplate(false)
public class HomePanelTests {
    private static final BlockPos BATTERY = new BlockPos(1, 1, 1);
    private static final BlockPos[] LOADS = {new BlockPos(1, 1, 6), new BlockPos(3, 1, 6), new BlockPos(5, 1, 6)};

    private static void place(GameTestHelper helper, BlockPos pos, HomePanelKind kind) {
        BlockState state = Switchgear.HOME_PANELS.get(kind).get().defaultBlockState().setValue(HomePanelBlock.FACING, Direction.NORTH);
        helper.setBlock(pos, state);
        BlockPos abs = helper.absolutePos(pos);
        helper.getLevel().setBlockAndUpdate(abs, Block.updateFromNeighbourShapes(helper.getLevel().getBlockState(abs), helper.getLevel(), abs));
    }

    private static BlockHitResult hit(GameTestHelper helper, BlockPos pos, double x, double y, double z) {
        BlockPos abs = helper.absolutePos(pos);
        return new BlockHitResult(Vec3.atLowerCornerOf(abs).add(x / 16, y / 16, z / 16), Direction.NORTH, abs, false);
    }

    /** @param x of the model, which grows to the left */
    private static boolean use(Kit kit, BlockPos pos, ItemStack stack, double x, double y, double z) {
        kit.player.setItemInHand(InteractionHand.MAIN_HAND, stack);
        BlockPos abs = kit.helper.absolutePos(pos);
        return kit.helper.getLevel().getBlockState(abs).useItemOn(stack, kit.helper.getLevel(), kit.player, InteractionHand.MAIN_HAND, hit(kit.helper, pos, x, y, z)).consumesAction();
    }

    private static List<PanelAttachment> devices(Kit kit, BlockPos pos) {
        return Arrays.stream(kit.device(pos, ElectricalPanelDevice.class).attachments).filter(Objects::nonNull).toList();
    }

    /** Three single pole breakers next to each other in every kind, those of Electro Energetics and ours, with a load each. */
    private static void breakers(GameTestHelper helper, HomePanelKind kind, boolean ours) {
        Kit kit = new Kit(helper);
        BlockPos pos = Kit.A;
        place(helper, pos, kind);
        kit.battery(BATTERY);
        for (BlockPos load : LOADS)
            kit.resistor(load);
        java.util.function.Supplier<ItemStack> breaker = () -> ours ? Switchgear.DEVICES.get("mcb_1p").toStack() : new ItemStack(CEEItems.MINIATURE_CIRCUIT_BREAKER.get());
        for (double x : new double[]{4, 8, 12})
            helper.assertTrue(use(kit, pos, breaker.get(), x, 8, 11), kind + " refuses a breaker at " + x);
        List<PanelAttachment> all = devices(kit, pos);
        helper.assertTrue(all.size() == 3, all.size() + " breakers instead of 3");
        for (PanelAttachment one : all)
            helper.assertTrue(Math.abs(one.slot.shape.getXsize() - 4 / 16d) < 1e-6, "a breaker is " + one.slot.shape.getXsize() * 16 + " pixels wide");

        helper.startSequence()
                .thenExecuteAfter(8, () -> {
                    kit.volts(BATTERY, 230);
                    for (int i = 0; i < 3; i++) {
                        PanelAttachment one = all.get(i);
                        kit.wire(kit.plus(BATTERY), one.nodes[0]);
                        kit.wire(one.nodes[1], kit.node(LOADS[i], 0));
                        kit.wire(kit.node(LOADS[i], 1), kit.minus(BATTERY));
                        kit.ohms(LOADS[i], 100);
                    }
                })
                .thenExecuteAfter(10, () -> {
                    for (BlockPos load : LOADS)
                        kit.near(0, kit.voltage(load), 1, "voltage behind an open breaker");
                    // The first two by hand
                    for (int i = 0; i < 2; i++)
                        helper.assertTrue(use(kit, pos, ItemStack.EMPTY, all.get(i).slot.shape.getCenter().x * 16, 8, 11), "a click does nothing");
                })
                .thenExecuteAfter(10, () -> {
                    for (int i = 0; i < 2; i++) {
                        helper.assertTrue(all.get(i) instanceof McbDevice m ? m.closed : ((MCBPanelAttachment) all.get(i)).isClosed, "breaker " + i + " is still open");
                        kit.near(230, kit.voltage(LOADS[i]), 2, "voltage behind breaker " + i);
                    }
                    kit.near(0, kit.voltage(LOADS[2]), 1, "voltage behind the last breaker");
                    LogUtils.getLogger().info("[ev] {} {}: {} V, {} V, {} V", kind, ours ? "mcb_1p" : "CEE", kit.voltage(LOADS[0]), kit.voltage(LOADS[1]), kit.voltage(LOADS[2]));

                    // And out again
                    ItemStack wrench = AllItems.WRENCH.asStack();
                    kit.player.setItemInHand(InteractionHand.MAIN_HAND, wrench);
                    kit.player.setShiftKeyDown(true);
                    BlockState state = helper.getBlockState(pos);
                    ((HomePanelBlock) state.getBlock()).onSneakWrenched(state, new UseOnContext(helper.getLevel(), kit.player, InteractionHand.MAIN_HAND, wrench, hit(helper, pos, all.getFirst().slot.shape.getCenter().x * 16, 8, 11)));
                    kit.player.setShiftKeyDown(false);
                    helper.assertTrue(helper.getBlockState(pos).getBlock() == state.getBlock(), "the wrench took the panel");
                    helper.assertTrue(devices(kit, pos).size() == 2, "the breaker is still in the panel");
                    helper.assertTrue(kit.player.getInventory().countItem(breaker.get().getItem()) == 1, "the breaker was not given back");
                })
                .thenSucceed();
    }

    @GameTest(template = "empty", timeoutTicks = 200)
    public static void consumerUnitHoldsTheirBreakers(GameTestHelper helper) {
        breakers(helper, HomePanelKind.CONSUMER_UNIT, false);
    }

    @GameTest(template = "empty", timeoutTicks = 200)
    public static void consumerUnitHoldsOurBreakers(GameTestHelper helper) {
        breakers(helper, HomePanelKind.CONSUMER_UNIT, true);
    }

    @GameTest(template = "empty", timeoutTicks = 200)
    public static void apartmentPanelHoldsBreakers(GameTestHelper helper) {
        breakers(helper, HomePanelKind.APARTMENT, true);
    }

    @GameTest(template = "empty", timeoutTicks = 200)
    public static void loadCenterHoldsBreakers(GameTestHelper helper) {
        breakers(helper, HomePanelKind.LOAD_CENTER, false);
    }

    /** Every device of the mod that fits an electrical panel, without a rail from the player. */
    @GameTest(template = "empty")
    public static void everythingElseFits(GameTestHelper helper) {
        Kit kit = new Kit(helper);
        List<ItemStack> all = new ArrayList<>();
        Switchgear.DEVICES.values().forEach(item -> all.add(item.toStack()));
        Switchgear.RCDS.values().forEach(item -> all.add(item.toStack()));
        all.add(new ItemStack(CEEBlocks.ENERGY_METER.get()));
        BlockPos pos = Kit.A;
        for (ItemStack item : all) {
            helper.setBlock(pos, net.minecraft.world.level.block.Blocks.AIR);
            place(helper, pos, HomePanelKind.APARTMENT);
            var event = net.neoforged.neoforge.common.CommonHooks.onRightClickBlock(withItem(kit, item), InteractionHand.MAIN_HAND, helper.absolutePos(pos), hit(helper, pos, 7.2, 8, 11));
            helper.assertFalse(event.isCanceled(), item + " wants a rail");
            helper.assertTrue(use(kit, pos, item, 7.2, 8.1, 11), item + " does not fit");
        }
        helper.succeed();
    }

    private static net.minecraft.world.entity.player.Player withItem(Kit kit, ItemStack item) {
        kit.player.setItemInHand(InteractionHand.MAIN_HAND, item);
        return kit.player;
    }

    @GameTest(template = "empty")
    public static void neighboursShareOneDoor(GameTestHelper helper) {
        Kit kit = new Kit(helper);
        BlockPos right = new BlockPos(3, 2, 4), left = right.east(), above = right.above(), other = right.west();
        for (BlockPos pos : new BlockPos[]{right, left, above})
            place(helper, pos, HomePanelKind.CONSUMER_UNIT);
        place(helper, other, HomePanelKind.LOAD_CENTER);
        BlockState state = helper.getBlockState(right);
        // It looks north, so its left side is in the east.
        helper.assertTrue(!state.getValue(HomePanelBlock.LEFT) && state.getValue(HomePanelBlock.RIGHT) && !state.getValue(HomePanelBlock.TOP) && state.getValue(HomePanelBlock.BOTTOM), "ends of " + state);
        helper.assertTrue(helper.getBlockState(left).getValue(HomePanelBlock.LEFT) && !helper.getBlockState(left).getValue(HomePanelBlock.RIGHT), "ends of " + helper.getBlockState(left));

        helper.assertTrue(use(kit, right, Switchgear.DEVICES.get("mcb_1p").toStack(), 8, 8, 11), "not inserted");
        McbDevice breaker = (McbDevice) devices(kit, right).getFirst();
        // The wall at the right
        helper.assertTrue(use(kit, right, ItemStack.EMPTY, 0.7, 8, 6), "the frame does nothing");
        for (BlockPos pos : new BlockPos[]{right, left, above})
            helper.assertFalse(helper.getBlockState(pos).getValue(HomePanelBlock.OPEN), "still open at " + pos);
        helper.assertTrue(helper.getBlockState(other).getValue(HomePanelBlock.OPEN), "closes the panel next to it");
        var block = (HomePanelBlock) state.getBlock();
        helper.assertFalse(block.isNodeAccessible(helper.getLevel(), helper.absolutePos(right), helper.getBlockState(right), breaker.nodes[0].id()), "wires go through the door");
        helper.assertTrue(devices(kit, right).size() == 1, "the breaker is gone");

        // The breaker is behind the door now.
        use(kit, right, ItemStack.EMPTY, 8, 8, 5.2);
        helper.assertFalse(breaker.closed, "switched through the closed door");
        helper.assertTrue(helper.getBlockState(above).getValue(HomePanelBlock.OPEN), "the door stays closed");

        use(kit, right, new ItemStack(Items.RED_DYE), 1, 8, 11);
        helper.assertTrue(helper.getBlockState(right).getBlock() == block, "paint turns it into " + helper.getBlockState(right));
        for (HomePanelKind kind : HomePanelKind.values())
            helper.assertTrue(Kit.craftable(helper, kind.id), kind + " has no recipe");
        helper.assertTrue(Kit.craftable(helper, "socket_gfci"), "no recipe");
        helper.succeed();
    }

    // ---- outlet

    private static final BlockPos OUTLET = new BlockPos(4, 2, 3);

    /** 3 mA to earth are fine, 12 mA are not. Then the buttons. Everything behind the outlet goes off with it. */
    @GameTest(template = "empty", timeoutTicks = 400)
    public static void outletTripsAtFiveMilliamps(GameTestHelper helper) {
        Kit kit = new Kit(helper);
        kit.battery(BATTERY);
        BlockPos lamp = LOADS[0], next = LOADS[1], leak = LOADS[2];
        for (BlockPos load : LOADS)
            kit.resistor(load);
        helper.setBlock(OUTLET, Switchgear.SOCKETS.get(SocketKind.GFCI).get().defaultBlockState().setValue(SocketBlock.FACING, Direction.NORTH));
        GfciDevice outlet = (GfciDevice) kit.device(OUTLET, SocketDevice.class);
        helper.startSequence()
                .thenExecuteAfter(8, () -> {
                    kit.volts(BATTERY, 120);
                    kit.ohms(lamp, 60);
                    kit.ohms(next, 60);
                    kit.ohms(leak, 40_000);
                    kit.wire(kit.plus(BATTERY), kit.node(OUTLET, 0));
                    kit.wire(kit.minus(BATTERY), kit.node(OUTLET, 3));
                    kit.wire(kit.node(OUTLET, GfciDevice.LOAD_L), kit.node(next, 0));
                    kit.wire(kit.node(OUTLET, GfciDevice.LOAD_N), kit.node(next, 1));
                    // The neutral is earthed at the source, so the leak ends there.
                    kit.wire(kit.node(OUTLET, GfciDevice.LOAD_L), kit.node(leak, 0));
                    kit.wire(kit.node(leak, 1), kit.minus(BATTERY));
                    ItemStack plug = Switchgear.PLUGS.get(SocketKind.SINGLE_PHASE).toStack();
                    plug.set(Switchgear.PLUG_MACHINE.get(), helper.absolutePos(lamp));
                    use(kit, OUTLET, plug, 8, 11, 14);
                    helper.assertTrue(outlet.machine() != null, "the plug does not fit");
                })
                .thenExecuteAfter(20, () -> {
                    helper.assertTrue(outlet.closed, "trips at 3 mA");
                    kit.near(120, kit.voltage(lamp), 1, "at the plug");
                    kit.near(120, kit.voltage(next), 1, "at the next outlet");
                    kit.ohms(leak, 10_000);
                })
                .thenExecuteAfter(10, () -> {
                    helper.assertFalse(outlet.closed, "does not trip at 12 mA");
                    helper.assertTrue(helper.getBlockState(OUTLET).getValue(GfciBlock.TRIPPED), "the button stays in");
                    kit.near(0, kit.voltage(lamp), 0.5, "at the plug after the trip");
                    kit.near(0, kit.voltage(next), 0.5, "behind the outlet after the trip");
                    kit.ohms(leak, 1e9);
                    use(kit, OUTLET, ItemStack.EMPTY, 6.8, 8, 14);
                })
                .thenExecuteAfter(15, () -> {
                    helper.assertTrue(outlet.closed && outlet.machine() != null, "RESET does nothing, or pulls the plug");
                    kit.near(120, kit.voltage(lamp), 1, "after the reset");
                    use(kit, OUTLET, ItemStack.EMPTY, 9.2, 8, 14);
                })
                .thenExecuteAfter(10, () -> {
                    helper.assertFalse(outlet.closed, "TEST does nothing");
                    use(kit, OUTLET, ItemStack.EMPTY, 8, 11, 14);
                    helper.assertTrue(outlet.machine() == null && kit.player.getInventory().countItem(Switchgear.PLUGS.get(SocketKind.SINGLE_PHASE).get()) == 1, "the plug was not pulled");
                })
                .thenSucceed();
    }
}
