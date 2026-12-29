package com.switchgear.test;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.switchgear.Switchgear;
import com.switchgear.motor.MotorBlock;
import com.switchgear.motor.MotorKind;
import com.switchgear.socket.SocketBlock;
import com.switchgear.socket.SocketDevice;
import com.switchgear.socket.SocketKind;
import com.switchgear.socket.SocketStyle;
import com.switchgear.variant.StylePayload;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;

/** The looks of sockets and plugs. */
@GameTestHolder(TestMod.SECOND)
@PrefixGameTestTemplate(false)
public class SocketStyleTests {
    private static final BlockPos SOCKET = new BlockPos(4, 2, 4);
    private static final BlockPos MOTOR = new BlockPos(2, 2, 2);

    private static SocketStyle look(GameTestHelper helper) {
        return helper.getBlockState(SOCKET).getValue(SocketStyle.PROPERTY);
    }

    private static void use(Kit kit, ItemStack stack) {
        BlockPos abs = kit.helper.absolutePos(SOCKET);
        kit.player.setItemInHand(InteractionHand.MAIN_HAND, stack);
        kit.helper.getLevel().getBlockState(abs).useItemOn(stack, kit.helper.getLevel(), kit.player, InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(abs), Direction.NORTH, abs, false));
    }

    @GameTest(template = "empty")
    public static void looksAreKept(GameTestHelper helper) {
        Kit kit = new Kit(helper);
        helper.setBlock(SOCKET.south(), Blocks.STONE);
        BlockPos abs = helper.absolutePos(SOCKET), wall = abs.south();
        for (SocketKind kind : SocketKind.values())
            for (SocketStyle style : SocketStyle.values()) {
                ItemStack stack = Switchgear.SOCKETS.get(kind).toStack(3);
                kit.player.setItemInHand(InteractionHand.MAIN_HAND, stack);
                helper.assertTrue(new StylePayload(style.ordinal()).apply(kit.player) && SocketStyle.of(stack) == style, "not chosen: " + style);
                helper.assertFalse(new StylePayload(SocketStyle.values().length).apply(kit.player) || new StylePayload(-1).apply(kit.player), "accepts anything");
                ((BlockItem) stack.getItem()).place(new BlockPlaceContext(kit.player, InteractionHand.MAIN_HAND, stack, new BlockHitResult(Vec3.atCenterOf(wall).add(0, 0, -0.5), Direction.NORTH, wall, false)));
                helper.assertTrue(helper.getBlockState(SOCKET).is(Switchgear.SOCKETS.get(kind).get()) && look(helper) == style, style + " was placed as " + helper.getBlockState(SOCKET));
                var state = helper.getBlockState(SOCKET);
                var drops = Block.getDrops(state.setValue(SocketBlock.PLUGGED, true), helper.getLevel(), abs, null);
                helper.assertTrue(drops.size() == 2 && drops.stream().allMatch(drop -> SocketStyle.of(drop) == style), style + " drops " + drops);
                ItemStack picked = state.getBlock().getCloneItemStack(state, null, helper.getLevel(), abs, kit.player);
                helper.assertTrue(SocketStyle.of(picked) == style, "picked " + picked);
                helper.setBlock(SOCKET, Blocks.AIR);
            }
        for (var plug : Switchgear.PLUGS.values()) {
            kit.player.setItemInHand(InteractionHand.MAIN_HAND, plug.toStack());
            helper.assertTrue(new StylePayload(1).apply(kit.player) && SocketStyle.of(kit.player.getMainHandItem()) == SocketStyle.COLORED, "the plug cannot change");
        }
        helper.succeed();
    }

    /** Another look in the hand changes a socket, and what is plugged in stays there. */
    @GameTest(template = "empty")
    public static void changesWithThePlugInside(GameTestHelper helper) {
        Kit kit = new Kit(helper);
        helper.setBlock(MOTOR, Switchgear.MOTORS.get(MotorKind.KW_10).get().defaultBlockState().setValue(MotorBlock.FACING, Direction.NORTH));
        helper.setBlock(SOCKET, Switchgear.SOCKETS.get(SocketKind.THREE_PHASE).get().defaultBlockState().setValue(SocketBlock.FACING, Direction.NORTH));
        SocketDevice socket = kit.device(SOCKET, SocketDevice.class);
        ItemStack plug = Switchgear.PLUGS.get(SocketKind.THREE_PHASE).toStack();
        plug.set(Switchgear.PLUG_MACHINE.get(), helper.absolutePos(MOTOR));
        helper.startSequence().thenIdle(2).thenExecute(() -> {
            use(kit, plug);
            helper.assertTrue(socket.machine() != null, "not plugged in");
        }).thenIdle(3).thenExecute(() -> {
            helper.assertTrue(helper.getBlockState(SOCKET).getValue(SocketBlock.PLUGGED), "no plug to see");
            ItemStack other = SocketStyle.COLORED.set(Switchgear.SOCKETS.get(SocketKind.THREE_PHASE).toStack(2));
            use(kit, other);
            helper.assertTrue(look(helper) == SocketStyle.COLORED && other.getCount() == 2, "did not change");
        }).thenIdle(3).thenExecute(() -> {
            helper.assertTrue(socket.machine() != null && helper.getBlockState(SOCKET).getValue(SocketBlock.PLUGGED), "the plug fell out");
            helper.assertTrue(kit.device(SOCKET, SocketDevice.class) == socket, "it is another device now");
            kit.player.getInventory().clearContent();
            use(kit, ItemStack.EMPTY);
            ItemStack back = kit.player.getInventory().items.stream().filter(stack -> !stack.isEmpty()).findFirst().orElse(ItemStack.EMPTY);
            helper.assertTrue(back.is(Switchgear.PLUGS.get(SocketKind.THREE_PHASE).get()) && SocketStyle.of(back) == SocketStyle.COLORED, "gave back " + back);
        }).thenSucceed();
    }

    /** Every terminal is on something that one can see, in both looks. */
    @GameTest(template = "empty")
    public static void terminalsAreOnTheModel(GameTestHelper helper) {
        for (SocketKind kind : SocketKind.values())
            for (SocketStyle style : SocketStyle.values()) {
                JsonArray parts = json("models/block/socket_" + kind.id + (style == SocketStyle.ZINC ? "" : "_colored") + "_plugged.json").getAsJsonArray("elements");
                SocketBlock block = Switchgear.SOCKETS.get(kind).get();
                var state = block.defaultBlockState().setValue(SocketBlock.FACING, Direction.NORTH);
                block.getNodePositions(helper.getLevel(), BlockPos.ZERO, state).forEach((id, at) -> {
                    double closest = Double.MAX_VALUE;
                    for (JsonElement part : parts)
                        closest = Math.min(closest, distance(part.getAsJsonObject(), at.scale(16)));
                    // The cord ends a little behind the plug of one look.
                    helper.assertTrue(closest < 0.7, kind + " " + style + " terminal " + id + " is " + closest + " pixels away");
                });
            }
        helper.succeed();
    }

    private static double distance(JsonObject part, Vec3 at) {
        double[] point = {at.x, at.y, at.z};
        double sum = 0;
        for (int i = 0; i < 3; i++) {
            double low = part.getAsJsonArray("from").get(i).getAsDouble() - point[i], high = point[i] - part.getAsJsonArray("to").get(i).getAsDouble();
            sum += Math.pow(Math.max(0, Math.max(low, high)), 2);
        }
        return Math.sqrt(sum);
    }

    private static JsonObject json(String path) {
        try (var in = Switchgear.class.getResourceAsStream("/assets/switchgear/" + path)) {
            return JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
        } catch (Exception e) {
            throw new IllegalStateException(path, e);
        }
    }
}