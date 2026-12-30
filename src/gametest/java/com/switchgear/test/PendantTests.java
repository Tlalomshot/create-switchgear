package com.switchgear.test;

import com.george_vi.electroenergetics.CEEWireTypes;
import com.george_vi.electroenergetics.foundation.nodes.InWorldNodeConnection;
import com.george_vi.electroenergetics.simulation.infrastructure.InfrastructureSavedData;
import com.switchgear.Switchgear;
import com.switchgear.pendant.PendantBlock;
import com.switchgear.pendant.PendantBlockEntity;
import com.switchgear.pendant.PendantCableBlock;
import com.switchgear.pendant.PendantCardDevice;
import com.switchgear.pendant.PendantPayload;
import com.switchgear.wiretag.WireTag;
import com.switchgear.wiretag.WireTagTextPayload;
import com.switchgear.wiretag.WireTags;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** The pendant with its card, and the numbers on the wires. */
@GameTestHolder(TestMod.SECOND)
@PrefixGameTestTemplate(false)
public class PendantTests {
    private static final BlockPos BATTERY = new BlockPos(1, 1, 1), LOAD = new BlockPos(6, 1, 1), PANEL = new BlockPos(3, 2, 6), CEILING = new BlockPos(6, 6, 4);

    /** In the list of the level, but without a connection. */
    private static ServerPlayer player(GameTestHelper helper, int number) {
        var player = new net.neoforged.neoforge.common.util.FakePlayer(helper.getLevel(), new com.mojang.authlib.GameProfile(new java.util.UUID(helper.absolutePos(BlockPos.ZERO).asLong(), number), "pendant" + number));
        player.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
        helper.getLevel().addNewPlayer(player);
        return player;
    }

    private static void leave(ServerPlayer player) {
        player.serverLevel().removePlayerImmediately(player, net.minecraft.world.entity.Entity.RemovalReason.DISCARDED);
    }

    private static ItemStack remote(ServerPlayer player) {
        return player.getInventory().items.stream().filter(stack -> stack.is(Switchgear.PENDANT_REMOTE.get())).findFirst().orElse(ItemStack.EMPTY);
    }

    /** Hangs one from a ceiling, as a player does. @return where its lower end is */
    private static BlockPos hang(GameTestHelper helper, ServerPlayer player, BlockPos ceiling, BlockPos card) {
        helper.setBlock(ceiling, Blocks.STONE);
        ItemStack stack = new ItemStack(Switchgear.PENDANT_ITEM.get());
        if (card != null)
            stack.set(Switchgear.PENDANT_CARD.get(), card);
        player.setItemInHand(InteractionHand.MAIN_HAND, stack);
        BlockPos abs = helper.absolutePos(ceiling);
        stack.useOn(new UseOnContext(player, InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(abs).add(0, -0.5, 0), Direction.DOWN, abs, false)));
        player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        for (int y = 1; y < 8; y++)
            if (helper.getBlockState(ceiling.below(y)).getBlock() instanceof PendantBlock)
                return ceiling.below(y);
        helper.fail("no pendant below " + ceiling);
        return null;
    }

    @GameTest(template = "empty", timeoutTicks = 400)
    public static void buttonsInTheHandSwitchTheRelays(GameTestHelper helper) {
        Kit kit = new Kit(helper);
        kit.battery(BATTERY);
        kit.resistor(LOAD);
        PendantCardDevice card = kit.panel(PANEL, PendantCardDevice.ID);
        ServerPlayer player = player(helper, 3);
        BlockPos pos = hang(helper, player, CEILING, helper.absolutePos(PANEL));
        player.setPos(Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(5, 1, 4))));
        PendantBlockEntity pendant = (PendantBlockEntity) helper.getBlockEntity(pos);
        // Somebody who holds a button sends it again and again.
        int[] held = {0};
        helper.onEachTick(() -> {
            if (held[0] != 0 && helper.getTick() % 4 == 0)
                new PendantPayload(held[0]).apply(player);
        });
        helper.startSequence()
                .thenExecuteAfter(8, () -> {
                    kit.volts(BATTERY, 24);
                    kit.ohms(LOAD, 100);
                    kit.wire(kit.plus(BATTERY), card.node(PendantCardDevice.L));
                    kit.wire(kit.minus(BATTERY), card.node(PendantCardDevice.M));
                    kit.wire(kit.plus(BATTERY), card.node(PendantCardDevice.COM));
                    kit.wire(card.node(PendantCardDevice.RELAYS[0]), kit.node(LOAD, 0));
                    kit.wire(kit.minus(BATTERY), kit.node(LOAD, 1));
                    helper.assertFalse(new PendantPayload(PendantCardDevice.UP).apply(player), "works without the pendant in the hand");
                    pendant.use(player);
                    helper.assertTrue(player.getMainHandItem().is(Switchgear.PENDANT_REMOTE.get()) && helper.getBlockState(pos).getValue(PendantBlock.TAKEN), "not in the hand");
                })
                .thenExecuteAfter(15, () -> {
                    helper.assertTrue(pendant.state() == PendantBlockEntity.State.READY && card.closed == 0, "not ready: " + pendant.state());
                    kit.near(0, kit.voltage(LOAD), 0.1, "voltage before a button is held");
                    held[0] = PendantCardDevice.UP;
                })
                .thenExecuteAfter(30, () -> {
                    helper.assertTrue(card.closed == PendantCardDevice.UP, "relays " + card.closed);
                    kit.near(24, kit.voltage(LOAD), 0.5, "voltage behind the relay");
                    held[0] = PendantCardDevice.UP | PendantCardDevice.DOWN | PendantCardDevice.LEFT;
                })
                .thenExecuteAfter(12, () -> {
                    helper.assertTrue(card.closed == PendantCardDevice.LEFT, "up and down together: " + card.closed);
                    // The connection breaks while a button is held.
                    held[0] = 0;
                })
                .thenExecuteAfter(25, () -> {
                    helper.assertTrue(card.closed == 0, "a relay stays closed");
                    held[0] = PendantCardDevice.UP;
                })
                .thenExecuteAfter(8, () -> new PendantPayload(PendantCardDevice.UP | PendantPayload.STOP).apply(player))
                .thenExecuteAfter(8, () -> {
                    helper.assertTrue(card.closed == 0 && card.stopped && pendant.isStopped(), "the emergency stop does nothing");
                    kit.near(0, kit.voltage(LOAD), 0.1, "voltage after the emergency stop");
                    new PendantPayload(PendantPayload.STOP).apply(player);
                })
                .thenExecuteAfter(12, () -> {
                    helper.assertTrue(card.closed == PendantCardDevice.UP && !card.stopped, "stays stopped");
                    held[0] = 0;
                    pendant.use(player);
                    helper.assertTrue(remote(player).isEmpty() && !helper.getBlockState(pos).getValue(PendantBlock.TAKEN) && pendant.holder() == null, "does not go back to its hook");
                    kit.volts(BATTERY, 0);
                })
                .thenExecuteAfter(25, () -> {
                    helper.assertTrue(pendant.state() == PendantBlockEntity.State.NO_POWER, "ready without 24 V");
                    leave(player);
                })
                .thenSucceed();
    }

    /** It is never lost, whatever happens to the item. */
    @GameTest(template = "empty", timeoutTicks = 200)
    public static void thePendantComesBack(GameTestHelper helper) {
        ServerPlayer player = player(helper, 1), other = player(helper, 2);
        BlockPos pos = hang(helper, player, CEILING, null);
        Vec3 near = Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(5, 1, 4)));
        player.setPos(near);
        other.setPos(near);
        PendantBlockEntity pendant = (PendantBlockEntity) helper.getBlockEntity(pos);
        // One block is free below it.
        helper.assertTrue(helper.getBlockState(pos.below()).isAir() && !helper.getBlockState(pos.below(2)).isAir() && helper.getBlockState(pos.above()).getBlock() instanceof PendantCableBlock && helper.getBlockState(CEILING.below()).getValue(PendantCableBlock.TOP), "hangs at " + pos);
        helper.startSequence()
                .thenExecuteAfter(2, () -> {
                    pendant.use(player);
                    pendant.use(other);
                    helper.assertTrue(remote(other).isEmpty() && player.getUUID().equals(pendant.holder()), "two have it");
                    // A copy in another inventory is worth nothing.
                    other.getInventory().add(remote(player).copy());
                })
                .thenExecuteAfter(3, () -> {
                    other.getInventory().tick();
                    helper.assertTrue(remote(other).isEmpty(), "a copy stays");
                    player.setPos(near.add(40, 0, 0));
                })
                .thenExecuteAfter(3, () -> {
                    helper.assertTrue(pendant.holder() == null && remote(player).isEmpty(), "reaches 40 blocks");
                    player.setPos(near);
                    pendant.use(player);
                    player.getInventory().clearContent();
                })
                .thenExecuteAfter(3, () -> {
                    helper.assertTrue(pendant.holder() == null && !helper.getBlockState(pos).getValue(PendantBlock.TAKEN), "lost with its item");
                    pendant.use(player);
                    // Without the ceiling everything comes down.
                    helper.setBlock(CEILING, Blocks.AIR);
                })
                .thenExecuteAfter(4, () -> {
                    player.getInventory().tick();
                    helper.assertTrue(helper.getBlockState(pos).isAir() && helper.getBlockState(pos.above()).isAir(), "stays in the air");
                    helper.assertTrue(remote(player).isEmpty(), "a pendant without a hook");
                    helper.assertItemEntityPresent(Switchgear.PENDANT_ITEM.get(), pos, 4);
                    leave(player);
                    leave(other);
                })
                .thenSucceed();
    }

    @GameTest(template = "empty", timeoutTicks = 100)
    public static void numbersStayWithTheirWire(GameTestHelper helper) {
        helper.assertTrue(WireTag.next("9").equals("10") && WireTag.next("L1").equals("L2") && WireTag.next("A09").equals("A10") && WireTag.next("N").equals("N") && WireTag.next("9999").equals("1"), "wrong order: " + WireTag.next("9999"));
        helper.assertTrue(WireTag.clean("l1 \u00a7k<>xyz").equals("L1KX") && WireTag.clean("").equals("1"), "cleaned to " + WireTag.clean("l1 \u00a7k<>xyz"));
        Kit kit = new Kit(helper);
        kit.battery(BATTERY);
        kit.resistor(LOAD);
        var level = helper.getLevel();
        var a = kit.plus(BATTERY);
        var b = kit.node(LOAD, 0);
        InWorldNodeConnection wire = new InWorldNodeConnection(a, b);
        helper.startSequence()
                .thenExecuteAfter(4, () -> {
                    WireTags tags = WireTags.get(level);
                    helper.assertFalse(tags.put(level, a, "1", false), "a number without a wire");
                    kit.wire(a, b);
                    helper.assertTrue(tags.put(level, b, "12", true) && tags.at(wire) != null && tags.at(wire).text().equals("12") && tags.at(wire).yellow(), "no number");
                    // The second wire at the same terminal gets its own.
                    InfrastructureSavedData.load(level).connect(a, kit.node(LOAD, 1), CEEWireTypes.COPPER.get());
                    tags.put(level, a, "13", false);
                    helper.assertTrue(tags.at(wire).text().equals("12") && tags.at(new InWorldNodeConnection(a, kit.node(LOAD, 1))).text().equals("13"), "the first one is written over");
                    InfrastructureSavedData.load(level).removeConnection(wire);
                    var stack = new ItemStack(Switchgear.WIRE_TAG_WHITE.get());
                    kit.player.setItemInHand(InteractionHand.MAIN_HAND, stack);
                    helper.assertTrue(new WireTagTextPayload("24+").apply(kit.player) && com.switchgear.wiretag.WireTagItem.text(stack).equals("24+"), "text of the item");
                })
                .thenExecuteAfter(15, () -> {
                    WireTags tags = WireTags.get(level);
                    helper.assertTrue(tags.at(wire) == null, "stays without its wire");
                    helper.assertTrue(tags.remove(level, a) == 1 && tags.remove(level, a) == 0, "cannot be taken off");
                })
                .thenSucceed();
    }
}