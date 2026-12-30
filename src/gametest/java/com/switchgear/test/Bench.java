package com.switchgear.test;

import com.switchgear.ThreePoleAttachment;
import com.switchgear.slider.SliderPayload;
import com.switchgear.slider.SliderTarget;
import com.george_vi.electroenergetics.CEEBlocks;
import com.george_vi.electroenergetics.CEEWireTypes;
import com.george_vi.electroenergetics.content.electrical_panel.ElectricalPanelBlock;
import com.george_vi.electroenergetics.content.electrical_panel.ElectricalPanelDevice;
import com.george_vi.electroenergetics.content.electrical_panel.attachments.PanelAttachment;
import com.george_vi.electroenergetics.devices.device.DevicesSavedData;
import com.george_vi.electroenergetics.foundation.nodes.InWorldNode;
import com.george_vi.electroenergetics.simulation.infrastructure.InfrastructureSavedData;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

import java.util.Objects;

/** Helpers for building and operating circuits in a test. */
class Bench {
    final GameTestHelper helper;
    final Player player;

    Bench(GameTestHelper helper) {
        this.helper = helper;
        this.player = helper.makeMockPlayer(GameType.SURVIVAL);
    }

    /** Clicks on a point on the front of a housing, given in pixels of the model, from an oblique angle. */
    void click(BlockPos pos, double x, double y) {
        BlockPos abs = helper.absolutePos(pos);
        player.setPos(abs.getX() + 1.4, abs.getY() + 1.5 - player.getEyeHeight(), abs.getZ() - 1.5);
        click(helper.getLevel(), player, abs, x, y);
    }

    /** Chooses with the slider of the button at this place, and makes sure that a mere click does not. */
    void step(BlockPos pos, double x, double y, int by) {
        BlockPos abs = helper.absolutePos(pos);
        player.setPos(abs.getX() + 1.4, abs.getY() + 1.5 - player.getEyeHeight(), abs.getZ() - 1.5);
        SliderTarget before = SliderTarget.find(helper.getLevel(), player, ItemStack.EMPTY, aimAt(player, abs, x, y));
        helper.assertTrue(before != null, "no slider at " + x + " " + y);
        click(pos, x, y);
        int now = SliderTarget.find(helper.getLevel(), player, ItemStack.EMPTY, aimAt(player, abs, x, y)).slider().value();
        helper.assertTrue(now == before.slider().value(), "a click changes " + before.slider().title().getString() + " to " + now);
        helper.assertTrue(new SliderPayload(before.pos(), before.part(), before.slider().id(), Math.floorMod(now + by, before.slider().count())).apply(player), "the slider was refused");
    }

    /** Lets go of the slider of a door. @param id 0 = above, 1 = below, 2 = LED */
    void slideDoor(BlockPos pos, int id, int value) {
        BlockPos abs = helper.absolutePos(pos);
        player.setPos(abs.getX() + 0.5, abs.getY(), abs.getZ() - 1.5);
        helper.assertTrue(new SliderPayload(abs, 0, id, value).apply(player), "the door refuses " + value);
    }

    void step(BlockPos pos, double x, double y) {
        step(pos, x, y, 1);
    }

    /** The panel has to face north. */
    private static BlockHitResult aimAt(Player player, BlockPos abs, double x, double y) {
        Vec3 eye = player.getEyePosition();
        Vec3 front = Vec3.atLowerCornerOf(abs).add(x / 16, y / 16, ThreePoleAttachment.BUTTONS);
        double panel = abs.getZ() + 11 / 16d;
        return new BlockHitResult(eye.add(front.subtract(eye).scale((panel - eye.z) / (front.z - eye.z))), Direction.NORTH, abs, false);
    }

    static void click(Level level, Player player, BlockPos abs, double x, double y) {
        player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        BlockHitResult result = aimAt(player, abs, x, y);
        if (!net.neoforged.neoforge.common.CommonHooks.onRightClickBlock(player, InteractionHand.MAIN_HAND, abs, result).isCanceled())
            level.getBlockState(abs).useItemOn(ItemStack.EMPTY, level, player, InteractionHand.MAIN_HAND, result);
    }

    void placePanel(BlockPos pos) {
        helper.setBlock(pos, CEEBlocks.ELECTRICAL_PANEL.getDefaultState().setValue(ElectricalPanelBlock.FACING, Direction.NORTH));
    }

    ItemInteractionResult use(BlockPos pos, ItemStack stack) {
        BlockPos abs = helper.absolutePos(pos);
        BlockHitResult hit = new BlockHitResult(Vec3.atLowerCornerOf(abs).add(0.45, 0.505, 11 / 16d), Direction.NORTH, abs, false);
        return helper.getLevel().getBlockState(abs).useItemOn(stack, helper.getLevel(), player, InteractionHand.MAIN_HAND, hit);
    }

    PanelAttachment attachment(BlockPos pos) {
        ElectricalPanelDevice device = device(pos, ElectricalPanelDevice.class);
        for (PanelAttachment attachment : device.attachments)
            if (attachment != null)
                return attachment;
        throw new IllegalStateException("empty panel");
    }

    <T extends com.george_vi.electroenergetics.devices.device.SimulatedDevice> T device(BlockPos pos, Class<T> type) {
        return Objects.requireNonNull(DevicesSavedData.load(helper.getLevel()).getDevice(helper.absolutePos(pos), type), "no device at " + pos);
    }

    InWorldNode node(BlockPos pos, int id) {
        return new InWorldNode(id, helper.absolutePos(pos));
    }

    /** On a busy computer the terminals of a new block sometimes come late. Only those its block really has are made. */
    private void awaitTerminal(InWorldNode node) {
        if (InfrastructureSavedData.load(helper.getLevel()).hasNode(node))
            return;
        BlockPos pos = node.sourcePos();
        var state = helper.getLevel().getBlockState(pos);
        if (state.getBlock() instanceof com.george_vi.electroenergetics.foundation.device.ElectricalDeviceBlock<?> block) {
            com.mojang.logging.LogUtils.getLogger().info("[bench] terminal {} of {} was late", node.id(), state.getBlock());
            block.ensureNodesExist(helper.getLevel(), pos, state);
        }
    }

    void wire(InWorldNode a, InWorldNode b) {
        awaitTerminal(a);
        awaitTerminal(b);
        InfrastructureSavedData.load(helper.getLevel()).connect(a, b, CEEWireTypes.CREATIVE.get());
    }

    void near(double expected, double actual, double tolerance, String what) {
        helper.assertTrue(Math.abs(expected - actual) <= tolerance, what + ": expected " + expected + ", got " + actual);
    }
}
