package com.switchgear.test;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.switchgear.Switchgear;
import com.switchgear.motor.MotorKind;
import com.switchgear.motor.MotorStyle;
import com.switchgear.variant.VariantPayload;
import com.switchgear.variant.Variants;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/** The looks of the motors. */
@GameTestHolder(TestMod.SECOND)
@PrefixGameTestTemplate(false)
public class MotorStyleTests {
    private static JsonObject json(String path) {
        try (var in = Switchgear.class.getResourceAsStream("/assets/switchgear/" + path)) {
            return in == null ? null : JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
        } catch (java.io.IOException e) {
            throw new IllegalStateException(path, e);
        }
    }

    /** Chosen in the hand, placed, broken and picked again. The longest motor, so that all three blocks have to know it. */
    @GameTest(template = "empty")
    public static void motorsKeepTheirLook(GameTestHelper helper) {
        var level = helper.getLevel();
        for (MotorStyle style : MotorStyle.values()) {
            var player = helper.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL);
            var small = Switchgear.MOTORS.get(MotorKind.HV_55).get().asItem();
            player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(small, 3));
            int wanted = Variants.RED_MOTOR.items().indexOf(Switchgear.MOTORS.get(MotorKind.HV_132).get().asItem());
            helper.assertTrue(new VariantPayload(small, wanted, style.ordinal()).apply(player), "refuses " + style);
            ItemStack stack = player.getMainHandItem();
            helper.assertTrue(MotorStyle.of(stack) == style && stack.getCount() == 3, "the item has " + MotorStyle.of(stack) + " instead of " + style);
            // Another size keeps it.
            helper.assertTrue(new VariantPayload(stack.getItem(), wanted).apply(player) && MotorStyle.of(player.getMainHandItem()) == style, "forgets " + style);

            BlockPos floor = helper.absolutePos(new BlockPos(4, 1, 4)), pos = floor.above();
            level.setBlockAndUpdate(floor, Blocks.STONE.defaultBlockState());
            player.getMainHandItem().useOn(new UseOnContext(player, InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(floor).add(0, 0.5, 0), Direction.UP, floor, false)));
            var state = level.getBlockState(pos);
            helper.assertTrue(state.is(Switchgear.MOTORS.get(MotorKind.HV_132).get()) && state.getValue(MotorStyle.PROPERTY) == style, style + " was placed as " + state);
            Direction behind = state.getValue(com.switchgear.motor.MotorBlock.FACING).getOpposite();
            for (int i = 1; i < 3; i++)
                helper.assertTrue(level.getBlockState(pos.relative(behind, i)).getValue(MotorStyle.PROPERTY) == style, "block " + i + " behind it is " + level.getBlockState(pos.relative(behind, i)));
            List<ItemStack> drops = Block.getDrops(state, level, pos, level.getBlockEntity(pos));
            helper.assertTrue(drops.size() == 1 && MotorStyle.of(drops.getFirst()) == style, style + " drops " + drops);
            BlockPos rear = pos.relative(behind, 2);
            for (BlockPos at : new BlockPos[]{pos, rear}) {
                var there = level.getBlockState(at);
                ItemStack picked = there.getCloneItemStack(new BlockHitResult(Vec3.atCenterOf(at), Direction.UP, at, false), level, at, player);
                helper.assertTrue(picked.is(state.getBlock().asItem()) && MotorStyle.of(picked) == style, "picked " + picked + " from " + there);
            }
            level.removeBlock(pos, false);
        }
        var player = helper.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL);
        var fuse = Switchgear.FUSE_LINKS.values().iterator().next().get();
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(fuse));
        helper.assertFalse(new VariantPayload(fuse, 0, 1).apply(player), "a fuse gets the look of a motor");
        var motor = Switchgear.MOTORS.get(MotorKind.KW_5).get().asItem();
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(motor));
        for (int wrong : new int[]{-2, MotorStyle.values().length, Integer.MAX_VALUE})
            helper.assertFalse(new VariantPayload(motor, 0, wrong).apply(player), "accepts the look " + wrong);
        helper.succeed();
    }

    /** Block, lid and item, for every motor in every look. Models must stay between -16 and 32. */
    @GameTest(template = "empty")
    public static void everyLookHasItsModels(GameTestHelper helper) {
        List<String> wrong = new ArrayList<>();
        for (MotorKind kind : MotorKind.values()) {
            JsonObject variants = json("blockstates/" + kind.id + ".json").getAsJsonObject("variants");
            for (MotorStyle style : MotorStyle.values()) {
                String id = kind.id + style.suffix();
                for (Direction facing : Direction.values()) {
                    JsonObject variant = variants.getAsJsonObject("facing=" + facing.getName() + ",style=" + style.getSerializedName());
                    if (variant == null || !variant.get("model").getAsString().equals("switchgear:block/" + id))
                        wrong.add(id + " to the " + facing);
                }
                for (String path : new String[]{"block/" + id, "block/" + id + "_lid", "item/" + id}) {
                    JsonObject model = json("models/" + path + ".json");
                    if (model == null) {
                        wrong.add("no " + path);
                        continue;
                    }
                    for (var element : model.getAsJsonArray("elements"))
                        for (String end : new String[]{"from", "to"})
                            for (var c : element.getAsJsonObject().getAsJsonArray(end))
                                if (c.getAsDouble() < -16 || c.getAsDouble() > 32)
                                    wrong.add(path + " reaches to " + c);
                }
                if (kind.length() == 3 && json("models/block/" + id + "_tail.json") == null)
                    wrong.add("no tail of " + id);
            }
            if (json("models/item/" + kind.id + ".json").getAsJsonArray("overrides").size() != MotorStyle.values().length - 1)
                wrong.add("overrides of " + kind.id);
        }
        helper.assertTrue(wrong.isEmpty(), wrong.size() + ": " + String.join("; ", wrong.subList(0, Math.min(6, wrong.size()))));
        helper.succeed();
    }
}
